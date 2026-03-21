package ru.riverx.eden;

import org.junit.Test;
import ru.riverx.eden.parser.ParserEngine;
import ru.riverx.eden.tokenizer.Tokenizer;

import java.util.List;

import static org.junit.Assert.assertTrue;

public class StaticSegmentBugTest {

    @Test
    public void staticVariableUsageIsTranslatedToStaticSegmentCode() {
        String source =
                "class Main {\n" +
                "  static int counter;\n" +
                "  func void main() {\n" +
                "    let counter = 1;\n" +
                "    return;\n" +
                "  }\n" +
                "}\n";

        String virtualPath = "tests\\Main.eden";
        Tokenizer tokenizer = new Tokenizer(virtualPath, source);
        ParserEngine parser = new ParserEngine(tokenizer.getTokenList(), virtualPath);
        List<String> asm = parser.getStatements();

        assertTrue(containsLine(asm, "eden_static_Main_0 resd 1"));
        assertTrue(containsLine(asm, "mov dword [eden_static_Main_0], eax"));
    }

    @Test
    public void staticVariableReadAndWriteAreBothGenerated() {
        String source =
                "class Main {\n" +
                "  static int counter;\n" +
                "  func void main() {\n" +
                "    let counter = counter + 1;\n" +
                "    return;\n" +
                "  }\n" +
                "}\n";

        String virtualPath = "tests\\Main.eden";
        Tokenizer tokenizer = new Tokenizer(virtualPath, source);
        ParserEngine parser = new ParserEngine(tokenizer.getTokenList(), virtualPath);
        List<String> asm = parser.getStatements();

        assertTrue(containsLine(asm, "push dword [eden_static_Main_0]"));
        assertTrue(containsLine(asm, "mov dword [eden_static_Main_0], eax"));
        assertTrue(countLinesContaining(asm, "eden_static_Main_0") >= 3);
    }

    private boolean containsLine(List<String> lines, String expectedPart) {
        for (String line : lines) {
            if (line.contains(expectedPart)) {
                return true;
            }
        }
        return false;
    }

    private int countLinesContaining(List<String> lines, String part) {
        int count = 0;
        for (String line : lines) {
            if (line.contains(part)) {
                count++;
            }
        }
        return count;
    }
}
