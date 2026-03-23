package ru.riverx.eden.semantic;

import ru.riverx.eden.exceptions.CompilationException;
import ru.riverx.eden.tokenizer.Token;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

public class SemanticAnalyzer {
    public static final String TYPE_UNKNOWN = "unknown";
    private static final String TYPE_NULL = "null";

    private final SignatureTable signatureTable;
    private final List<PendingCall> pendingCalls = new ArrayList<>();
    private final BiFunction<Token, String, CompilationException> errorFactory;
    private String currentSubroutineReturnType = null;

    public SemanticAnalyzer(SignatureTable signatureTable, BiFunction<Token, String, CompilationException> errorFactory) {
        this.signatureTable = signatureTable;
        this.errorFactory = errorFactory;
    }

    public void registerSubroutineSignature(String fullName, String returnType, List<String> parameterTypes, boolean method, Token token) {
        if (signatureTable.contains(fullName)) {
            throw error(token, "Subroutine already defined: " + fullName);
        }
        signatureTable.put(fullName, new SubroutineSignature(fullName, returnType, parameterTypes, method));
    }

    public void enterSubroutine(String fullName) {
        SubroutineSignature signature = signatureTable.get(fullName);
        currentSubroutineReturnType = signature == null ? TYPE_UNKNOWN : signature.getReturnType();
    }

    public void exitSubroutine() {
        currentSubroutineReturnType = null;
    }

    public void recordPendingCall(String callName, int nArgs, List<String> actualArgTypes, Token token) {
        pendingCalls.add(new PendingCall(callName, nArgs, actualArgTypes, token));
    }

    public String getKnownReturnType(String callName) {
        SubroutineSignature knownSignature = signatureTable.get(callName);
        if (knownSignature != null) {
            return knownSignature.getReturnType();
        }
        return TYPE_UNKNOWN;
    }

    public void validatePendingCalls() {
        for (PendingCall call : pendingCalls) {
            SubroutineSignature signature = signatureTable.get(call.getCallName());
            if (signature == null) {
                throw error(call.getToken(), "Unknown function or method: " + call.getCallName());
            }
            int expectedArgCount = signature.getExpectedArgumentTypes().size();
            if (call.getActualArgCount() != expectedArgCount) {
                throw error(call.getToken(), String.format("Wrong argument count for %s: expected %d, got %d",
                        call.getCallName(), expectedArgCount, call.getActualArgCount()));
            }
            List<String> expectedTypes = signature.getExpectedArgumentTypes();
            for (int i = 0; i < expectedTypes.size(); i++) {
                String expectedType = expectedTypes.get(i);
                String actualType = i < call.getActualArgTypes().size() ? call.getActualArgTypes().get(i) : TYPE_UNKNOWN;
                if (!isAssignable(expectedType, actualType)) {
                    throw error(call.getToken(), String.format("Wrong argument type for %s at position %d: expected %s, got %s",
                            call.getCallName(), i + 1, expectedType, actualType));
                }
            }
        }
    }

    public void validateAssignmentType(String expectedType, String actualType, Token token) {
        if (!isAssignable(expectedType, actualType)) {
            throw error(token, String.format("Type mismatch in assignment: expected %s, got %s", expectedType, actualType));
        }
    }

    public void validateReturnType(String actualReturnType, Token token) {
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

    private CompilationException error(Token token, String message) {
        return errorFactory.apply(token, message);
    }
}
