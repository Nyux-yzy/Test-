package com.example.shizuku;

interface IZayonPrivilegedService {
    void destroy() = 16777114;
    String applyTouchSensitivity(float sensiX, float sensiY, boolean touchBoost) = 1;
    String resetTouchSensitivity() = 2;
    String applyReducedGraphics(String packageName, float downscaleFactor, boolean performanceMode) = 3;
    String resetReducedGraphics(String packageName) = 4;
    String getGameGraphicsStatus(String packageName) = 5;
    String getForegroundPackage() = 6;
    String applyTexturaLeve(String packageName, float downscaleFactor, boolean crispPixels, boolean steppedDistance, boolean performanceMode, float sensiX, float sensiY, boolean touchBoost, boolean preserveSensiAndHud, boolean forceGpu) = 7;
    String forceGpuGraphics(String packageName, float lodScale, boolean forceAngleVulkan, boolean performanceMode) = 8;
    String applyDragCurve(float sensiX, float sensiY, boolean dragEnabled, float dragIntensity, boolean touchBoost) = 9;
    String injectDragSwipe(float startX, float startY, float endX, float endY, int durationMs) = 10;
    String getDisplayOverrideStatus() = 11;
    String applyResolutionAndDensity(int widthPx, int heightPx, int densityDpi) = 12;
    String resetResolutionAndDensity() = 13;
}
