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

    @Test
    public void throwsStructuredErrorForUnknownFunctionCall() {
        String source =
                "class Main {\n" +
                "  func void main() {\n" +
                "    do unknownFn();\n" +
                "    return;\n" +
                "  }\n" +
                "}\n";

        try {
            Tokenizer tokenizer = new Tokenizer("tests\\Main.eden", source);
            new ParserEngine(tokenizer.getTokenList(), "tests\\Main.eden");
            fail("Expected CompilationException");
        } catch (CompilationException e) {
            assertTrue(e.getMessage().contains("ERROR: [tests\\Main.eden:3]"));
            assertTrue(e.getMessage().contains("Unknown function or method: Main.unknownFn"));
        }
    }

    @Test
    public void throwsStructuredErrorForWrongFunctionArity() {
        String source =
                "class Main {\n" +
                "  func int sum(int a, int b) {\n" +
                "    return a + b;\n" +
                "  }\n" +
                "  func void main() {\n" +
                "    do sum(1);\n" +
                "    return;\n" +
                "  }\n" +
                "}\n";

        try {
            Tokenizer tokenizer = new Tokenizer("tests\\Main.eden", source);
            new ParserEngine(tokenizer.getTokenList(), "tests\\Main.eden");
            fail("Expected CompilationException");
        } catch (CompilationException e) {
            assertTrue(e.getMessage().contains("ERROR: [tests\\Main.eden:6]"));
            assertTrue(e.getMessage().contains("Wrong argument count for Main.sum: expected 2, got 1"));
        }
    }

    @Test
    public void throwsStructuredErrorForDuplicateSubroutineDefinition() {
        String source =
                "class Main {\n" +
                "  func void helper() {\n" +
                "    return;\n" +
                "  }\n" +
                "  func void helper() {\n" +
                "    return;\n" +
                "  }\n" +
                "  func void main() {\n" +
                "    return;\n" +
                "  }\n" +
                "}\n";

        try {
            Tokenizer tokenizer = new Tokenizer("tests\\Main.eden", source);
            new ParserEngine(tokenizer.getTokenList(), "tests\\Main.eden");
            fail("Expected CompilationException");
        } catch (CompilationException e) {
            assertTrue(e.getMessage().contains("Subroutine already defined: Main.helper"));
        }
    }

    @Test
    public void throwsStructuredErrorForMissingReturnValueInNonVoidFunction() {
        String source =
                "class Main {\n" +
                "  func int f() {\n" +
                "    return;\n" +
                "  }\n" +
                "  func void main() {\n" +
                "    return;\n" +
                "  }\n" +
                "}\n";

        try {
            Tokenizer tokenizer = new Tokenizer("tests\\Main.eden", source);
            new ParserEngine(tokenizer.getTokenList(), "tests\\Main.eden");
            fail("Expected CompilationException");
        } catch (CompilationException e) {
            assertTrue(e.getMessage().contains("ERROR: [tests\\Main.eden:3]"));
            assertTrue(e.getMessage().contains("Wrong return type: expected int, got void"));
        }
    }

    @Test
    public void throwsStructuredErrorForReturningValueFromVoidFunction() {
        String source =
                "class Main {\n" +
                "  func void f() {\n" +
                "    return 1;\n" +
                "  }\n" +
                "  func void main() {\n" +
                "    return;\n" +
                "  }\n" +
                "}\n";

        try {
            Tokenizer tokenizer = new Tokenizer("tests\\Main.eden", source);
            new ParserEngine(tokenizer.getTokenList(), "tests\\Main.eden");
            fail("Expected CompilationException");
        } catch (CompilationException e) {
            assertTrue(e.getMessage().contains("ERROR: [tests\\Main.eden:3]"));
            assertTrue(e.getMessage().contains("Wrong return type: expected void, got int"));
        }
    }

    @Test
    public void doesNotFailForArgumentTypeMismatchInBootstrapMode() {
        String source =
                "class Main {\n" +
                "  func int sum(int a, int b) {\n" +
                "    return a + b;\n" +
                "  }\n" +
                "  func void main() {\n" +
                "    do sum(true, 1);\n" +
                "    return;\n" +
                "  }\n" +
                "}\n";

        Tokenizer tokenizer = new Tokenizer("tests\\Main.eden", source);
        new ParserEngine(tokenizer.getTokenList(), "tests\\Main.eden");
    }

    @Test
    public void doesNotFailForAssignmentTypeMismatchInBootstrapMode() {
        String source =
                "class Main {\n" +
                "  func void main() {\n" +
                "    var int x;\n" +
                "    let x = true;\n" +
                "    return;\n" +
                "  }\n" +
                "}\n";

        Tokenizer tokenizer = new Tokenizer("tests\\Main.eden", source);
        new ParserEngine(tokenizer.getTokenList(), "tests\\Main.eden");
    }
}
