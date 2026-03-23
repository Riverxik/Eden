package ru.riverx.eden.semantic;

import java.util.ArrayList;
import java.util.List;

public class SubroutineSignature {
    private final String fullName;
    private final String returnType;
    private final List<String> parameterTypes;
    private final boolean method;

    public SubroutineSignature(String fullName, String returnType, List<String> parameterTypes, boolean method) {
        this.fullName = fullName;
        this.returnType = returnType;
        this.parameterTypes = new ArrayList<>(parameterTypes);
        this.method = method;
    }

    public String getReturnType() {
        return returnType;
    }

    public int getDeclaredArgCount() {
        return parameterTypes.size();
    }

    public List<String> getExpectedArgumentTypes() {
        List<String> result = new ArrayList<>();
        if (method) {
            result.add(extractClassName(fullName));
        }
        result.addAll(parameterTypes);
        return result;
    }

    private static String extractClassName(String name) {
        int idx = name.indexOf('.');
        return idx == -1 ? name : name.substring(0, idx);
    }
}
