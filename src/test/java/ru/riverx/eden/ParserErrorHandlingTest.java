package ru.riverx.eden;

import org.junit.Test;
import ru.riverx.eden.exceptions.CompilationException;
import ru.riverx.eden.parser.ParserEngine;
import ru.riverx.eden.tokenizer.Tokenizer;

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class ParserErrorHandlingTest {

    @Test
    public void throwsStructuredErrorForClassNameMismatch() {
        String source =
                "class Wrong {\n" +
                "  func void main() {\n" +
                "    return;\n" +
                "  }\n" +
                "}\n";

        try {
            Tokenizer tokenizer = new Tokenizer("tests\\Main.eden", source);
            new ParserEngine(tokenizer.getTokenList(), "tests\\Main.eden");
            fail("Expected CompilationException");
        } catch (CompilationException e) {
            assertTrue(e.getMessage().contains("ERROR: [tests\\Main.eden:1]"));
            assertTrue(e.getMessage().contains("expected [Main], but found [Wrong]"));
        }
    }

    @Test
    public void throwsStructuredErrorForUnexpectedEndOfInput() {
        String source =
                "class Main {\n" +
                "  func void main() {\n" +
                "    return;\n" +
                "  }\n";

        try {
            Tokenizer tokenizer = new Tokenizer("tests\\Main.eden", source);
            new ParserEngine(tokenizer.getTokenList(), "tests\\Main.eden");
            fail("Expected CompilationException");
        } catch (CompilationException e) {
            assertTrue(e.getMessage().contains("ERROR: [tests\\Main.eden:4]"));
            assertTrue(e.getMessage().contains("Unexpected end of input"));
        }
    }
}
