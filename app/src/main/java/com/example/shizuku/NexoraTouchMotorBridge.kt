package com.example.shizuku

import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

internal object NexoraTouchMotorBridge {
    private val timer = ScheduledThreadPoolExecutor(1).apply { removeOnCancelPolicy = true }
    private var expiry: ScheduledFuture<*>? = null
    private var generation = 0L
    private var loaded = false
    private var active = false

    private external fun nativeStartOrUpdateMotor(
        w: Int, h: Int, rotation: Int,
        drag: Boolean, percent: Int, dx: Float, dy: Float, dr: Float,
        stable: Boolean, strength: Int, delay: Int, ax: Float, ay: Float, ar: Float,
        focus: Boolean, fx: Float, fy: Float, fr: Float, area: Int,
        enabled: Boolean, infiniteY: Boolean, sx: Float, sy: Float
    ): String
    private external fun nativeStopMotor(): String

    @Synchronized fun stop(): String {
        generation++
        expiry?.cancel(false)
        expiry = null
        if (!active) return "STANDBY"
        active = false
        return nativeStopMotor()
    }

    @Synchronized fun sync(w: Int, h: Int, rotation: Int, enabled: Boolean, x: Float, y: Float, infiniteY: Boolean): String {
        if (!enabled || w < 100 || h < 100 || !x.isFinite() || !y.isFinite() ||
            (x == 1f && y == 1f)) return stop()
        return try {
            if (!loaded) {
                System.loadLibrary("nexora_touch_motor")
                loaded = true
            }
            val status = nativeStartOrUpdateMotor(w, h, rotation,
                false, 0, 0f, 0f, 0f, false, 0, 0, 0f, 0f, 0f,
                false, 0f, 0f, 0f, 0, true, infiniteY, x, y)
            active = status.startsWith("ATIVO")
            expiry?.cancel(false)
            val ticket = ++generation
            if (active) {
                expiry = timer.schedule(Runnable {
                    synchronized(this) { if (ticket == generation) stop() }
                }, 3L, TimeUnit.SECONDS)
            }
            status
        } catch (e: LinkageError) {
            "JNI: " + e.message
        }
    }
}
