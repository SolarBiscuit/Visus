package net.irisshaders.iris.uniforms.custom;

import com.google.common.collect.ImmutableMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import kroppeb.stareval.element.ExpressionElement;
import kroppeb.stareval.expression.Expression;
import kroppeb.stareval.expression.VariableExpression;
import kroppeb.stareval.function.FunctionContext;
import kroppeb.stareval.function.FunctionReturn;
import kroppeb.stareval.function.Type;
import kroppeb.stareval.parser.Parser;
import kroppeb.stareval.resolver.ExpressionResolver;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.gl.uniform.LocationalUniformHolder;
import net.irisshaders.iris.gl.uniform.UniformHolder;
import net.irisshaders.iris.parsing.IrisFunctions;
import net.irisshaders.iris.parsing.IrisOptions;
import net.irisshaders.iris.parsing.VectorType;
import net.irisshaders.iris.uniforms.custom.cached.CachedUniform;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;


public class CustomUniforms implements FunctionContext {
	private final Map<String, CachedUniform> variables = new Object2ObjectLinkedOpenHashMap<>();
	private final Map<String, Expression> variablesExpressions = new Object2ObjectLinkedOpenHashMap<>();
	private final CustomUniformFixedInputUniformsHolder inputHolder;
	private final List<CachedUniform> uniforms = new ArrayList<>();
	private final List<CachedUniform> uniformOrder;
	private final Map<Object, Object2IntMap<CachedUniform>> locationMap = new Object2ObjectOpenHashMap<>();
	// Visus 0.10.0: what push(pass) walks: flat arrays in uniformOrder, with the version last pushed to each location.
	private final Map<Object, PushList> pushLists = new Object2ObjectOpenHashMap<>();

	// Visus 0.14.0 (V-56): uniformOrder before optimise() dropped the unused ones.
	private final List<CachedUniform> fullOrder;
	// Visus 0.14.0: custom uniforms not compiled yet; update() compiles and removes those in use.
	private final Map<CachedUniform, dev.visus.uniforms.UniformExpression> expressions = new Object2ObjectOpenHashMap<>();
	private boolean compilePending = true;
	private boolean updated;

	private static final class PushList {
		final CachedUniform[] uniforms;
		final int[] locations;
		final int[] pushedVersions;

		PushList(CachedUniform[] uniforms, int[] locations) {
			this.uniforms = uniforms;
			this.locations = locations;
			this.pushedVersions = new int[uniforms.length];
			java.util.Arrays.fill(this.pushedVersions, Integer.MIN_VALUE);
		}
	}
	private final Map<CachedUniform, List<CachedUniform>> dependsOn;
	private final Map<CachedUniform, List<CachedUniform>> requiredBy;

	private CustomUniforms(CustomUniformFixedInputUniformsHolder inputHolder, Map<String, Builder.Variable> variables) {
		this.inputHolder = inputHolder;
		ExpressionResolver resolver = new ExpressionResolver(
			IrisFunctions.functions,
			(name) -> {
				Type type = this.inputHolder.getType(name);
				if (type != null)
					return type;
				Builder.Variable variable = variables.get(name);
				if (variable != null)
					return variable.type;
				return null;
			},
			true);

		for (Builder.Variable variable : variables.values()) {
			try {
				Expression expression = resolver.resolveExpression(variable.type, variable.expression);
				dev.visus.uniforms.UniformExpression evaluated =
					new dev.visus.uniforms.UniformExpression(variable.name, variable.type, expression);
				CachedUniform cachedUniform = CachedUniform
					.forExpression(variable.name, variable.type, evaluated, this);
				this.addVariable(expression, cachedUniform);
				this.expressions.put(cachedUniform, evaluated);
				if (variable.uniform) {
					this.uniforms.add(cachedUniform);
				}
				//Iris.logger.info("Was able to resolve uniform " + variable.name + " = " + variable.expression);
			} catch (Exception e) {
				Iris.logger
					.warn("Failed to resolve uniform " + variable.name + ", reason: " + e
						.getMessage() + " ( = " + variable.expression + ")", e);
			}
		}

		{
			// toposort

			this.dependsOn = new Object2ObjectOpenHashMap<>();
			this.requiredBy = new Object2ObjectOpenHashMap<>();
			Object2IntMap<CachedUniform> dependsOnCount = new Object2IntOpenHashMap<>();

			for (CachedUniform input : this.inputHolder.getAll()) {
				requiredBy.put(input, new ObjectArrayList<>());
			}

			for (CachedUniform input : this.variables.values()) {
				requiredBy.put(input, new ObjectArrayList<>());
			}

			FunctionReturn functionReturn = new FunctionReturn();
			Set<VariableExpression> requires = new ObjectOpenHashSet<>();
			Set<CachedUniform> brokenUniforms = new ObjectOpenHashSet<>();

			for (Map.Entry<String, Expression> entry : this.variablesExpressions.entrySet()) {
				requires.clear();

				entry.getValue().listVariables(requires);
				if (requires.isEmpty()) {
					continue;
				}

				CachedUniform uniform = this.variables.get(entry.getKey());

				List<CachedUniform> dependencies = new ArrayList<>();
				for (VariableExpression v : requires) {
					Expression evaluated = v.partialEval(this, functionReturn);
					if (evaluated instanceof CachedUniform) {
						dependencies.add((CachedUniform) evaluated);
					} else {
						// we are depending on a broken uniform
						brokenUniforms.add(uniform);
					}
				}

				if (dependencies.isEmpty()) {
					// can be empty if we rely on broken uniforms
					continue;
				}

				dependsOn.put(uniform, dependencies);
				dependsOnCount.put(uniform, dependencies.size());

				for (CachedUniform dependency : dependencies) {
					requiredBy.get(dependency).add(uniform);
				}
			}

			// actual toposort:
			List<CachedUniform> ordered = new ObjectArrayList<>();
			List<CachedUniform> free = new ObjectArrayList<>();

			// init
			for (CachedUniform entry : requiredBy.keySet()) {
				if (!dependsOnCount.containsKey(entry)) {
					free.add(entry);
				}
			}

			while (!free.isEmpty()) {
				CachedUniform pop = free.remove(free.size() - 1);
				if (!brokenUniforms.contains(pop)) {
					// only add those that aren't broken
					ordered.add(pop);
				} else {
					// mark all those that rely on use as broken too
					brokenUniforms.addAll(requiredBy.get(pop));
				}
				for (CachedUniform dependent : requiredBy.get(pop)) {
					int count = dependsOnCount.mergeInt(dependent, -1, Integer::sum);
					assert count >= 0;
					if (count == 0) {
						free.add(dependent);
						dependsOnCount.removeInt(dependent);
					}
				}
			}

			if (!brokenUniforms.isEmpty()) {
				Iris.logger.warn(
					"The following uniforms won't work, either because they are broken, or reference a broken uniform: \n" +
						brokenUniforms.stream().map(CachedUniform::getName).collect(Collectors.joining(", ")));
			}

			if (!dependsOnCount.isEmpty()) {
				throw new IllegalStateException("Circular reference detected between: " +
					dependsOnCount.object2IntEntrySet()
						.stream()
						.map(entry -> entry.getKey().getName() + " (" + entry.getIntValue() + ")")
						.collect(Collectors.joining(", "))
				);
			}

			this.uniformOrder = ordered;
			this.fullOrder = List.copyOf(ordered);
		}
	}

	private void addVariable(Expression expression, CachedUniform uniform) throws Exception {
		String name = uniform.getName();
		if (this.variables.containsKey(name))
			throw new Exception("Duplicated variable: " + name);
		if (this.inputHolder.containsKey(name))
			throw new Exception("Variable shadows build in uniform: " + name);

		this.variables.put(name, uniform);
		this.variablesExpressions.put(name, expression);
	}

	public void assignTo(LocationalUniformHolder targetHolder) {
		Object2IntMap<CachedUniform> locations = new Object2IntOpenHashMap<>();
		// Visus 0.14.0 (V-56): all of them, also those optimise() dropped. Distant Horizons, Flywheel and API programs
		// are built after it, and a uniform only they read stayed at 0.
		for (CachedUniform uniform : this.fullOrder) {
			try {
				OptionalInt location = targetHolder.location(uniform.getName(), Type.convert(uniform.getType()));
				if (location.isPresent()) {
					locations.put(uniform, location.getAsInt());
				}
			} catch (Exception e) {
				throw new RuntimeException(uniform.getName(), e);
			}
		}
		this.locationMap.put(targetHolder, locations);
		visus$restore(locations.keySet());

		CachedUniform[] pushUniforms = new CachedUniform[locations.size()];
		int[] pushLocations = new int[locations.size()];
		int n = 0;
		for (CachedUniform uniform : this.uniformOrder) {
			if (locations.containsKey(uniform)) {
				pushUniforms[n] = uniform;
				pushLocations[n] = locations.getInt(uniform);
				n++;
			}
		}
		this.pushLists.put(targetHolder, new PushList(pushUniforms, pushLocations));
	}

	/**
	 * Visus (V-13): removes a holder's assigned locations (an API capture or retention marker), so Iris never pushes
	 * values to it, and returns them.
	 */
	public Object2IntMap<CachedUniform> visus$removeHolder(Object holder) {
		pushLists.remove(holder);
		return locationMap.remove(holder);
	}

	public void mapholderToPass(LocationalUniformHolder holder, Object pass) {
		Object2IntMap<CachedUniform> locations = locationMap.remove(holder);
		if (locations != null) { // Visus 0.12.0 (V-56): a null value broke optimise()
			locationMap.put(pass, locations);
		}
		PushList list = pushLists.remove(holder);
		if (list != null) {
			pushLists.put(pass, list);
		}
	}


	/** Visus 0.14.0 (V-56): puts dropped uniforms a late program reads back in their place, with all they depend on. */
	private void visus$restore(Set<CachedUniform> wanted) {
		if (this.uniformOrder.size() == this.fullOrder.size()) {
			return; // nothing was dropped
		}
		Set<CachedUniform> active = new ObjectOpenHashSet<>(this.uniformOrder);
		Set<CachedUniform> restored = new ObjectOpenHashSet<>();
		List<CachedUniform> open = new ArrayList<>(wanted);
		while (!open.isEmpty()) {
			CachedUniform uniform = open.remove(open.size() - 1);
			if (active.add(uniform)) {
				restored.add(uniform);
				open.addAll(this.dependsOn.getOrDefault(uniform, List.of()));
			}
		}
		if (restored.isEmpty()) {
			return;
		}
		this.uniformOrder.clear();
		for (CachedUniform uniform : this.fullOrder) {
			if (active.contains(uniform)) {
				this.uniformOrder.add(uniform);
				if (this.updated && restored.contains(uniform)) {
					uniform.update(); // the program may draw before the next frame's update()
				}
			}
		}
		this.compilePending = true;
	}

	public void update() {
		if (this.compilePending) {
			compile();
		}
		this.updated = true;

		for (CachedUniform value : this.uniformOrder) {
			value.update();
		}
	}

	/** Visus 0.14.0: on the first update, so after {@link #optimise()} has dropped the unused ones, and after a restore. */
	private void compile() {
		this.compilePending = false;
		if (!dev.visus.config.VisusConfig.get().compiledUniforms) {
			return;
		}
		List<dev.visus.uniforms.UniformExpression> used = new ArrayList<>();
		for (CachedUniform uniform : this.uniformOrder) {
			dev.visus.uniforms.UniformExpression expression = this.expressions.remove(uniform); // each is compiled once
			if (expression != null) {
				used.add(expression);
			}
		}
		dev.visus.uniforms.UniformExpression.compileAll(used, this, dev.visus.uniforms.UniformExpression.VERIFY);
	}

	public void push(Object pass) {
		// Visus 0.10.0: flat arrays (the map's forEach boxed every location and made an iterator), and only values
		// that changed since this pass's program last received them. Changed was always true before.
		PushList list = this.pushLists.get(pass);
		if (list == null) {
			return;
		}
		CachedUniform[] uniforms = list.uniforms;
		int[] locations = list.locations;
		int[] pushed = list.pushedVersions;
		for (int i = 0; i < uniforms.length; i++) {
			int version = uniforms[i].version();
			if (pushed[i] != version) {
				uniforms[i].push(locations[i]);
				pushed[i] = version;
			}
		}
	}

	/**
	 * This function will do the following:
	 * <ul>
	 *     <li>
	 *         Remove unused uniforms
	 *     </li>
	 *     <li>
	 *         TODO: Create separate push lists for each renderpass
	 *     </li>
	 *     <li>
	 *         TODO: Sort the others in the correct execution line <p/>
	 *               note: that if a `EVERY_FRAME` depends on a `EVERY_TICK`, it has to correctly now that it's
	 *               dependency hasn't updated <br/>
	 *                  suggestion: set a boolean in the `EVERY_TICK` execution line saying this is a tick
	 *                  and have it set to false in the `EVERY_FRAME`. Depending on the value, `frameDependencies` or
	 *                  `allDependencies` lists are used
	 *     </li>
	 * </ul>
	 */
	public void optimise() {

		Object2IntMap<CachedUniform> dependedByCount = new Object2IntOpenHashMap<>();

		// Count the times a uniform is depended on
		for (List<CachedUniform> dependencies : this.dependsOn.values()) {
			for (CachedUniform dependency : dependencies) {
				dependedByCount.mergeInt(dependency, 1, Integer::sum);
			}
		}

		// Count the times a pass depends on a uniform
		// ensures they wont ever be removed
		for (Object2IntMap<CachedUniform> map : this.locationMap.values()) {
			for (CachedUniform cachedUniform : map.keySet()) {
				dependedByCount.mergeInt(cachedUniform, 1, Integer::sum);
			}
		}


		Set<CachedUniform> unused = new ObjectOpenHashSet<>();
		for (int i = this.uniformOrder.size() - 1; i >= 0; i--) {
			CachedUniform uniform = this.uniformOrder.get(i);
			if (!dependedByCount.containsKey(uniform)) {
				// not used
				unused.add(uniform);
				// remove dependencies
				List<CachedUniform> dependencies = this.dependsOn.get(uniform);
				if (dependencies != null) {
					for (CachedUniform dependency : dependencies) {
						// reduce count by 1. Visus 0.14.0 (V-56): null at 0 removes it; a 0 that stayed kept whole unused
						// chains alive, evaluated every frame.
						dependedByCount.computeIntIfPresent(dependency, (key, value) -> value > 1 ? value - 1 : null);
					}
				}
			}
		}

		this.uniformOrder.removeAll(unused);
	}

	@Override
	public boolean hasVariable(String name) {
		return this.inputHolder.containsKey(name) || this.variables.containsKey(name);
	}

	@Override
	public Expression getVariable(String name) {
		// TODO: Make the simplify just return these ones
		final CachedUniform inputUniform = this.inputHolder.getUniform(name);
		if (inputUniform != null)
			return inputUniform;
		final CachedUniform customUniform = this.variables.get(name);
		if (customUniform != null)
			return customUniform;
		throw new RuntimeException("Unknown variable: " + name);
	}

	public static class Builder {
		final private static Map<String, Type> types = new ImmutableMap.Builder<String, Type>()
			.put("bool", Type.Boolean)
			.put("float", Type.Float)
			.put("int", Type.Int)
			.put("vec2", VectorType.VEC2)
			.put("vec3", VectorType.VEC3)
			.put("vec4", VectorType.VEC4)
			.build();
		Map<String, Variable> variables = new Object2ObjectLinkedOpenHashMap<>();

		public void addVariable(String type, String name, String expression, boolean isUniform) {
			if (variables.containsKey(name)) {
				Iris.logger.warn("Ignoring duplicated custom uniform name: " + name);
				return;
			}

			Type parsedType = types.get(type);
			if (parsedType == null) {
				Iris.logger.warn("Ignoring invalid uniform type: " + type + " of " + name);
				return;
			}

			try {
				ExpressionElement ast = Parser.parse(expression, IrisOptions.options);
				variables.put(name, new Variable(parsedType, name, ast, isUniform));
			} catch (Exception e) {
				Iris.logger.warn("Failed to parse custom variable/uniform " + name + " with expression " + expression, e);
			}
		}

		public CustomUniforms build(
			CustomUniformFixedInputUniformsHolder inputHolder
		) {
			Iris.logger.info("Starting custom uniform resolving");
			return new CustomUniforms(inputHolder, this.variables);
		}

		@SafeVarargs
		public final CustomUniforms build(
			Consumer<UniformHolder>... uniforms
		) {
			CustomUniformFixedInputUniformsHolder.Builder inputs = new CustomUniformFixedInputUniformsHolder.Builder();
			for (Consumer<UniformHolder> uniform : uniforms) {
				uniform.accept(inputs);
			}
			return this.build(inputs.build());
		}

		private record Variable(Type type, String name, ExpressionElement expression, boolean uniform) {
		}


	}
}
