package dev.visus.glsl.rewrite;

import dev.visus.Visus;
import dev.visus.glsl.rewrite.GlslDeclarations.Declaration;
import io.github.douira.glsl_transformer.ast.node.TranslationUnit;
import io.github.douira.glsl_transformer.ast.node.abstract_node.ASTNode;
import io.github.douira.glsl_transformer.ast.node.declaration.DeclarationMember;
import io.github.douira.glsl_transformer.ast.node.declaration.FunctionDeclaration;
import io.github.douira.glsl_transformer.ast.node.declaration.InterfaceBlockDeclaration;
import io.github.douira.glsl_transformer.ast.node.declaration.PrecisionDeclaration;
import io.github.douira.glsl_transformer.ast.node.declaration.TypeAndInitDeclaration;
import io.github.douira.glsl_transformer.ast.node.declaration.VariableDeclaration;
import io.github.douira.glsl_transformer.ast.node.external_declaration.DeclarationExternalDeclaration;
import io.github.douira.glsl_transformer.ast.node.external_declaration.EmptyDeclaration;
import io.github.douira.glsl_transformer.ast.node.external_declaration.ExternalDeclaration;
import io.github.douira.glsl_transformer.ast.node.external_declaration.FunctionDefinition;
import io.github.douira.glsl_transformer.ast.node.external_declaration.LayoutDefaults;
import io.github.douira.glsl_transformer.ast.node.type.specifier.FunctionPrototype;
import io.github.douira.glsl_transformer.ast.print.ASTPrinter;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Shadow mode of the rewriter ({@code -Dvisus.rewriter.shadow=true}, for testing): reads every program that
 * glsl-transformer parses with {@link GlslDeclarations} too, and counts the declarations the two disagree on. The
 * result is only logged. Programs from the transform disk cache are not parsed, so clear it first.
 */
public final class RewriterShadow {
	public static final boolean ON = Boolean.getBoolean("visus.rewriter.shadow");
	private static final int MAX_REPORTS = 20;
	private static final Pattern SQUARE = Pattern.compile("\\bmat([234])x\\1\\b");

	private static int programs, declarations, different, reported;
	private static long ownNanos;

	private RewriterShadow() {
	}

	/** Called on the thread that transforms, before {@code tree} is changed. */
	public static synchronized void compare(String source, TranslationUnit tree) {
		long start = System.nanoTime();
		List<String> own;
		try {
			GlslTokens tokens = GlslTokens.of(source);
			List<Declaration> found = GlslDeclarations.of(tokens);
			ownNanos += System.nanoTime() - start;
			own = describe(tokens, found);
		} catch (GlslDeclarations.Unreadable e) {
			own = List.of("unreadable: " + e.getMessage());
		}
		List<String> expected = describe(tree);
		programs++;
		declarations += expected.size();
		int n = Math.max(own.size(), expected.size());
		for (int i = 0; i < n; i++) {
			String a = i < expected.size() ? expected.get(i) : "nothing";
			String b = i < own.size() ? own.get(i) : "nothing";
			if (a.equals(b)) continue;
			different++;
			if (reported++ < MAX_REPORTS) Visus.LOGGER.error("[rewriter] declaration {} differs: glsl-transformer \"{}\", Visus \"{}\"", i, a, b);
			if (own.size() != expected.size()) break; // the rest is only shifted
		}
	}

	/** Logs and resets the counts; called at the end of a shader load. */
	public static synchronized void logLoad() {
		if (programs == 0) return;
		Visus.LOGGER.info("[rewriter] {} shaders, {} declarations compared with glsl-transformer, {} different; the own index took {} ms",
			programs, declarations, different, ownNanos / 1_000_000);
		programs = declarations = different = reported = 0;
		ownNanos = 0;
	}

	static List<String> describe(GlslTokens tokens, List<Declaration> found) {
		List<String> result = new ArrayList<>();
		for (Declaration d : found) {
			String qualifiers = tokens.join(d.start(), Math.max(d.start(), d.type()));
			switch (d.kind()) {
				case DIRECTIVE -> {
				} // the tree keeps only some of them, elsewhere
				case EMPTY -> result.add("EMPTY");
				case PRECISION -> result.add("PRECISION|" + tokens.get(d.start() + 1) + "|" + tokens.join(d.type(), d.typeEnd()));
				default -> result.add(d.kind() + "|" + qualifiers + "|" + sameType(tokens.join(d.type(), d.typeEnd())) + "|"
					+ (d.name() < 0 ? "" : tokens.get(d.name())) + "|" + parameters(tokens.join(d.afterName(), d.afterArray())));
			}
		}
		return result;
	}

	/** The tree has one name for {@code mat3x3} and {@code mat3}. */
	private static String sameType(String text) {
		return SQUARE.matcher(text).replaceAll("mat$1");
	}

	private static String parameters(String text) {
		return text.equals("( void )") ? "( )" : sameType(text);
	}

	static List<String> describe(TranslationUnit tree) {
		List<String> result = new ArrayList<>();
		for (ExternalDeclaration external : tree.getChildren()) {
			if (external instanceof FunctionDefinition function) {
				result.add(function("FUNCTION", function.getFunctionPrototype()));
			} else if (external instanceof LayoutDefaults defaults) {
				String text = text(defaults);
				result.add("DEFAULTS|" + text.substring(0, text.length() - 2) + "|||");
			} else if (external instanceof EmptyDeclaration) {
				result.add("EMPTY");
			} else if (external instanceof DeclarationExternalDeclaration declaration) {
				describe(declaration, result);
			}
		}
		return result;
	}

	private static void describe(DeclarationExternalDeclaration external, List<String> result) {
		if (external.getDeclaration() instanceof TypeAndInitDeclaration variables) {
			String type = text(variables.getType().getTypeQualifier()) + "|" + text(variables.getType().getTypeSpecifier()) + "|";
			if (variables.getMembers().isEmpty()) result.add("TYPE|" + type + "|");
			for (DeclarationMember member : variables.getMembers()) {
				result.add("VARIABLE|" + type + member.getName().getName() + "|" + text(member.getArraySpecifier()));
			}
		} else if (external.getDeclaration() instanceof FunctionDeclaration function) {
			result.add(function("PROTOTYPE", function.getFunctionPrototype()));
		} else if (external.getDeclaration() instanceof InterfaceBlockDeclaration block) {
			result.add("BLOCK|" + text(block.getTypeQualifier()) + "|" + block.getBlockName().getName() + " " + text(block.getStructBody()) + "|"
				+ (block.getVariableName() == null ? "" : block.getVariableName().getName()) + "|" + text(block.getArraySpecifier()));
		} else if (external.getDeclaration() instanceof PrecisionDeclaration precision) {
			result.add("PRECISION|" + text(precision.getPrecisionQualifier()) + "|" + text(precision.getTypeSpecifier()));
		} else if (external.getDeclaration() instanceof VariableDeclaration names) {
			if (names.getNames().isEmpty()) result.add("DEFAULTS|" + text(names.getTypeQualifier()) + "|||");
			names.getNames().forEach(name -> result.add("REQUALIFIED|" + text(names.getTypeQualifier()) + "||" + name.getName() + "|"));
		}
	}

	private static String function(String kind, FunctionPrototype prototype) {
		String text = text(prototype);
		return kind + "|" + text(prototype.getReturnType().getTypeQualifier()) + "|" + text(prototype.getReturnType().getTypeSpecifier()) + "|"
			+ prototype.getName().getName() + "|" + parameters(text.substring(text.indexOf(" (") + 1));
	}

	private static String text(ASTNode node) {
		if (node == null) return "";
		GlslTokens tokens = GlslTokens.of(ASTPrinter.printSimple(node));
		return tokens.join(0, tokens.count());
	}
}
