package ru.riverx.eden.semantic;

import ru.riverx.eden.tokenizer.Token;

import java.util.ArrayList;
import java.util.List;

public class PendingCall {
    private final String callName;
    private final int actualArgCount;
    private final List<String> actualArgTypes;
    private final Token token;

    public PendingCall(String callName, int actualArgCount, List<String> actualArgTypes, Token token) {
        this.callName = callName;
        this.actualArgCount = actualArgCount;
        this.actualArgTypes = new ArrayList<>(actualArgTypes);
        this.token = token;
    }

    public String getCallName() {
        return callName;
    }

    public int getActualArgCount() {
        return actualArgCount;
    }

    public List<String> getActualArgTypes() {
        return actualArgTypes;
    }

    public Token getToken() {
        return token;
    }
}
