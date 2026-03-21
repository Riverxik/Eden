package ru.riverx.eden;

import org.junit.Test;
import ru.riverx.eden.exceptions.UnknownSegmentException;
import ru.riverx.eden.parser.ParserEngine;
import ru.riverx.eden.tokenizer.Tokenizer;

public class StaticSegmentBugTest {

    @Test(expected = UnknownSegmentException.class)
    public void staticVariableUsageTriggersUnknownSegmentException() {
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

        // Current bug: backend doesn't implement static segment in OpPush/OpPop.
        parser.getStatements();
    }
}
