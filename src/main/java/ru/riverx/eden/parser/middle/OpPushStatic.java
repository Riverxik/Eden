package ru.riverx.eden.parser.middle;

public class OpPushStatic implements VM2Asm {

    private final String className;
    private final int index;

    public OpPushStatic(String className, int index) {
        this.className = className;
        this.index = index;
    }

    @Override
    public String getAsmCode() {
        return "; Push static " + className + "." + index +
                "\n\tpush dword [eden_static_" + className + "_" + index + "]";
    }
}
