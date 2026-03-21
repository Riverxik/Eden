package ru.riverx.eden;

import org.junit.Assume;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertTrue;

public class StaticRuntimeIntegrationTest {

    @Test
    public void staticValuePersistsAcrossFunctionCallsAtRuntime() throws Exception {
        Assume.assumeTrue("This integration test requires Windows tools nasm and golink.",
                hasCommand("nasm") && hasCommand("golink"));

        Path testDir = Paths.get("target", "it-static");
        Files.createDirectories(testDir);
        Path sourcePath = testDir.resolve("Main.eden");
        Path basePath = testDir.resolve("Main");
        cleanupArtifacts(basePath);

        String source =
                "use \"std\\\\Win.eden\";\n" +
                "\n" +
                "class Main {\n" +
                "    static int counter;\n" +
                "\n" +
                "    func int inc() {\n" +
                "        let counter = counter + 1;\n" +
                "        return counter;\n" +
                "    }\n" +
                "\n" +
                "    func void main() {\n" +
                "        do inc();\n" +
                "        do inc();\n" +
                "        do Win.printInt(counter);\n" +
                "        return;\n" +
                "    }\n" +
                "}\n";
        Files.write(sourcePath, source.getBytes(StandardCharsets.UTF_8));

        EdenCompiler.main(new String[]{sourcePath.toString()});

        Path exePath = basePath.resolveSibling(basePath.getFileName() + ".exe");
        assertTrue("Expected compiled executable: " + exePath, Files.exists(exePath));

        ProcessResult runResult = runCommand(Arrays.asList(exePath.toString()), Paths.get("."));
        assertTrue("Program exit code must be 0, actual: " + runResult.exitCode +
                ", stderr: " + runResult.stderr, runResult.exitCode == 0);
        assertTrue("Program output must contain '2', actual: " + runResult.stdout,
                runResult.stdout.contains("2"));
    }

    private boolean hasCommand(String commandName) throws IOException, InterruptedException {
        ProcessResult result = runCommand(Arrays.asList("where", commandName), Paths.get("."));
        return result.exitCode == 0;
    }

    private void cleanupArtifacts(Path basePath) throws IOException {
        List<String> exts = Arrays.asList(".asm", ".obj", ".exe");
        for (String ext : exts) {
            Files.deleteIfExists(basePath.resolveSibling(basePath.getFileName() + ext));
        }
    }

    private ProcessResult runCommand(List<String> command, Path workDir) throws IOException, InterruptedException {
        ProcessBuilder pb = new ProcessBuilder(command);
        pb.directory(workDir.toFile());
        Process process = pb.start();
        int exitCode = process.waitFor();
        String stdout = readAll(process.getInputStream());
        String stderr = readAll(process.getErrorStream());
        return new ProcessResult(exitCode, stdout, stderr);
    }

    private String readAll(InputStream stream) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        int read;
        while ((read = stream.read(buffer)) != -1) {
            bos.write(buffer, 0, read);
        }
        return new String(bos.toByteArray(), StandardCharsets.UTF_8);
    }

    private static class ProcessResult {
        private final int exitCode;
        private final String stdout;
        private final String stderr;

        private ProcessResult(int exitCode, String stdout, String stderr) {
            this.exitCode = exitCode;
            this.stdout = stdout;
            this.stderr = stderr;
        }
    }
}
