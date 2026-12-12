cmd notification post -S bigtext -t "AIM_SUPER" "UNINSTALL_PROGRESS" "Proses Instalasi Dimulai..." > /dev/null 2>&1
sleep 2

for i in 10 30 50 70 90 100
do
    cmd notification post -S bigtext -t "AIM_SUPER" "UNINSTALL_PROGRESS" "DONE UNINSTALL REMOVE ALL TWEAK SUCCES: $i%" > /dev/null 2>&1
    sleep 1
done

echo ""
echo "█▓▒▒░░░SUPER AIM░░░▒▒▓█"
echo ""
sleep 0.5
echo "┌───────────────────────────────────────┐"
echo "│         DEVICE AND HARDWARE INFO      │"
echo "├───────────────────────────────────────┤"
echo "│ 📱 Device   : $(getprop ro.product.manufacturer) $(getprop ro.product.model) │"
echo "│ ⚙️ CPU      : $(getprop ro.board.platform) │"
echo "│ 🎮 GPU      : $(getprop ro.hardware) │"
echo "│ 📲 Android  : $(getprop ro.build.version.release) │"
echo "│ 🔥 Thermal  : $(cat /sys/class/thermal/thermal_zone0/temp)°C │"
echo "│ 🔰 Kernel   : $(uname -r) │"
echo "│ 🔹 Build    : $(getprop ro.build.display.id) │"
echo "│ 🛑 Root     : $(if [ $(id -u) -eq 0 ]; then echo 'Yes'; else echo 'No'; fi) │"
echo "│ 🔗 SELinux  : $(getenforce) │"
echo "└───────────────────────────────────────┘"
echo ""
echo "█▓▒▒░░░WELCOME TO UNINSTALL░░░▒▒▓█"
echo ""
sleep 0.5
echo ""
echo "
██████╗░███████╗██╗░░░░░███████╗████████╗███████╗
██╔══██╗██╔════╝██║░░░░░██╔════╝╚══██╔══╝██╔════╝
██║░░██║█████╗░░██║░░░░░█████╗░░░░░██║░░░█████╗░░
██║░░██║██╔══╝░░██║░░░░░██╔══╝░░░░░██║░░░██╔══╝░░
██████╔╝███████╗███████╗███████╗░░░██║░░░███████╗
╚═════╝░╚══════╝╚══════╝╚══════╝░░░╚═╝░░░╚══════╝"
sleep 3
# Uninstall Tweak V5

# Uninstall Pengaturan Refresh Rate dan AIM
(
    settings delete global block_untrusted_touches 
    settings delete system R.integer.config_defaultRefreshRate
    settings delete system PEAK_REFRESH_RATE
    settings delete system R.integer.config_defaultPeakRefreshRate
    settings delete system MIN_REFRESH_RATE
    settings delete system peak.refresh.rate
    settings delete system peak_refresh_rate
    settings delete global surface_flinger.use_content_detection_for_refresh_rate
    settings delete global surface_flinger.set_touch_timer_ms
    settings delete global surface_flinger.set_idle_timer_ms
    settings delete global surface_flinger.set_display_power_timer_ms
    settings delete system display_refresh_mode
    settings delete system min_refresh_rate
    settings delete system user.screen.refresh.rate
    settings delete system user.refresh.rate
    settings delete system user_refresh_rate
    settings delete system user_screen_refresh_rate
    settings delete system custom.game.access.com.pubg.mobile.fps
    settings delete system custom.game.access.com.pubglite.fps
    settings delete system custom.game.access.com.netease.newspike.fps
    settings delete system custom.game.access.com.dts.freefireth.fps
    settings delete system custom.game.access.com.dts.freefiremax.fps
    settings delete system custom.game.access.com.garena.game.codm.fps
    settings delete system custom.game.access.com.activision.callofduty.warzone.fps
    settings delete system pointer.speed
    settings delete system pointer.speed
) >/dev/null 2>&1

# Uninstall Fix Gyro Delay
(
    settings delete global Sensor.TYPE_ORIENTATION
    settings delete global Sensor.TYPE_ACCELEROMETER
    settings delete global Sensor.TYPE_MAGENTIC_FIELD
    settings delete global SensorManager.getRotationMatrix
    settings delete global SensorManager.getOrientation
    settings delete global Surface.ROTATION
) >/dev/null 2>&1

# Uninstall Acceleration Tweaks
(
    setprop debug.performance.tuning ""
    setprop debug.enabletr ""
    setprop debug.overlayui.enable ""
    settings delete global config.disable.hw.accel
    settings delete global product.gpu.driver
    settings delete global config.enable.hw.accel
    settings delete global sf.compbypass.enable
    settings delete global sf.blurs.are.expensive
    settings delete global surface.flinger.supports.background.blur
    setprop debug.sf.hw ""
    setprop debug.egl.hw ""
    setprop debug.gralloc.gfx.ubwc.disable ""
    setprop debug.mdpcomp.logs ""
    setprop debug.sf.enable.hwc.vds ""
    setprop debug.sf.enable.gl.backpressure ""
    setprop debug.sf.latch.unsignaled ""
    settings delete system boot.fps
    settings delete global qti.core.ctl.max.cpu
    settings delete global qti.core.ctl.min.cpu
) >/dev/null 2>&1

(
#V4AIM SUPER - Uninstall
settings delete system TYPE.TOUCH_SPEED
settings delete system TYPE_VIEW_HOVER_ENTER
settings delete system TYPE_VIEW_HOVER_EXIT
setprop debug.Touch_xRotation ""
settings delete system one-click_apply
settings delete system touchX.debuggable
settings delete system service.gestures.speed
settings delete system Mouse.raiz.ci_scripts
settings delete system SlideOnPress
settings delete system map_area_each_Screen_tap
settings delete system Screen.autoclickToLandscapeRight
settings delete system Screen.autoclickToPortrait
settings delete system Screen.autoclickToPortraitUpsideDown
settings delete system Screen.autoclickToLandscapeLeft
# Menghapus pengaturan NV
settings delete system NV_FPSLIMIT
settings delete system NV_POWERMODE
settings delete system NV_PROFVER
settings delete system NV_STEREOCTRL
settings delete system NV_STEREOSEPCHG
settings delete system NV_STEREOSEP
# Menghapus pengaturan Gyro Delay
settings delete system purgeable_assets
settings delete system use_16bpp_alpha
setprop debug.touch.orientationAware ""
setprop debug.touch.size.scale ""
setprop debug.touch.size.isSummed ""
setprop debug.touch.pressure.scale ""
setprop debug.SurfaceOrientation ""
setprop debug.TapDragInterval ""
setprop debug.QuietInterval ""
setprop debug.MovementSpeedRatio ""
settings delete system ui.hw
setprop debug.touch.size.calibration ""
setprop debug.touch.size.bias ""
setprop debug.touch.orientation.calibration ""
setprop debug.touch.distance.calibration ""
setprop debug.touch.distance.scale ""
setprop debug.touch.coverage.calibration ""
setprop debug.touch.gestureMode ""
setprop debug.MultitouchMinDistance ""
setprop debug.MultitouchSettleInterval ""
setprop debug.TapInterval ""
setprop debug.TapSlop ""
# Menghapus pengaturan Aim Boosted
settings delete system dev.pm.dyn_samplingrate
setprop debug.touch.pressure.calibration ""
setprop debug.windowsmgr.max_events_per_sec ""
setprop debug.view.scroll_friction ""
settings delete global min_pointer_dur
setprop debug.touch.deviceType ""
cmd device_config delete touchscreen input_drag_min_switch_speed
pm log-visibility --enable "$2"
pm log-visibility --enable "$1"
settings delete system device_config.runtime_native.usap_pool_enabled
setprop debug.touch.pressure.calibration ""
settings delete system touch_switch_set_touchscreen
settings delete system touchpanel_game_switch_enable
settings delete system touchpanel_oppo_tp_direction
settings delete system touchpanel_oppo_tp_limit_enable
settings delete system touchpanel_oplus_tp_limit_enable
settings delete system use_dithering
settings delete system double_tap_timeout
settings delete system haptic_feedback_duration
settings delete system pointer_gesture_duration
settings delete system pointer_speed
settings delete system touch_sensitivity
settings delete system touch_slop
settings delete global DragMinSwitchSpeed
settings delete global SwipeMaxWidthRatio
settings delete system MovementSpeedRatio
settings delete system ZoomSpeedRatio
settings delete system SwipeTransitionAngleCosine
settings delete system mot.proximity.distance
settings delete system mot.proximity.delay
settings delete system PointerVelocityControlParameters
settings delete system lowThreshold
settings delete system highThreshold
settings delete system VirtualKeyQuietTime
settings delete system KeyRepeatDelay
settings delete system KeyRepeatTimeout
settings delete system stune_background_schedtune.boost
settings delete system stune_background_schedtune.prefer_idle
settings delete system stune_background_schedtune.colocate
settings delete system stune_background_schedtune.sched_boost_enabled
settings delete system stune_foreground_schedtune.boost
settings delete system stune_foreground_schedtune.prefer_idle
settings delete system stune_foreground_schedtune.colocate
settings delete system stune_foreground_schedtune.sched_boost_enabled
settings delete system stune_rt_schedtune.boost
settings delete system stune_rt_schedtune.prefer_idle
settings delete system stune_rt_schedtune.colocate
settings delete system stune_rt_schedtune.sched_boost_enabled
) >/dev/null 2>&1

(
# Mengembalikan Pengaturan Sensitivitas Sentuhan ke Default
settings delete system pointer_speed
settings delete system touch.size.calibration
settings delete system touch.size.isSummed
settings delete system touch.size.scale
settings delete system touch.pressure.calibration
settings delete system touch.pressure.scale
settings delete system touch.orientation.calibration
) >/dev/null 2>&1

(
# Mengembalikan Pengaturan Latensi Sentuhan ke Default
settings delete global tap_duration
settings delete global touch.response_time
settings delete global touch.pressure.threshold
) >/dev/null 2>&1

(
# Mengembalikan Pengaturan Input Lag ke Default
settings delete global input.lag_reduction_mode
settings delete global input.lag_compensation_mode
settings delete global input.reduce_motion_blur
settings delete global input.reduce_jitter
settings delete global input.high_precision_mode
settings delete global input.low_latency_mode
settings delete global input.predictive_input
settings delete global input.auto_adjust_sensitivity
) >/dev/null 2>&1

(
# Mengembalikan Pengaturan Sensor Gyro ke Default
settings delete global sensor.gyro.latency_reduction
settings delete global sensor.gyro.low_latency_mode
settings delete global sensor.gyro.stabilization
settings delete global sensor.gyro.drift_correction
settings delete global sensor.gyro.noise_reduction
settings delete global sensor.gyro.sensitivity
settings delete global sensor.acceleration_filtering
) >/dev/null 2>&1

(
# Mengembalikan Pengaturan Gamepad ke Default
settings delete global gamepad.sensitivity
settings delete global gamepad.deadzone_reduction
settings delete global gamepad.input_latency_optimization
settings delete global gamepad.aim_assist_optimization
) >/dev/null 2>&1

(
# Mengembalikan Pengaturan Rendering ke Default
setprop debug.hwui.renderer ""
setprop debug.hwui.use_vulkan ""
setprop debug.hwui.disable_vsync ""
setprop debug.hwui.fps_divisor ""
setprop debug.sf.disable_backpressure ""
) >/dev/null 2>&1

echo "Semua pengaturan telah dikembalikan ke default."
echo""
sleep 0.5
echo "REMOVE AIM SUPER"
echo""
sleep 0.5
echo""
echo "REMOVE AIM SENSITIFITAS"
sleep 0.5
echo""
echo "REMOVE ALL TWEAK FOR GAMING SENSITIF"
echo""
sleep 0.5
echo""
echo "ALL DELETE DONE✅"
echo""
sleep 0.5
echo""
echo "‼️MENGHAPUS SEMUA TWEAK PERMANENT‼️"
echo""
sleep 0.5
echo""
echo "DEV LIMIT GAMING GANTENG"
echo""
sleep 0.5
echo""
echo "THANKS"
echo""
sleep 0.5
echo""
echo "100% TELAH DI HAPUS"
echo""
sleep 0.5
echo""
echo "█▓▒▒░░░THANKS FOR USING MODULE ░░░▒▒▓█"
echo""
