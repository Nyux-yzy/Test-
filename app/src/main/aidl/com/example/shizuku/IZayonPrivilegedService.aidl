package com.example.shizuku;

interface IZayonPrivilegedService {
    void destroy() = 16777114;
    String applyTouchAndDpi(int pointerSpeed, int targetDensityDpi) = 1;
    String resetTouchAndDpi() = 2;
    String applyReducedGraphics(String packageName, float downscaleFactor, boolean performanceMode) = 3;
    String resetReducedGraphics(String packageName) = 4;
    String getDisplayBaseline() = 5;
}
