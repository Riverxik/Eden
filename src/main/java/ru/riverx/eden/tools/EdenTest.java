package ru.riverx.eden.tools;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Objects;

public class EdenTest {
    public static final String EXIT_CODE_SEPARATOR = ";\n";
    private static boolean isCaptureMode = false;
    private static boolean isFullTesting = false;
    private static String compilerCmd = "java -jar Eden.jar";

    public static void main(String[] args) throws IOException, InterruptedException {
        if (args.length == 0) { printHelp(); return; }
        String sourceName = parseArgs(args);
        if (isCaptureMode) {
            runCaptureMode(sourceName);
        } else if (isFullTesting) {
            runFullTestingMode();
        } else {
            checkTestAndReturnErrorCount(sourceName);
        }
    }

    private static void runCaptureMode(String sourceName) throws InterruptedException {
        try {
            captureTest(sourceName);
        } catch (IOException ex) {
            System.err.println(ex.getMessage());
        }
    }

    private static void runFullTestingMode() throws InterruptedException {
        File folder = new File("tests");
        int errorCount = 0;
        for (File file : Objects.requireNonNull(folder.listFiles())) {
            String filePath = file.getPath();
            if (filePath.endsWith(".eden")) {
                errorCount += checkTestAndReturnErrorCount(file.getPath());
            }
        }
        if (errorCount == 0) {
            System.out.println("[INFO] All tests successfully passed :>");
        } else {
            System.out.println("[WARN] Some tests failed: " + errorCount);
        }
    }

    private static int checkTestAndReturnErrorCount(String sourceName) throws InterruptedException {
        try {
            String expectedOutput = readTestOutput(sourceName);
            return checkTest(sourceName, expectedOutput);
        } catch (IOException ex) {
            System.err.println(ex.getMessage());
            return 1;
        }
    }

    private static void printHelp() {
        System.out.println("Usage: test [PARAMS] [inputFile]");
        System.out.println("Params:");
        System.out.println("\t-s <testFile>\t\t- check particular test file");
        System.out.println("\t-c -s <testFile>\t- capture output for particular test file");
        System.out.println("\t-r\t\t\t\t\t- rebuild Eden compiler before capture output");
        System.out.println("\t-f\t\t\t\t\t- test all test files in the `tests` folder");
        System.out.println("Examples:");
        System.out.println("> test -s tests/srcTestName.eden");
        System.out.println("> test -c -s tests/srcTestName.eden -> will produce tests/srcTestName.eden.output");
        System.out.println("> test -r -c -s tests/srcTestName.eden -> rebuild and produce tests/srcTestName.eden.output");
        System.out.println("> test -f");
    }

    private static String parseArgs(String[] args) {
        int i = 0;
        String sourceName = "";
        while (i < args.length) {
            if (args[i].equalsIgnoreCase("-s")) {
                if (i+1 < args.length) {
                    sourceName = args[i+1];
                    i++;
                } else {
                    System.out.println("You must provide path to the source test file");
                    System.exit(1);
                }
            } else if (args[i].equalsIgnoreCase("-e")) {
                if (i+1 < args.length) {
                    compilerCmd = args[i+1];
                    i++;
                } else {
                    System.out.println("You must provide path to the compiler");
                    System.exit(1);
                }
            } else if (args[i].equalsIgnoreCase("-c")) {
                isCaptureMode = true; 
            } else if (args[i].equalsIgnoreCase("-f")) {
                isFullTesting = true;
            }
            i++;
        }
        if (!Files.exists(Paths.get(sourceName))) {
            System.err.println("File does not exists: " + sourceName);
            System.exit(1);
        }
        return sourceName;
    }

    private static int checkTest(String sourceName, String expectedOutput) throws IOException, InterruptedException {
        String actualOutput = compileAndRun(sourceName);

        if (!actualOutput.equals(expectedOutput)) {
            System.err.println("[ERROR] Compiler output is different from expected for: " + sourceName);
            System.out.println("--Compiler--");
            System.out.println(actualOutput);
            System.out.println("--Expected--");
            System.out.println(expectedOutput);
            return 1;
        }
        System.out.println("[INFO] Test successfully passed: " + sourceName);
        return 0;
    }

    private static void captureTest(String sourceName) throws IOException, InterruptedException {
        String output = compileAndRun(sourceName);

        File outputFile = new File(sourceName + ".output");
        FileWriter fw = new FileWriter(outputFile);
        fw.write(output);
        fw.flush();
        fw.close();
        System.out.println(output);
        System.out.println("[INFO] Test successfully captured: " + sourceName + ".output");
    }

    private static String readTestOutput(String sourceName) throws IOException {
        File testFile = new File(sourceName + ".output");
        if (!testFile.exists()) {
            throw new FileNotFoundException("[ERROR] Can't read supposed test output, cause it doesn't exist: " + sourceName + "\nPlease run test -c -s " + sourceName);
        }

        try (FileInputStream fis = new FileInputStream(testFile)) {
            return readInputStream(fis);
        }
    }

    /**
     * Compiles and returns result:
     * - When compiler returns non zero code -> compiler_code;compiler_output
     * - When compiler returns zero code, runs exe -> program_code;program_output
     *
     * @param sourceName name of the Eden source code file
     * @return {@link String} with result.
     */
    private static String compileAndRun(String sourceName) throws IOException, InterruptedException {
        System.out.println("[INFO] Executing compiler with: " + sourceName);
        String command = compilerCmd + " " + sourceName;
        System.out.println("[CMD] " + command);
        String compilerOutput = executeCommandAndReturnStringOutput(command);
        if (compilerOutput.startsWith("0" + EXIT_CODE_SEPARATOR)) {
            compilerOutput = executeCommandAndReturnStringOutput(sourceName.substring(0, sourceName.lastIndexOf('.')).replaceAll("/", "\\\\")+".exe");
        }
        return compilerOutput;
    }

    private static String executeCommandAndReturnStringOutput(String execCmd) throws IOException, InterruptedException {
        ProcessBuilder pBuilder = new ProcessBuilder();
        execCmd = "cmd.exe /c " + execCmd;
        pBuilder.directory(new File(System.getProperty("user.dir")));
        pBuilder.command(execCmd.split(" "));
        pBuilder.redirectErrorStream(true);

        Process process = pBuilder.start();
        InputStream inputStream = process.getInputStream();
        String result = readInputStream(inputStream);
        inputStream.close();

        int exitCode = process.waitFor();
        return exitCode + EXIT_CODE_SEPARATOR + result;
    }

    private static String readInputStream(InputStream inputStream) throws IOException {
        StringBuilder sb = new StringBuilder();
        int currByte;
        while ((currByte = inputStream.read()) != -1) {
            sb.append((char)currByte);
        }
        return sb.toString();
    }

}
