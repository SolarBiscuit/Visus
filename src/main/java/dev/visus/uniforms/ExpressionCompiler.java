package dev.visus.uniforms;

import kroppeb.stareval.expression.CallExpression;
import kroppeb.stareval.expression.ConstantExpression;
import kroppeb.stareval.expression.Expression;
import kroppeb.stareval.expression.VariableExpression;
import kroppeb.stareval.function.B2BFunction;
import kroppeb.stareval.function.BB2BFunction;
import kroppeb.stareval.function.F2FFunction;
import kroppeb.stareval.function.F2IFunction;
import kroppeb.stareval.function.FF2BFunction;
import kroppeb.stareval.function.FF2FFunction;
import kroppeb.stareval.function.FFF2BFunction;
import kroppeb.stareval.function.FFF2FFunction;
import kroppeb.stareval.function.FunctionContext;
import kroppeb.stareval.function.FunctionReturn;
import kroppeb.stareval.function.I2FFunction;
import kroppeb.stareval.function.I2IFunction;
import kroppeb.stareval.function.II2BFunction;
import kroppeb.stareval.function.II2IFunction;
import kroppeb.stareval.function.III2BFunction;
import kroppeb.stareval.function.III2IFunction;
import kroppeb.stareval.function.Type;
import kroppeb.stareval.function.TypedFunction;
import kroppeb.stareval.function.V2FFunction;
import kroppeb.stareval.function.V2IFunction;
import net.irisshaders.iris.uniforms.custom.cached.BooleanCachedUniform;
import net.irisshaders.iris.uniforms.custom.cached.CachedUniform;
import net.irisshaders.iris.uniforms.custom.cached.FloatCachedUniform;
import net.irisshaders.iris.uniforms.custom.cached.IntCachedUniform;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.ConstantDynamic;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Visus 0.14.0: turns the custom-uniform expressions of a pack into one hidden class, one static method each.
 *
 * <p>stareval stays the parser, the resolver and the reference. A compiled expression calls the <em>same function
 * objects</em> with the same arguments in the same order, so its results are the same bits. What goes away is the walk
 * over the tree: a map lookup per variable read, and every intermediate value passed through a {@link FunctionReturn}.
 *
 * <p>Three kinds of node are written out: calls to the primitive function interfaces ({@code FF2FFunction} …), the
 * functions that say how through {@link TypedFunction#inline()}, and reads of primitive uniforms. Any other function
 * ({@code smooth}, vectors) is called through its own {@code evaluateTo}, with its arguments compiled.
 */
public final class ExpressionCompiler {
	/** The generated class. */
	public interface Program {
		void evaluate(int index, FunctionReturn result);
	}

	/** A compiled expression. Reads its variables directly, so it ignores the context it is given. */
	static final class Compiled implements Expression {
		private final Expression source;
		private final int index;
		private Program program;

		Compiled(Expression source, int index) {
			this.source = source;
			this.index = index;
		}

		@Override
		public void evaluateTo(FunctionContext context, FunctionReturn functionReturn) {
			program.evaluate(index, functionReturn);
		}

		@Override
		public void listVariables(Collection<? super VariableExpression> variables) {
			source.listVariables(variables);
		}
	}

	private record Work(Compiled target, Kind kind) {
	}

	/** How a value travels: on the JVM stack, and in which field of a {@link FunctionReturn}. */
	private enum Kind {
		BOOLEAN("booleanReturn", "Z"), INT("intReturn", "I"), FLOAT("floatReturn", "F"),
		OBJECT("objectReturn", "Ljava/lang/Object;");

		final String field;
		final String descriptor;

		Kind(String field, String descriptor) {
			this.field = field;
			this.descriptor = descriptor;
		}

		static Kind of(Type type) {
			if (type instanceof Type.Float) return FLOAT;
			if (type instanceof Type.Int) return INT;
			if (type instanceof Type.Boolean) return BOOLEAN;
			return OBJECT;
		}

		static Kind of(char descriptor) {
			return switch (descriptor) {
				case 'F' -> FLOAT;
				case 'I' -> INT;
				case 'Z' -> BOOLEAN;
				default -> throw new IllegalArgumentException("not a primitive: " + descriptor);
			};
		}
	}

	private static final Class<?>[] PRIMITIVE_FUNCTIONS = {
		FF2FFunction.class, F2FFunction.class, FFF2FFunction.class, FF2BFunction.class, FFF2BFunction.class,
		II2IFunction.class, I2IFunction.class, III2IFunction.class, II2BFunction.class, III2BFunction.class,
		BB2BFunction.class, B2BFunction.class, F2IFunction.class, I2FFunction.class, V2FFunction.class, V2IFunction.class
	};
	private static final String[] EVAL_DESCRIPTORS = new String[PRIMITIVE_FUNCTIONS.length];

	static {
		for (int i = 0; i < PRIMITIVE_FUNCTIONS.length; i++) {
			for (Method m : PRIMITIVE_FUNCTIONS[i].getDeclaredMethods()) {
				if (m.getName().equals("eval")) {
					EVAL_DESCRIPTORS[i] = org.objectweb.asm.Type.getMethodDescriptor(m);
				}
			}
		}
	}

	/** Nodes per generated method. HotSpot does not compile methods over 8,000 bytes; a node takes about 10. */
	private static final int MAX_NODES = 400;
	private static final String CLASS_NAME = "dev/visus/uniforms/CompiledUniforms";
	private static final String RETURN = org.objectweb.asm.Type.getInternalName(FunctionReturn.class);
	private static final String EVALUATE = "(L" + RETURN + ";)V";
	private static final Handle CLASS_DATA_AT = new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/MethodHandles", "classDataAt",
		"(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/Class;I)Ljava/lang/Object;", false);

	private final FunctionContext context;
	private final ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES) {
		@Override
		protected String getCommonSuperClass(String a, String b) {
			return "java/lang/Object"; // no class loading; only Object values meet at a branch
		}
	};
	private final List<Object> data = new ArrayList<>();
	private final Map<Object, Integer> dataIndex = new IdentityHashMap<>();
	private final List<Work> work = new ArrayList<>();
	private final FunctionReturn constant = new FunctionReturn();
	private MethodVisitor method;
	private int nodes;
	private int nextLocal;

	private ExpressionCompiler(FunctionContext context) {
		this.context = context;
	}

	/**
	 * Compiles {@code expressions}, each giving a value of the type at the same index. The results replace them one for
	 * one. Throws whatever goes wrong; the caller then keeps the originals.
	 */
	public static List<Expression> compile(List<Expression> expressions, List<Type> types, FunctionContext context) throws Throwable {
		ExpressionCompiler compiler = new ExpressionCompiler(context);
		List<Expression> result = new ArrayList<>(expressions.size());
		for (int i = 0; i < expressions.size(); i++) {
			result.add(compiler.enqueue(expressions.get(i), types.get(i)));
		}
		compiler.generate();
		return result;
	}

	private Compiled enqueue(Expression expression, Type type) {
		Compiled compiled = new Compiled(expression, work.size());
		work.add(new Work(compiled, Kind.of(type)));
		return compiled;
	}

	private void generate() throws Throwable {
		writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_SYNTHETIC, CLASS_NAME, null, "java/lang/Object",
			new String[]{org.objectweb.asm.Type.getInternalName(Program.class)});

		MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
		init.visitCode();
		init.visitVarInsn(Opcodes.ALOAD, 0);
		init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
		init.visitInsn(Opcodes.RETURN);
		init.visitMaxs(0, 0);
		init.visitEnd();

		// The list grows while it is walked: arguments of functions called through evaluateTo are added at the end.
		for (int i = 0; i < work.size(); i++) {
			Work w = work.get(i);
			nodes = 0;
			nextLocal = 1;
			method = writer.visitMethod(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "e" + i, EVALUATE, null, null);
			method.visitCode();
			method.visitVarInsn(Opcodes.ALOAD, 0);
			emit(w.target.source, w.kind);
			method.visitFieldInsn(Opcodes.PUTFIELD, RETURN, w.kind.field, w.kind.descriptor);
			method.visitInsn(Opcodes.RETURN);
			method.visitMaxs(0, 0);
			method.visitEnd();
		}

		dispatch();
		writer.visitEnd();

		MethodHandles.Lookup lookup = MethodHandles.lookup().defineHiddenClassWithClassData(writer.toByteArray(), data, true);
		Program program = (Program) lookup.findConstructor(lookup.lookupClass(), MethodType.methodType(void.class)).invoke();
		for (Work w : work) {
			w.target.program = program;
		}
	}

	/** {@code evaluate(index, result)}: a switch over the methods. */
	private void dispatch() {
		MethodVisitor mv = writer.visitMethod(Opcodes.ACC_PUBLIC, "evaluate", "(IL" + RETURN + ";)V", null, null);
		mv.visitCode();
		if (!work.isEmpty()) {
			Label[] labels = new Label[work.size()];
			for (int i = 0; i < labels.length; i++) {
				labels[i] = new Label();
			}
			Label none = new Label();
			mv.visitVarInsn(Opcodes.ILOAD, 1);
			mv.visitTableSwitchInsn(0, labels.length - 1, none, labels);
			for (int i = 0; i < labels.length; i++) {
				mv.visitLabel(labels[i]);
				mv.visitVarInsn(Opcodes.ALOAD, 2);
				mv.visitMethodInsn(Opcodes.INVOKESTATIC, CLASS_NAME, "e" + i, EVALUATE, false);
				mv.visitInsn(Opcodes.RETURN);
			}
			mv.visitLabel(none);
		}
		mv.visitInsn(Opcodes.RETURN);
		mv.visitMaxs(0, 0);
		mv.visitEnd();
	}

	/** Leaves the value of {@code expression} on the stack. */
	private void emit(Expression expression, Kind kind) {
		nodes++;

		if (expression instanceof ConstantExpression c && kind != Kind.OBJECT && Kind.of(c.getType()) == kind) {
			c.evaluateTo(context, constant);
			switch (kind) {
				case FLOAT -> method.visitLdcInsn(constant.floatReturn);
				case INT -> method.visitLdcInsn(constant.intReturn);
				default -> method.visitInsn(constant.booleanReturn ? Opcodes.ICONST_1 : Opcodes.ICONST_0);
			}
			return;
		}

		if (expression instanceof VariableExpression v) {
			emitVariable(resolve(v), kind);
			return;
		}

		if (expression instanceof CallExpression call) {
			TypedFunction function = call.getFunction();

			if (nodes > MAX_NODES) {
				emitGeneric(enqueue(call, function.getReturnType()), kind);
				return;
			}
			if (Kind.of(function.getReturnType()) == kind && (emitPrimitive(call, kind) || emitInline(call, kind))) {
				return;
			}
			emitGeneric(withCompiledArguments(call), kind);
			return;
		}

		emitGeneric(expression, kind);
	}

	/** The uniform a variable stands for, or the variable itself if it has none. */
	private Expression resolve(VariableExpression variable) {
		if (variable instanceof CachedUniform) {
			return variable;
		}
		Expression resolved = variable.partialEval(context, constant);
		return resolved instanceof CachedUniform ? resolved : variable;
	}

	private void emitVariable(Expression variable, Kind kind) {
		Class<?> type = switch (kind) {
			case FLOAT -> variable instanceof FloatCachedUniform ? FloatCachedUniform.class : null;
			case INT -> variable instanceof IntCachedUniform ? IntCachedUniform.class : null;
			case BOOLEAN -> variable instanceof BooleanCachedUniform ? BooleanCachedUniform.class : null;
			case OBJECT -> null;
		};
		if (type == null) {
			emitGeneric(variable, kind);
			return;
		}
		pushData(variable, type);
		method.visitMethodInsn(Opcodes.INVOKEVIRTUAL, org.objectweb.asm.Type.getInternalName(type), "value", "()" + kind.descriptor, false);
	}

	private boolean emitPrimitive(CallExpression call, Kind kind) {
		TypedFunction function = call.getFunction();
		for (int i = 0; i < PRIMITIVE_FUNCTIONS.length; i++) {
			if (!PRIMITIVE_FUNCTIONS[i].isInstance(function)) {
				continue;
			}
			String descriptor = EVAL_DESCRIPTORS[i];
			Expression[] arguments = call.getArguments();
			pushData(function, PRIMITIVE_FUNCTIONS[i]);
			for (int a = 0; a < arguments.length; a++) {
				emit(arguments[a], Kind.of(descriptor.charAt(1 + a)));
			}
			method.visitMethodInsn(Opcodes.INVOKEINTERFACE, org.objectweb.asm.Type.getInternalName(PRIMITIVE_FUNCTIONS[i]), "eval",
				descriptor, true);
			return true;
		}
		return false;
	}

	private boolean emitInline(CallExpression call, Kind kind) {
		Expression[] arguments = call.getArguments();
		switch (call.getFunction().inline()) {
			case IF -> {
				// condition, value, condition, value, …, else. Only the chosen value is evaluated, as in the function.
				Label end = new Label();
				int last = arguments.length - 1;
				for (int i = 0; i < last; i += 2) {
					Label next = new Label();
					emit(arguments[i], Kind.BOOLEAN);
					method.visitJumpInsn(Opcodes.IFEQ, next);
					emit(arguments[i + 1], kind);
					method.visitJumpInsn(Opcodes.GOTO, end);
					method.visitLabel(next);
				}
				emit(arguments[last], kind);
				method.visitLabel(end);
				return true;
			}
			case MIN, MAX -> {
				String name = call.getFunction().inline() == TypedFunction.Inline.MIN ? "min" : "max";
				String d = kind.descriptor;
				emit(arguments[0], kind);
				for (int i = 1; i < arguments.length; i++) {
					emit(arguments[i], kind);
					method.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Math", name, "(" + d + d + ")" + d, false);
				}
				return true;
			}
			case IN -> {
				// Stops at the first match, as the function does.
				int value = nextLocal++;
				Label found = new Label();
				Label end = new Label();
				emit(arguments[0], Kind.FLOAT);
				method.visitVarInsn(Opcodes.FSTORE, value);
				for (int i = 1; i < arguments.length; i++) {
					emit(arguments[i], Kind.FLOAT);
					method.visitVarInsn(Opcodes.FLOAD, value);
					method.visitInsn(Opcodes.FCMPL);
					method.visitJumpInsn(Opcodes.IFEQ, found);
				}
				method.visitInsn(Opcodes.ICONST_0);
				method.visitJumpInsn(Opcodes.GOTO, end);
				method.visitLabel(found);
				method.visitInsn(Opcodes.ICONST_1);
				method.visitLabel(end);
				return true;
			}
			case INT_TO_FLOAT -> {
				emit(arguments[0], Kind.INT);
				method.visitInsn(Opcodes.I2F);
				return true;
			}
			case FLOAT_TO_INT -> {
				emit(arguments[0], Kind.FLOAT);
				method.visitInsn(Opcodes.F2I);
				return true;
			}
			default -> {
				return false;
			}
		}
	}

	/** The same call on the same function object, its arguments compiled and its variables resolved. */
	private CallExpression withCompiledArguments(CallExpression call) {
		Expression[] arguments = call.getArguments();
		TypedFunction.Parameter[] parameters = call.getFunction().getParameters();
		Expression[] compiled = new Expression[arguments.length];
		for (int i = 0; i < arguments.length; i++) {
			Expression argument = arguments[i];
			if (argument instanceof CallExpression) {
				compiled[i] = enqueue(argument, parameters[i].type());
			} else if (argument instanceof VariableExpression v) {
				compiled[i] = resolve(v);
			} else {
				compiled[i] = argument;
			}
		}
		return new CallExpression(call.getFunction(), compiled);
	}

	private void emitGeneric(Expression expression, Kind kind) {
		pushData(expression, Expression.class);
		pushData(context, FunctionContext.class);
		method.visitVarInsn(Opcodes.ALOAD, 0);
		method.visitMethodInsn(Opcodes.INVOKEINTERFACE, org.objectweb.asm.Type.getInternalName(Expression.class), "evaluateTo",
			"(L" + org.objectweb.asm.Type.getInternalName(FunctionContext.class) + ";L" + RETURN + ";)V", true);
		method.visitVarInsn(Opcodes.ALOAD, 0);
		method.visitFieldInsn(Opcodes.GETFIELD, RETURN, kind.field, kind.descriptor);
	}

	/** Pushes an object of ours as a constant, which the JIT can see through. */
	private void pushData(Object value, Class<?> type) {
		Integer index = dataIndex.get(value);
		if (index == null) {
			index = data.size();
			data.add(value);
			dataIndex.put(value, index);
		}
		method.visitLdcInsn(new ConstantDynamic("_", org.objectweb.asm.Type.getDescriptor(type), CLASS_DATA_AT, index));
	}
}
