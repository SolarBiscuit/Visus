package dev.visus.glsl.rewrite;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rewriter's lexer and declaration index (shadow mode; {@link RewriterShadow} compares them with glsl-transformer). */
class GlslDeclarationsTest {
	private static String tokens(String text) {
		GlslTokens tokens = GlslTokens.of(text);
		return tokens.join(0, tokens.count());
	}

	private static List<String> declarations(String text) {
		GlslTokens tokens = GlslTokens.of(text);
		return RewriterShadow.describe(tokens, GlslDeclarations.of(tokens));
	}

	@Test
	void splitsTextIntoTokens() {
		assertEquals("a += b ++ + c >>= 2 ; x . y <= 1.5e-3f == .5 && 0x1Fu ^^ ! d", tokens("a+=b++ +c>>=2;x.y<=1.5e-3f==.5&&0x1Fu^^!d"));
		assertEquals("a b c / d", tokens("a// x\nb/* y\n*/c/d/* open"));
		assertEquals("#version 330 core // x a", tokens("  #version 330 core // x\r\na"));
		assertEquals("0xE + 1", tokens("0xE+1"));
		assertEquals(GlslTokens.OTHER, GlslTokens.of("a @").type(1));
	}

	@Test
	void onlyBlanksAndCommentsLieBetweenTokens() throws IOException {
		String text;
		try (InputStream in = GlslDeclarationsTest.class.getResourceAsStream("/determinism/gbuffers.fsh")) {
			text = new String(in.readAllBytes(), StandardCharsets.UTF_8) + "/* a\nb */ c // d\n";
		}
		GlslTokens tokens = GlslTokens.of(text);
		int end = 0;
		for (int i = 0; i <= tokens.count(); i++) {
			int next = i < tokens.count() ? tokens.start(i) : text.length();
			String between = text.substring(end, next).replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\n]*", "");
			assertTrue(between.isBlank(), between);
			if (i < tokens.count()) end = tokens.end(i);
		}
	}

	@Test
	void findsWhatIsDeclared() {
		assertEquals(List.of(
			"VARIABLE|uniform|sampler2D|tex|",
			"VARIABLE|layout ( location = 0 ) flat in|vec3 [ 2 ]|a|",
			"VARIABLE|const|float|b|[ 2 ]",
			"VARIABLE|const|float|c|",
			"TYPE||struct S { vec3 a ; float b [ 2 ] ; }||",
			"VARIABLE||struct { int x ; }|s|",
			"BLOCK|layout ( std140 ) uniform|Block { mat4 m ; }|block|[ 3 ]",
			"BLOCK|out|gl_PerVertex { vec4 gl_Position ; }||",
			"PROTOTYPE|highp|float|f|( in vec3 p , float q [ 2 ] )",
			"FUNCTION||void|main|( )",
			"DEFAULTS|layout ( local_size_x = 8 ) in|||",
			"REQUALIFIED|invariant||gl_Position|",
			"REQUALIFIED|precise||x|",
			"REQUALIFIED|precise||y|",
			"PRECISION|highp|float",
			"EMPTY"), declarations("""
			#version 430
			#extension GL_X : enable
			uniform sampler2D tex;
			layout(location = 0) flat in vec3[2] a;
			const float b[2] = float[2](1.0, max(2.0, 3.0)), c = 1.0;
			struct S { vec3 a; float b[2]; };
			struct { int x; } s;
			layout(std140) uniform Block { mat4 m; } block[3];
			out gl_PerVertex { vec4 gl_Position; };
			highp float f(in vec3 p, float q[2]);
			void main(void) { for (;;) { S t; } }
			layout(local_size_x = 8) in;
			invariant gl_Position;
			precise x, y;
			precision highp float;
			;
			"""));
	}

	@Test
	void refusesWhatItCannotRead() {
		for (String text : new String[]{"void main() {", "uniform", "float a b;", "float a = 1", "struct S;", "}", "float a[2;"}) {
			assertThrows(GlslDeclarations.Unreadable.class, () -> declarations(text), text);
		}
	}
}
