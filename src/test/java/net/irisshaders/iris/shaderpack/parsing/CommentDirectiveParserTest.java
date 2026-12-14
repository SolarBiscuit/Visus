package net.irisshaders.iris.shaderpack.parsing;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Was a private {@code main()} harness inside the parser that nothing ran. Its "duplicates" case searched DRAWBUFFERS
 * in a line holding only {@code TEST:} directives; here it uses DRAWBUFFERS directives, as the case intends.
 */
class CommentDirectiveParserTest {
	static Stream<Arguments> cases() {
		return Stream.of(
			Arguments.of("Some normal text that doesn't contain a DRAWBUFFERS directive of any sort", CommentDirective.Type.DRAWBUFFERS, null),
			Arguments.of("Some normal text that doesn't contain a /* DRAWBUFFERS: directive of any sort", CommentDirective.Type.DRAWBUFFERS, null),
			Arguments.of("/*DRAWBUFFERS:321*/ OptiFine will detect this directive, but ShadersMod will not...", CommentDirective.Type.DRAWBUFFERS, "321"),
			Arguments.of("A line containing a drawbuffers directive: /* DRAWBUFFERS:321 */", CommentDirective.Type.DRAWBUFFERS, "321"),
			Arguments.of("/* DRAWBUFFERS:31 */ This is a line containing a drawbuffers directive", CommentDirective.Type.DRAWBUFFERS, "31"),
			Arguments.of("This is a line /* DRAWBUFFERS:31 */ containing a drawbuffers directive", CommentDirective.Type.DRAWBUFFERS, "31"),
			Arguments.of("/* DRAWBUFFERS: */ An invalid but still matching drawbuffers directive", CommentDirective.Type.DRAWBUFFERS, ""),
			Arguments.of("/* DRAWBUFFERS:2 */ The last of several directives is used /* DRAWBUFFERS:3 */", CommentDirective.Type.DRAWBUFFERS, "3"),
			Arguments.of("/* Here's a random comment line */\n/* RENDERTARGETS:Duplicate handling? */\nuniform sampler2D test;\n"
				+ "/* RENDERTARGETS:Duplicate handling within a line? */ Let's see /* RENDERTARGETS:It works */\n", CommentDirective.Type.RENDERTARGETS, "It works"),
			Arguments.of("    /*DRAWBUFFERS:12*/", CommentDirective.Type.DRAWBUFFERS, "12")
		);
	}

	@ParameterizedTest
	@MethodSource("cases")
	void findsTheLastDirective(String haystack, CommentDirective.Type type, String expected) {
		assertEquals(Optional.ofNullable(expected), CommentDirectiveParser.findDirective(haystack, type).map(CommentDirective::getDirective));
	}
}
