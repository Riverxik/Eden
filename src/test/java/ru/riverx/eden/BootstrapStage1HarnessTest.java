package ru.riverx.eden;

import org.junit.Assume;
import org.junit.Test;
import ru.riverx.eden.parser.ParserEngine;
import ru.riverx.eden.tokenizer.Tokenizer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

public class BootstrapStage1HarnessTest {

    private static final String FIXTURE_ADD = "AddMain";
    private static final String FIXTURE_STATIC = "StaticCounter";
    private static final String FIXTURE_CALL = "CallChain";

    @Test
    public void javaCompilerStage1SubsetCompilesWithExpectedStructure() {
        Map<String, String> fixtures = stage1Fixtures();

        List<String> addAsm = compileToAsm("tests\\AddMain.eden", fixtures.get(FIXTURE_ADD));
        assertContains(addAsm, "AddMain.add:");
        assertContains(addAsm, "mov eax, AddMain.add");

        List<String> staticAsm = compileToAsm("tests\\StaticCounter.eden", fixtures.get(FIXTURE_STATIC));
        assertContains(staticAsm, "eden_static_StaticCounter_0 resd 1");
        assertContains(staticAsm, "mov dword [eden_static_StaticCounter_0], eax");

        List<String> callAsm = compileToAsm("tests\\CallChain.eden", fixtures.get(FIXTURE_CALL));
        assertContains(callAsm, "mov eax, CallChain.id");
        assertContains(callAsm, "mov eax, CallChain.twice");
    }

    @Test
    public void parityWithEdenPrototypeAsmWhenSnapshotsExist() throws IOException {
        Path snapshotDir = Paths.get("bootstrap", "stage1", "prototype-asm");
        Assume.assumeTrue("No stage-1 prototype snapshots found", Files.isDirectory(snapshotDir));

        Map<String, String> fixtures = stage1Fixtures();
        for (Map.Entry<String, String> fixture : fixtures.entrySet()) {
            String fixtureName = fixture.getKey();
            String virtualPath = "tests\\" + fixtureName + ".eden";
            List<String> javaAsm = normalize(compileToAsm(virtualPath, fixture.getValue()));

            Path expectedAsmPath = snapshotDir.resolve(fixtureName + ".asm");
            Assume.assumeTrue("Missing snapshot for " + fixtureName, Files.exists(expectedAsmPath));
            List<String> prototypeAsm = normalize(Files.readAllLines(expectedAsmPath, StandardCharsets.UTF_8));

            assertEquals("ASM parity mismatch for " + fixtureName, prototypeAsm, javaAsm);
        }
    }

    private Map<String, String> stage1Fixtures() {
        Map<String, String> fixtures = new LinkedHashMap<>();
        fixtures.put(FIXTURE_ADD,
                "class AddMain {\n" +
                "  func int add(int a, int b) {\n" +
                "    return a + b;\n" +
                "  }\n" +
                "  func void main() {\n" +
                "    do add(1, 2);\n" +
                "    return;\n" +
                "  }\n" +
                "}\n");
        fixtures.put(FIXTURE_STATIC,
                "class StaticCounter {\n" +
                "  static int counter;\n" +
                "  func void inc() {\n" +
                "    let counter = counter + 1;\n" +
                "    return;\n" +
                "  }\n" +
                "  func void main() {\n" +
                "    do inc();\n" +
                "    return;\n" +
                "  }\n" +
                "}\n");
        fixtures.put(FIXTURE_CALL,
                "class CallChain {\n" +
                "  func int id(int x) {\n" +
                "    return x;\n" +
                "  }\n" +
                "  func int twice(int x) {\n" +
                "    return x + x;\n" +
                "  }\n" +
                "  func void main() {\n" +
                "    do twice(id(5));\n" +
                "    return;\n" +
                "  }\n" +
                "}\n");
        return fixtures;
    }

    private List<String> compileToAsm(String virtualPath, String source) {
        Tokenizer tokenizer = new Tokenizer(virtualPath, source);
        ParserEngine parser = new ParserEngine(tokenizer.getTokenList(), virtualPath);
        return parser.getStatements();
    }

    private void assertContains(List<String> lines, String expectedPart) {
        for (String line : lines) {
            if (line.contains(expectedPart)) {
                return;
            }
        }
        fail("Expected part not found: " + expectedPart);
    }

    private List<String> normalize(List<String> lines) {
        List<String> normalized = new ArrayList<>();
        for (String line : lines) {
            normalized.add(line.replace("\r", "").trim());
        }
        return normalized;
    }
}
