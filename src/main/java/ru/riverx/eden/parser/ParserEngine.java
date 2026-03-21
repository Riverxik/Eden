package ru.riverx.eden.parser;

import ru.riverx.eden.exceptions.NoMainFuncException;
import ru.riverx.eden.exceptions.CompilationException;
import ru.riverx.eden.parser.high.SymbolKind;
import ru.riverx.eden.parser.high.SymbolTable;
import ru.riverx.eden.parser.high.Variable;
import ru.riverx.eden.parser.middle.*;
import ru.riverx.eden.tokenizer.Token;
import ru.riverx.eden.tokenizer.Tokenizer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ParserEngine {

    public static final String CONSTANT = "constant";
    public static final String RETURN = "return";
    public static final String WIN = "win";
    public static final String ALLOC = "alloc";
    public static final String FREE = "free";
    public static final String DO = "do";
    public static final String WHILE = "while";
    public static final String IF = "if";
    public static final String LET = "let";
    public static final String POINTER = "pointer";
    public static final String ARGUMENT = "argument";
    public static final String TEMP = "temp";
    public static final String THAT = "that";
    private static final String TYPE_UNKNOWN = "unknown";
    private static final String TYPE_NULL = "null";
    private static final String TYPE_ARRAY = "Array";

    private final List<String> primTypes = Arrays.asList("int", "char", "bool");
    private final List<String> primFuncTypes = Arrays.asList("int", "char", "bool", "void");
    private final List<Token> tokens;
    private final List<String> externWinCallList = new ArrayList<>();
    private final List<String> usedClasses = new ArrayList<>();
    private final Map<String, SubroutineSignature> subroutineSignatures = new LinkedHashMap<>();
    private final List<PendingCall> pendingCalls = new ArrayList<>();
    private String className;
    private String mainFuncName;
    private int index;
    private Token currentToken;
    private boolean wasReturn = false;
    private final long compilationTime;
    private final SymbolTable symbolTable;
    private final VMWriter writer;
    private int uniqueNumber = 0;
    private final Map<String, Integer> staticCountByClass = new LinkedHashMap<>();
    private String currentSubroutineReturnType = null;

    public ParserEngine(List<Token> tokens, String filename) {
        this.tokens = tokens;
        this.className = filename;
        this.index = 0;
        if (tokens.isEmpty()) {
            throw new CompilationException(String.format("ERROR: [%s:%d]: Empty source file", filename, 1));
        }
        this.currentToken = tokens.get(index);
        this.symbolTable = new SymbolTable();
        this.writer = new VMWriter();
        long start = System.currentTimeMillis();
        parseProgram();
        this.compilationTime = System.currentTimeMillis() - start;
        validatePendingCalls();
        validateMain();
    }

    private void parseProgram() {
        parseClass();
        if (index < tokens.size() - 1) {
            acceptToken(); // '}' from end of the class
            parseProgram();
        }
    }

    private void validateMain() {
        for (VM2Asm op : writer.getCode()) {
            if (op instanceof OpFunctionInfo) {
                String funcName = ((OpFunctionInfo)op).getFuncName();
                if (funcName.endsWith(".main")) {
                    mainFuncName = funcName;
                }
            }
        }
        if (mainFuncName == null || mainFuncName.isEmpty()) {
            throw new NoMainFuncException("ERROR: Your program must have main function");
        }
    }

    public List<String> getStatements() {
        List<String> list = new ArrayList<>();
        List<VM2Asm> code = writer.getCode();

        writeHeader(list);
        for (VM2Asm cmd : code) {
            list.add(cmd.getAsmCode());
        }
        writeFooter(list);

        return list;
    }

    private void writeHeader(List<String> asmCode) {
        asmCode.add("extern ExitProcess");
        asmCode.add("extern GetProcessHeap");
        asmCode.add("extern HeapAlloc");
        asmCode.add("extern HeapFree");
        // Custom user win-calls
        for (String wc : externWinCallList) {
            asmCode.add("extern " + wc);
        }
        asmCode.add("global Start\n");
        asmCode.add("section .data");
        asmCode.add("section .bss");
        asmCode.add("\teden_sp resd 1");
        asmCode.add("\teden_lcl resd 1");
        asmCode.add("\teden_arg resd 1");
        asmCode.add("\teden_this resd 1");
        asmCode.add("\teden_that resd 1");
        asmCode.add("\teden_temp resd 1");
        asmCode.add("\teden_r13 resd 1");
        addStaticVariables(asmCode);
        asmCode.add("section .text");
        // Eden Alloc
        asmCode.add(";Expects a number on the stack - how much bytes allocate");
        asmCode.add("eden_alloc:");
        asmCode.add("\tpush eax");
        asmCode.add("\tpush dword [eden_lcl]\n\tpush dword [eden_arg]");
        asmCode.add("\tpush dword [eden_this]\n\tpush dword [eden_that]");
        asmCode.add("\tmov dword eax, [eden_r13]");
        asmCode.add("\tadd eax, 20");
        asmCode.add("\tmov ebx, esp");
        asmCode.add("\tadd ebx, eax");
        asmCode.add("\tmov dword [eden_arg], ebx");
        asmCode.add("\tsub dword [eden_arg], 4");
        asmCode.add("\tmov dword [eden_lcl], esp");
        asmCode.add("; LOGIC HERE");
        asmCode.add("\tmov dword eax, [eden_arg]");
        asmCode.add("\tpush    dword [eax]");        // ; size
        asmCode.add("\tpush    8");                  // ; flags (0 = default, 8 = zeroing memory)
        asmCode.add("\tcall    GetProcessHeap");
        asmCode.add("\tpush    eax");                // ; heap handle
        asmCode.add("\tcall    HeapAlloc");
        asmCode.add("\tjmp eden_return");
        // Eden Free
        asmCode.add(";Expects a pointer on the stack - to de-allocate memory");
        asmCode.add("eden_free:");
        asmCode.add("\tpush eax");
        asmCode.add("\tpush dword [eden_lcl]\n\tpush dword [eden_arg]");
        asmCode.add("\tpush dword [eden_this]\n\tpush dword [eden_that]");
        asmCode.add("\tmov dword eax, [eden_r13]");
        asmCode.add("\tadd eax, 20");
        asmCode.add("\tmov ebx, esp");
        asmCode.add("\tadd ebx, eax");
        asmCode.add("\tmov dword [eden_arg], ebx");
        asmCode.add("\tsub dword [eden_arg], 4");
        asmCode.add("\tmov dword [eden_lcl], esp");
        asmCode.add("\tmov dword eax, [eden_arg]");
        asmCode.add("\tpush    dword [eax]");        //   ; ptr
        asmCode.add("\tpush    0");                  //   ; flags
        asmCode.add("\tcall    GetProcessHeap");
        asmCode.add("\tpush    eax");                // ; heap handle
        asmCode.add("\tcall    HeapFree");
        asmCode.add("\tjmp eden_return");
        // Eden Append Char
        asmCode.add("eden_append_char:");
        asmCode.add(";; base adr, char, shift");
        asmCode.add("\tmov dword [eden_r13], eax"); // ; save return address
        asmCode.add("\tpop ecx");                   // ; shift
        asmCode.add("\tpop ebx");                   // ; char
        asmCode.add("\tpop eax");                   // ; base adr
        asmCode.add("\tpush eax");
        asmCode.add("\tadd eax, ecx");
        asmCode.add("\tmov [eax], ebx");
        asmCode.add("\tjmp [eden_r13]");
        // Eden inner Comparison EQ
        asmCode.add("eden_comp_eq:");
        asmCode.add("\tmov dword [eden_r13], eax");
        asmCode.add("\tpop eax");
        asmCode.add("\tpop ebx");
        asmCode.add("\tcmp ebx, eax");
        asmCode.add("\tje eden_comp_success");
        asmCode.add("\tjmp eden_comp_failure");
        // Eden inner Comparison LT
        asmCode.add("eden_comp_lt:");
        asmCode.add("\tmov dword [eden_r13], eax");
        asmCode.add("\tpop eax");
        asmCode.add("\tpop ebx");
        asmCode.add("\tcmp ebx, eax");
        asmCode.add("\tjl eden_comp_success");
        asmCode.add("\tjmp eden_comp_failure");
        // Eden inner Comparison GT
        asmCode.add("eden_comp_gt:");
        asmCode.add("\tmov dword [eden_r13], eax");
        asmCode.add("\tpop eax");
        asmCode.add("\tpop ebx");
        asmCode.add("\tcmp ebx, eax");
        asmCode.add("\tjg eden_comp_success");
        asmCode.add("\tjmp eden_comp_failure");
        // Comparison failure
        asmCode.add("eden_comp_failure:");
        asmCode.add("\tpush 0");
        asmCode.add("\tjmp eden_comp_end");
        // Comparison success
        asmCode.add("eden_comp_success:");
        asmCode.add("\tpush -1");
        asmCode.add("eden_comp_end:");
        // Jump back from comparison
        asmCode.add("\tjmp [eden_r13]");
        // call return label
        asmCode.add("eden_return:");
        // put return value that is on eax in [arg]
        asmCode.add("\tmov dword ebx, [eden_arg]");
        asmCode.add("\tmov dword [ebx], eax");
        // save new sp for calling function in ebx
        asmCode.add("\tmov dword ebx, [eden_arg]");
        // set sp as local
        asmCode.add("\tmov dword esp, [eden_lcl]");
        // pop that, this, arg, lcl
        asmCode.add("\tpop dword [eden_that]");
        asmCode.add("\tpop dword [eden_this]");
        asmCode.add("\tpop dword [eden_arg]");
        asmCode.add("\tpop dword [eden_lcl]");
        // pop return address into eax
        asmCode.add("\tpop eax");
        // set correct esp now
        asmCode.add("\tmov esp, ebx");
        // jump to return address
        asmCode.add("\tjmp eax");
        asmCode.add("; CODE GENERATION ");
    }

    private void writeFooter(List<String> asmCode) {
        asmCode.add("; CODE GENERATION END ");
        asmCode.add("; User program entry point ");
        asmCode.add("Start:");
        asmCode.add("\tmov [eden_lcl], esp");
        asmCode.add("\tmov [eden_arg], esp");
        asmCode.add("\tsub dword [eden_arg], 4");
        asmCode.add(new OpCall(mainFuncName, 0).getAsmCode());
        asmCode.add("; End of program");
        asmCode.add("eden_exit:");
        asmCode.add("\tpush 0");
        asmCode.add("\tcall ExitProcess");
    }

    private void addStaticVariables(List<String> asmCode) {
        for (Map.Entry<String, Integer> entry : staticCountByClass.entrySet()) {
            for (int i = 0; i < entry.getValue(); i++) {
                asmCode.add("\teden_static_" + entry.getKey() + "_" + i + " resd 1");
            }
        }
    }

    private void printTranslateInfo() {
        System.out.printf("[%s] Translation done in %d ms%n", className, compilationTime);
    }

    private void parseLibs() {
        if (!expectTokenValue(false, "use")) {
            return;
        }
        expectTokenValue("use"); acceptToken();
        String libNameWithPath = expectAndGetStringConstant();
        if (libNameWithPath.isEmpty()) {
            throw error(currentToken, "Filename for include is empty: " + libNameWithPath);
        }

        if (usedClasses.contains(libNameWithPath)) {
            throw error(currentToken, "Class already included: " + libNameWithPath);
        } else {
            usedClasses.add(libNameWithPath);

            Path sourcePath = Paths.get(libNameWithPath);
            if (!Files.exists(sourcePath)) {
                throw error(currentToken, "File does not exists: " + sourcePath);
            }

            try {
                String source = new String(Files.readAllBytes(sourcePath), StandardCharsets.UTF_8);
                Tokenizer tokenizer = new Tokenizer(libNameWithPath, source);
                List<Token> libTokens = tokenizer.getTokenList();
                tokens.addAll(libTokens);
            } catch (IOException e) {
                throw error(currentToken, "Unable to import file: " + sourcePath + ", cause: " + e.getMessage());
            }
        }
        expectTokenValue(";"); acceptToken();

        parseLibs();
    }

    private String extractNameFromPath(String path) {
        int end = 0;
        int start = 0;
        int i = path.length() - 1;
        for (; i > 0; i--) {
            char c = path.charAt(i);
            if (c == '.') {
                end = i;
                break;
            }
        }
        for (; i > 0; i--) {
            char c = path.charAt(i);
            if (c == '/' || c == '\\') {
                start = i;
                break;
            }
        }
        return path.substring(start + 1, end);
    }

    private void parseClass() {
        parseLibs();
        className = extractNameFromPath(currentToken.getFilename());
        expectTokenValue("class"); acceptToken();
        expectTokenValue(className);
        validateClassName();
        parseClassName();
        expectTokenValue("{"); acceptToken();
        parseClassVarDec();
        parseSubroutineDec();
        expectTokenValue("}");
        staticCountByClass.put(className, symbolTable.varCount(SymbolKind.STATIC));
        symbolTable.resetKindCountClass();
        printTranslateInfo();
    }

    private void validateClassName() {
        if (!currentToken.getValue().equals(className)) {
            throw error(currentToken, "Name of the class must be equal to the filename");
        }
    }

    private void parseClassName() {
        if (!Character.isUpperCase(currentToken.getValue().charAt(0))) {
            throw error(currentToken, "Class name must start with the capital letter");
        }
        acceptToken();
    }

    private void parseClassVarDec() {
        while (expectTokenValue(false,"static", "field")) {
            String kind = parseKind(); // static | field
            String type = parseType(); // int | char | bool | className
            parseIdentifiers(kind, type);
            expectTokenValue(";"); acceptToken();
        }
    }

    private String parseKind() {
        String kind = currentToken.getValue();
        acceptToken();
        return kind;
    }

    private String parseType() {
        expectTypeValue(false);
        return currentToken.getValue();
    }

    private void parseSubroutineDec() {
        while (expectTokenValue(false, "constructor", "func", "method")) {
            int subIndex = parseSubroutineKind();
            if (subIndex == 2) { symbolTable.defineSubroutine("this", className, "arg"); }
            String returnType = parseSubroutineType(true);
            String subName = parseIdentifier();
            String fullName = className + "." + subName;
            expectTokenValue("("); acceptToken();
            ParameterListInfo parameterListInfo = parseParameterList();
            expectTokenValue(")"); acceptToken();
            registerSubroutineSignature(fullName, returnType, parameterListInfo.paramTypes, subIndex == 2);
            parseSubroutineBody(subIndex, subName);
            symbolTable.resetKindCountSubroutine();
        }
    }

    private int parseSubroutineKind() {
        int idx = -1;
        switch (currentToken.getValue()) {
            case "constructor": idx = 0; break;
            case "func": idx = 1; break;
            case "method": idx = 2; break;
            default: throw error(currentToken, "Unexpected kind of subroutine");
        }
        acceptToken();
        return idx;
    }

    private String parseSubroutineType(boolean isRoutine) {
        expectTypeValue(isRoutine);
        String resultType = currentToken.getValue();
        acceptToken();
        return resultType;
    }

    private String parseIdentifier() {
        expectIdentifier();
        String name = currentToken.getValue();
        acceptToken();
        return name;
    }

    private ParameterListInfo parseParameterList() {
        boolean isEmpty = expectTokenValue(false, ")");
        if (isEmpty) {
            return new ParameterListInfo(new ArrayList<String>());
        }
        List<String> paramTypes = new ArrayList<>();
        String paramType = parseSubroutineType(false);
        String paramName = parseIdentifier();
        symbolTable.defineSubroutine(paramName, paramType, "arg");
        paramTypes.add(paramType);
        while (!expectTokenValue(false, ")")) {
            if (expectTokenValue( ",")) {
                acceptToken();
                String type = parseType(); acceptToken();
                String name = parseIdentifier();
                symbolTable.defineSubroutine(name, type, "arg");
                paramTypes.add(type);
            } else {
                throw error(currentToken, "Expected ',' or ')' but found");
            }
        }
        return new ParameterListInfo(paramTypes);
    }

    private void parseSubroutineBody(int subIndex, String subName) {
        expectTokenValue("{"); acceptToken();
        parseVarDec();
        // subIndex -> [ 0 - constructor, 1 - function, 2 - method ]
        writeSubroutineDeclaration(subIndex, subName);
        SubroutineSignature signature = subroutineSignatures.get(className + "." + subName);
        currentSubroutineReturnType = signature == null ? TYPE_UNKNOWN : signature.returnType;
        wasReturn = false;
        parseStatements(); // Maybe should check for return type also
        if (!wasReturn) {
            throw error(currentToken, "Every method must return!");
        }
        currentSubroutineReturnType = null;
        expectTokenValue("}"); acceptToken();
    }

    private void parseVarDec() {
        while (expectTokenValue(false,"var")) {
            acceptToken();
            String type = parseType();
            parseIdentifiers("var", type);
            expectTokenValue(";"); acceptToken();
        }
    }

    private void writeSubroutineDeclaration(int subIndex, String subName) {
        writer.writeFunction(className + "." + subName, symbolTable.varCount(SymbolKind.VAR));
        if (subIndex == 0) { // constructor
            writer.writePush(CONSTANT, symbolTable.varCount(SymbolKind.FIELD) * 4);
            writer.writeCall("eden_alloc", 1);
            writer.writePop(POINTER, 0);
        } else if (subIndex == 2) { // method
            writer.writePush(ARGUMENT, 0);
            writer.writePop(POINTER, 0);
        }
    }

    private void parseStatements() {
        while (expectTokenValue(false, LET, IF, WHILE, DO, RETURN)) {
            switch (currentToken.getValue()) {
                case LET: { parseLet(); break; }
                case IF: { parseIf(); break; }
                case WHILE: { parseWhile(); break; }
                case DO: { parseDo(); break; }
                case RETURN: { parseReturn(); wasReturn = true; break; }
                default: break;
            }
        }
    }

    private void parseLet() {
        boolean isArray = false;
        expectTokenValue(LET); acceptToken();
        String variableName = parseIdentifier();
        Variable variable = symbolTable.findVariable(variableName);
        if (expectTokenValue(false, "[")) {
            acceptToken();
            writeVariablePush(variable);
            parseExpression();
            if ("int".contentEquals(variable.getType())) {
                writer.writeConstant("4");
                writer.writeArithmetic(VMCommand.MULTIPLY);
            }
            expectTokenValue("]"); acceptToken();
            writer.writeArithmetic(VMCommand.ADD);
            isArray = true;
        }
        expectTokenValue("="); acceptToken();
        String expressionType = parseExpression();
        validateAssignmentType(variable.getType(), expressionType, currentToken);
        if (isArray) {
            writer.writePop(TEMP, 0);
            writer.writePop(POINTER, 1);
            writer.writePush(TEMP, 0);
            writer.writePop(THAT, 0);
        } else {
            writeVariablePop(variable);
        }
        expectTokenValue(";"); acceptToken();
    }

    private void parseIf() {
        expectTokenValue(IF); acceptToken();
        int unique = getUniqueNumber();
        String l1 = className+".IF_L1_" + unique;
        String l2 = className+".IF_L2_" + unique;
        parseBracketExpression();
        writer.writeArithmetic(VMCommand.NOT);
        writer.writeIfGoto(l1);
        parseBlockStatement();
        writer.writeGoto(l2);
        writer.writeLabel(l1);
        boolean isIfReturn = wasReturn;
        wasReturn = false;
        if (expectTokenValue(false, "else")) {
            acceptToken();
            parseBlockStatement();
            if (isIfReturn ^ wasReturn) {
                throw error(currentToken, "All `if` branches must return if `return` presents at least in one of them");
            }
        }
        writer.writeLabel(l2);
    }

    private void parseBracketExpression() {
        expectTokenValue("("); acceptToken();
        parseExpression();
        expectTokenValue(")"); acceptToken();
    }

    private void parseBlockStatement() {
        expectTokenValue("{"); acceptToken();
        parseStatements();
        expectTokenValue("}"); acceptToken();
    }

    private void parseWhile() {
        expectTokenValue(WHILE); acceptToken();
        int unique = getUniqueNumber();
        String l1 = className + ".WHILE_L1_" + unique;
        String l2 = className + ".WHILE_L2_" + unique;
        writer.writeLabel(l1);
        parseBracketExpression();
        writer.writeArithmetic(VMCommand.NOT);
        writer.writeIfGoto(l2);
        parseBlockStatement();
        writer.writeGoto(l1);
        writer.writeLabel(l2);
    }

    private void parseDo() {
        expectTokenValue(DO); acceptToken();
        subroutineCall();
        expectTokenValue(";"); acceptToken();
        writer.writePop(TEMP, 0); // We don't need to store result in 'do' statement.
    }

    private void parseReturn() {
        expectTokenValue(RETURN); acceptToken();
        String returnType;
        if (!expectTokenValue(false, ";")) {
            returnType = parseExpression();
        } else {
            writer.writePush(CONSTANT, 0);
            returnType = "void";
        }
        validateReturnType(returnType, currentToken);
        writer.writeReturn();
        expectTokenValue(";"); acceptToken();
    }

    private String parseExpression() {
        String type = part();
        type = sum(type);
        type = shift(type);
        type = logical(type);
        type = bitwise(type);
        return type;
    }

    private String part() {
        return unary();
    }

    private String unary() {
        boolean hasUnaryMinus = false;
        if (expectTokenValue(false, "+", "-")) {
            hasUnaryMinus = "-".equals(currentToken.getValue());
            acceptToken();
        }
        String type = parseTerm();
        if (hasUnaryMinus) {
            writeOp('-', true);
            return "int";
        }
        return starSlash(type);
    }

    private String starSlash(String leftType) {
        if (expectTokenValue(false, "*")) {
            acceptToken();
            unary();
            writeOp('*', false);
            return starSlash("int");
        }
        if (expectTokenValue(false, "/")) {
            acceptToken();
            unary();
            writeOp('/', false);
            return starSlash("int");
        }
        return leftType;
    }

    private String sum(String leftType) {
        if (expectTokenValue(false, "+")) {
            acceptToken();
            part();
            writeOp('+', false);
            return sum("int");
        }
        if (expectTokenValue(false, "-")) {
            acceptToken();
            part();
            writeOp('-', false);
            return sum("int");
        }
        return leftType;
    }

    private String shift(String leftType) {
        if (expectTokenValue(false, "<<")) {
            acceptToken();
            part();
            sum(TYPE_UNKNOWN);
            writer.writeArithmetic(VMCommand.L_SHIFT);
            return "int";
        }
        if (expectTokenValue(false, ">>")) {
            acceptToken();
            part();
            sum(TYPE_UNKNOWN);
            writer.writeArithmetic(VMCommand.R_SHIFT);
            return "int";
        }
        return leftType;
    }

    private String bitwise(String leftType) {
        if (expectTokenValue(false, "&")) {
            acceptToken();
            part();
            sum(TYPE_UNKNOWN);
            shift(TYPE_UNKNOWN);
            logical(TYPE_UNKNOWN);
            writeOp('&', false);
            return bitwise("int");
        }
        if (expectTokenValue(false, "|")) {
            acceptToken();
            part();
            sum(TYPE_UNKNOWN);
            shift(TYPE_UNKNOWN);
            logical(TYPE_UNKNOWN);
            writeOp('|', false);
            return bitwise("int");
        }
        return leftType;
    }

    private String logical(String leftType) {
        if (expectTokenValue(false, ">")) {
            acceptToken();
            part();
            sum(TYPE_UNKNOWN);
            shift(TYPE_UNKNOWN);
            writeOp('>', false);
            return "bool";
        }
        if (expectTokenValue(false, "<")) {
            acceptToken();
            part();
            sum(TYPE_UNKNOWN);
            shift(TYPE_UNKNOWN);
            writeOp('<', false);
            return "bool";
        }
        if (expectTokenValue(false, "=")) {
            acceptToken();
            part();
            sum(TYPE_UNKNOWN);
            shift(TYPE_UNKNOWN);
            writeOp('=', false);
            return "bool";
        }
        if (expectTokenValue(false, "~")) {
            acceptToken();
            part();
            sum(TYPE_UNKNOWN);
            shift(TYPE_UNKNOWN);
            writeOp('~', false);
            return "bool";
        }
        return leftType;
    }

    private String parseTerm() {
        switch (currentToken.getType()) {
            case INTEGER_CONSTANT: {
                String numConst = currentToken.getValue();
                acceptToken();
                writer.writeConstant(numConst);
                return "int";
            }
            case STRING_CONSTANT: {
                String strConst = currentToken.getValue();
                acceptToken();
                parseString(strConst);
                return TYPE_ARRAY;
            }
            case KEYWORD: {
                String keywordType = parseKeywordConstant();
                acceptToken();
                return keywordType;
            }
            case IDENTIFIER: {
                Token next = getNextToken();
                String value = next.getValue();
                if (value.equals("[")) {
                    String name = parseIdentifier();
                    Variable variable = symbolTable.findVariable(name);
                    writeVariablePush(variable);
                    acceptToken();
                    parseExpression();
                    if ("int".contentEquals(variable.getType())) {
                        writer.writeConstant("4");
                        writer.writeArithmetic(VMCommand.MULTIPLY);
                    }
                    expectTokenValue("]"); acceptToken();
                    writer.writeArithmetic(VMCommand.ADD);
                    next = getNextToken();
                    value = next.getValue();
                    if (value.equals("=")) {
                        acceptToken();
                        parseExpression();
                        writer.writePop(TEMP, 0);
                        writer.writePop(POINTER, 1);
                        writer.writePush(TEMP, 0);
                        writer.writePop(THAT, 0);
                    } else {
                        writer.writePop(POINTER, 1);
                        writer.writePush(THAT, 0);
                    }
                    return variable.getType();
                } else if (value.equals(".") || value.equals("(")) {
                    return subroutineCall();
                } else {
                    String name = parseIdentifier();
                    Variable variable = symbolTable.findVariable(name);
                    writeVariablePush(variable);
                    return variable.getType();
                }
            }
            case SYMBOL: {
                if (expectTokenValue(false, "-", "~")) {
                    String symbol = currentToken.getValue();
                    acceptToken();
                    String innerType = parseTerm();
                    final String symbols = "-~";
                    writeOp(symbols.charAt(symbols.indexOf(symbol)), true);
                    return "~".equals(symbol) ? "bool" : innerType;
                }
                expectTokenValue("("); acceptToken();
                String type = parseExpression();
                expectTokenValue(")"); acceptToken();
                return type;
            }
            default: throw error(currentToken, "Can't be right");
        }
    }

    private void parseString(String inputStr) {
        writer.writePush(CONSTANT, inputStr.length());
        writer.writeCall("eden_alloc", 1);
        for (int i = 0; i < inputStr.length(); i++) {
            writer.writePush(CONSTANT, inputStr.charAt(i));
            writer.writePush(CONSTANT, i);
            writer.writeCall("eden_append_char", 3); // 0 is String base address, 1 is char, 2 shift
        }
    }

    private String parseKeywordConstant() {
        switch (currentToken.getValue()) {
            case "true": { // True is -1
                writer.writePush(CONSTANT, 1);
                writer.writeArithmetic(VMCommand.NEG);
                return "bool";
            }
            case "false":
            case "null": {
                writer.writePush(CONSTANT, 0);
                return "false".equals(currentToken.getValue()) ? "bool" : TYPE_NULL;
            }
            case "this": {
                writer.writePush(POINTER, 0);
                return className;
            }
            case ALLOC: {
                expectTokenValue(ALLOC); acceptToken();
                expectTokenValue("("); acceptToken();
                ExpressionListInfo expressionListInfo = parseExpressionList();
                expectTokenValue(")"); // Does not accept here, cause after keyword constant acceptToken will call.
                writer.writeCall("eden_alloc", expressionListInfo.count);
                return "int";
            }
            case FREE: {
                expectTokenValue(FREE); acceptToken();
                expectTokenValue("("); acceptToken();
                ExpressionListInfo expressionListInfo = parseExpressionList();
                expectTokenValue(")"); // Does not accept here, cause after keyword constant acceptToken will call.
                writer.writeCall("eden_free", expressionListInfo.count);
                return "int";
            }
            case "win": {
                expectTokenValue(WIN); acceptToken();
                expectTokenValue("("); acceptToken();
                String winCallName = expectAndGetStringConstant();
                if (expectTokenValue(false, ",")) { acceptToken(); }
                ExpressionListInfo expressionListInfo = parseExpressionList();
                int nArgs = expressionListInfo.count;
                if (nArgs != 0) {
                    List<VM2Asm> currentCode = writer.getCode();
                    List<VM2Asm> tmpList = new ArrayList<>();
                    for (int i = currentCode.size() - 1, c = 0; c < nArgs; c++, i--) {
                        tmpList.add(currentCode.get(i));
                        currentCode.remove(i);
                    }
                    currentCode.addAll(tmpList);
                }
                writer.writeRawCall(winCallName);
                if (!externWinCallList.contains(winCallName)) { externWinCallList.add(winCallName); }
                expectTokenValue(")"); // Does not accept here, cause after keyword constant acceptToken will call.
                return "int";
            }
            default:
                throw error(currentToken, "Unknown keyword");
        }
    }

    private void writeOp(char op, boolean isUnary) {
        switch (op) {
            case '+': writer.writeArithmetic(VMCommand.ADD); break;
            case '-': {
                if (isUnary) {
                    writer.writeArithmetic(VMCommand.NEG);
                } else {
                    writer.writeArithmetic(VMCommand.SUB);
                }
            } break;
            case '*': writer.writeArithmetic(VMCommand.MULTIPLY); break;
            case '/': writer.writeArithmetic(VMCommand.DIVIDE); break;
            case '=': writer.writeArithmetic(VMCommand.EQ, className+"_RT_" + getUniqueNumber()); break;
            case '<': writer.writeArithmetic(VMCommand.LT, className+"_RT_" + getUniqueNumber()); break;
            case '>': writer.writeArithmetic(VMCommand.GT, className+"_RT_" + getUniqueNumber()); break;
            case '&': writer.writeArithmetic(VMCommand.AND); break;
            case '|': writer.writeArithmetic(VMCommand.OR); break;
            case '~': writer.writeArithmetic(VMCommand.NOT); break;
            default: throw new IllegalArgumentException("Not implemented op: " + op);
        }
    }

    private String subroutineCall() {
        // Examples: Math.sqrt() | sqrt() | a.sqrt()
        String callName;
        Token callToken = currentToken;
        int nArgs = 0;
        List<String> actualArgTypes = new ArrayList<>();
        String identifierName = parseIdentifier();
        if (expectTokenValue(false, ".")) {
            acceptToken();
            String subName = parseIdentifier();
            try {
                // a.calculate()
                Variable variable = symbolTable.findVariable(identifierName);
                writeVariablePush(variable);
                nArgs++;
                actualArgTypes.add(variable.getType());
                callName = variable.getType() + "." + subName;
            } catch (RuntimeException ignored) {
                // Math.sqrt()
                callName = identifierName + "." + subName;
            }
        } else {
            // sqrt(); // We assume that in this case function sqrt belongs to the current class.
            callName = className + "." + identifierName;
        }
        expectTokenValue("("); acceptToken();
        ExpressionListInfo expressionListInfo = parseExpressionList();
        nArgs += expressionListInfo.count;
        actualArgTypes.addAll(expressionListInfo.expressionTypes);
        expectTokenValue(")"); acceptToken();
        pendingCalls.add(new PendingCall(callName, nArgs, actualArgTypes, callToken));
        writer.writeCall(callName, nArgs);
        SubroutineSignature knownSignature = subroutineSignatures.get(callName);
        if (knownSignature != null) {
            return knownSignature.returnType;
        }
        return TYPE_UNKNOWN;
    }

    private ExpressionListInfo parseExpressionList() {
        if (expectTokenValue(false, ")")) {
            return new ExpressionListInfo(0, new ArrayList<String>());
        }
        int count = 1;
        List<String> expressionTypes = new ArrayList<>();
        expressionTypes.add(parseExpression());
        while (!expectTokenValue(false, ")")) {
            if (expectTokenValue( ",")) {
                acceptToken();
                expressionTypes.add(parseExpression());
                count++;
            } else {
                throw error(currentToken, "Expected ',' or ')' but found");
            }
        }
        return new ExpressionListInfo(count, expressionTypes);
    }

    private void parseIdentifiers(String kind, String type) {
        do {
            acceptToken();
            expectIdentifier(); //varName: identifier
            if ("var".equals(kind)) {
                symbolTable.defineSubroutine(currentToken.getValue(), type, kind);
            } else {
                symbolTable.defineClass(currentToken.getValue(), type, kind);
            }
            acceptToken();
        } while (expectTokenValue(false, ","));
    }

    private String expectAndGetStringConstant() {
        Token.TokenType type = currentToken.getType();
        if (type != Token.TokenType.STRING_CONSTANT) {
            throw error(currentToken, String.format("expected [%s], but found [%s `%s`]",
                    Token.TokenType.STRING_CONSTANT, type, currentToken.getValue()));
        }
        String strConstWinCallName = currentToken.getValue();
        acceptToken();
        return strConstWinCallName;
    }

    private void expectTypeValue(boolean isFunc) {
        String tokenValue = currentToken.getValue();
        boolean isPrimitiveType = isFunc ? primFuncTypes.contains(tokenValue) : primTypes.contains(tokenValue);
        boolean isClassName = Character.isUpperCase(tokenValue.charAt(0));
        if (!isPrimitiveType && !isClassName) {
            throw error(currentToken, String.format("expected primitive type or Class, but found [%s]", tokenValue));
        }
    }

    private void expectIdentifier() {
        Token.TokenType type = currentToken.getType();
        if (!type.equals(Token.TokenType.IDENTIFIER)) {
            throw error(currentToken, String.format("expected [%s], but found [%s `%s`]",
                    Token.TokenType.IDENTIFIER, type, currentToken.getValue()));
        }
    }

    private boolean expectTokenValue(String... expected) {
        return expectTokenValue(true, expected);
    }

    private boolean expectTokenValue(boolean isRequired, String... expected) {
        String tokenValue = currentToken.getValue();
        boolean isContain = Arrays.asList(expected).contains(tokenValue);
        if (!isContain && isRequired) {
            throw error(currentToken, String.format("expected %s, but found [%s]", Arrays.toString(expected), tokenValue));
        }
        return isContain;
    }

    private Token getNextToken() {
        if (index + 1 < tokens.size()) {
            return tokens.get(index + 1);
        }
        return eofToken();
    }

    private void acceptToken() {
        if (index + 1 >= tokens.size()) {
            throw error(currentToken, "Unexpected end of input");
        }
        currentToken = tokens.get(++index);
    }

    private CompilationException error(Token token, String message) {
        return new CompilationException(String.format("ERROR: [%s:%d]: %s", token.getFilename(), token.getLine(), message));
    }

    private Token eofToken() {
        Token last = tokens.get(tokens.size() - 1);
        return new Token("<EOF>", Token.TokenType.SYMBOL, last.getFilename(), last.getLine());
    }

    private int getUniqueNumber() {
        return uniqueNumber++;
    }

    private void writeVariablePush(Variable variable) {
        if ("static".equals(variable.getKind())) {
            writer.writePushStatic(className, variable.getIndex());
            return;
        }
        writer.writePush(variable.getKind(), variable.getIndex());
    }

    private void writeVariablePop(Variable variable) {
        if ("static".equals(variable.getKind())) {
            writer.writePopStatic(className, variable.getIndex());
            return;
        }
        writer.writePop(variable.getKind(), variable.getIndex());
    }

    private void registerSubroutineSignature(String fullName, String returnType, List<String> parameterTypes, boolean method) {
        if (subroutineSignatures.containsKey(fullName)) {
            throw error(currentToken, "Subroutine already defined: " + fullName);
        }
        subroutineSignatures.put(fullName, new SubroutineSignature(fullName, returnType, parameterTypes, method));
    }

    private void validatePendingCalls() {
        for (PendingCall call : pendingCalls) {
            SubroutineSignature signature = subroutineSignatures.get(call.callName);
            if (signature == null) {
                throw error(call.token, "Unknown function or method: " + call.callName);
            }
            int expectedArgCount = signature.method ? signature.getDeclaredArgCount() + 1 : signature.getDeclaredArgCount();
            if (call.actualArgCount != expectedArgCount) {
                throw error(call.token, String.format("Wrong argument count for %s: expected %d, got %d",
                        call.callName, expectedArgCount, call.actualArgCount));
            }
            List<String> expectedTypes = signature.getExpectedArgumentTypes();
            for (int i = 0; i < expectedTypes.size(); i++) {
                String expectedType = expectedTypes.get(i);
                String actualType = i < call.actualArgTypes.size() ? call.actualArgTypes.get(i) : TYPE_UNKNOWN;
                if (!isAssignable(expectedType, actualType)) {
                    throw error(call.token, String.format("Wrong argument type for %s at position %d: expected %s, got %s",
                            call.callName, i + 1, expectedType, actualType));
                }
            }
        }
    }

    private void validateAssignmentType(String expectedType, String actualType, Token token) {
        if (!isAssignable(expectedType, actualType)) {
            throw error(token, String.format("Type mismatch in assignment: expected %s, got %s", expectedType, actualType));
        }
    }

    private boolean isAssignable(String expectedType, String actualType) {
        if (actualType == null || TYPE_UNKNOWN.equals(actualType)) {
            return true;
        }
        if (expectedType.equals(actualType)) {
            return true;
        }
        if (("int".equals(expectedType) && "char".equals(actualType))
                || ("char".equals(expectedType) && "int".equals(actualType))) {
            return true;
        }
        if (TYPE_NULL.equals(actualType) && !isPrimitiveTypeName(expectedType)) {
            return true;
        }
        return false;
    }

    private boolean isPrimitiveTypeName(String type) {
        return "int".equals(type) || "char".equals(type) || "bool".equals(type) || "void".equals(type);
    }

    private void validateReturnType(String actualReturnType, Token token) {
        if (currentSubroutineReturnType == null || TYPE_UNKNOWN.equals(currentSubroutineReturnType)) {
            return;
        }
        if ("void".equals(currentSubroutineReturnType)) {
            if (!"void".equals(actualReturnType)) {
                throw error(token, String.format("Wrong return type: expected void, got %s", actualReturnType));
            }
            return;
        }
        if ("void".equals(actualReturnType)) {
            throw error(token, String.format("Wrong return type: expected %s, got void", currentSubroutineReturnType));
        }
        if (!isAssignable(currentSubroutineReturnType, actualReturnType)) {
            throw error(token, String.format("Wrong return type: expected %s, got %s",
                    currentSubroutineReturnType, actualReturnType));
        }
    }

    private static class SubroutineSignature {
        private final String fullName;
        private final String returnType;
        private final List<String> parameterTypes;
        private final boolean method;

        private SubroutineSignature(String fullName, String returnType, List<String> parameterTypes, boolean method) {
            this.fullName = fullName;
            this.returnType = returnType;
            this.parameterTypes = new ArrayList<>(parameterTypes);
            this.method = method;
        }

        private int getDeclaredArgCount() {
            return parameterTypes.size();
        }

        private List<String> getExpectedArgumentTypes() {
            List<String> result = new ArrayList<>();
            if (method) {
                result.add(extractClassName(fullName));
            }
            result.addAll(parameterTypes);
            return result;
        }

        private static String extractClassName(String fullName) {
            int idx = fullName.indexOf('.');
            return idx == -1 ? fullName : fullName.substring(0, idx);
        }
    }

    private static class PendingCall {
        private final String callName;
        private final int actualArgCount;
        private final List<String> actualArgTypes;
        private final Token token;

        private PendingCall(String callName, int actualArgCount, List<String> actualArgTypes, Token token) {
            this.callName = callName;
            this.actualArgCount = actualArgCount;
            this.actualArgTypes = new ArrayList<>(actualArgTypes);
            this.token = token;
        }
    }

    private static class ParameterListInfo {
        private final List<String> paramTypes;

        private ParameterListInfo(List<String> paramTypes) {
            this.paramTypes = paramTypes;
        }
    }

    private static class ExpressionListInfo {
        private final int count;
        private final List<String> expressionTypes;

        private ExpressionListInfo(int count, List<String> expressionTypes) {
            this.count = count;
            this.expressionTypes = expressionTypes;
        }
    }
}
