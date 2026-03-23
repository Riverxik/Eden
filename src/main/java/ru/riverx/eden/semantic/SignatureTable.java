package ru.riverx.eden.semantic;

import java.util.LinkedHashMap;
import java.util.Map;

public class SignatureTable {
    private final Map<String, SubroutineSignature> signatures = new LinkedHashMap<>();

    public boolean contains(String fullName) {
        return signatures.containsKey(fullName);
    }

    public void put(String fullName, SubroutineSignature signature) {
        signatures.put(fullName, signature);
    }

    public SubroutineSignature get(String fullName) {
        return signatures.get(fullName);
    }
}
