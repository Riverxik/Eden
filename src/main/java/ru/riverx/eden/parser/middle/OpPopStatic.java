package ru.riverx.eden.parser.middle;

public class OpPopStatic implements VM2Asm {

    private final String className;
    private final int index;

    public OpPopStatic(String className, int index) {
        this.className = className;
        this.index = index;
    }

    @Override
    public String getAsmCode() {
        return "; Pop static " + className + "." + index +
                "\n\tpop eax" +
                "\n\tmov dword [eden_static_" + className + "_" + index + "], eax";
    }
}
