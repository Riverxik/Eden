package ru.riverx.eden;

import org.junit.Test;
import ru.riverx.eden.tokenizer.Token;
import ru.riverx.eden.tokenizer.Tokenizer;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class TokenizerIdentifierTest {

    @Test
    public void identifierMayStartWithUnderscore() {
        String source =
                "class Main {\n" +
                "  func void main() {\n" +
                "    var int _counter;\n" +
                "    let _counter = 1;\n" +
                "    return;\n" +
                "  }\n" +
                "}\n";

        Tokenizer tokenizer = new Tokenizer("tests\\Main.eden", source);
        List<Token> tokens = tokenizer.getTokenList();

        boolean found = false;
        for (Token token : tokens) {
            if ("_counter".equals(token.getValue())) {
                found = true;
                assertEquals(Token.TokenType.IDENTIFIER, token.getType());
            }
        }

        assertTrue("Expected tokenizer to recognize '_counter' as identifier", found);
    }
}
