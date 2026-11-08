package ru.riverx.eden.exceptions;

public class UndefinedVariableException extends CompilationException {
    public UndefinedVariableException(String message) {
        super("ERROR: " + message);
    }
}
