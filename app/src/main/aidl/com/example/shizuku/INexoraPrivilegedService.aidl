package com.example.shizuku;

interface INexoraPrivilegedService {
    void destroy() = 16777114;
    String applyTouchSensitivity(float sensiX, float sensiY, boolean touchBoost) = 1;
    String resetTouchSensitivity() = 2;
    String getForegroundPackage() = 6;
    String applyDragCurve(float sensiX, float sensiY, boolean dragEnabled, float dragIntensity, boolean touchBoost) = 9;
    String injectDragSwipe(float startX, float startY, float endX, float endY, int durationMs) = 10;
    String resetResolutionAndDensity() = 13;
    String injectTap(float x, float y) = 14;
    String setRefreshRateHz(int hz) = 15;
    String resetRefreshRate() = 16;
    String captureScreenshot(String outputPath) = 17;
    String startScreenRecording(String outputPath) = 18;
    String stopScreenRecording() = 19;
    boolean isScreenRecordingActive() = 36;
    String forceStopPackage(String packageName) = 20;
    String setSystemAnimationScale(float scale) = 21;
    String setFixedPerformanceMode(boolean enabled) = 22;
    String setBatterySaverMode(boolean enabled) = 23;
    String applyTouchProfile(float sensiX, float sensiY, boolean sensiEnabled, boolean acceleration, boolean dragEnabled, float dragIntensity, boolean touchBoost) = 25;
    String injectDragSwipeHold(float startX, float startY, float endX, float endY, int moveDurationMs, int holdDurationMs, int initialDelayMs) = 27;
    String setStableAimTuning(boolean enabled, int stablePercent) = 28;
    String updateNativeTouchMotor(int screenW, int screenH, int rotation, boolean dragEnabled, int dragPercent, float dragCxPx, float dragCyPx, float dragRadiusPx, boolean stableEnabled, int stablePercent, int stableDelayMs, float stableCxPx, float stableCyPx, float stableRadiusPx, boolean focusEnabled, float focusCxPx, float focusCyPx, float focusRadiusPx, int touchAreaMode, boolean sensiEnabled, boolean sensiAccel, float sensiX, float sensiY) = 29;
    String stopNativeTouchMotor() = 30;
    String getNativeTouchMotorStatus() = 31;
    String updateSensitivityCurve(int curveMode, float midX, float midY, int smoothing, float deadzonePx) = 37;
    String readSessionTouchSetting(String key) = 40;
    void writeSessionTouchSetting(String key, String value) = 41;
    String applyPixel70(String packageName) = 39;
}
