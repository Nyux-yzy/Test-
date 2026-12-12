cmd notification post -S bigtext -t "AIM_SUPER" "INSTALL_PROGRESS" "Proses Instalasi Dimulai..." > /dev/null 2>&1
sleep 2

for i in 10 30 50 70 90 100
do
    cmd notification post -S bigtext -t "AIM_SUPER" "INSTALL_PROGRESS" "DONE INSTALING NIKMATI SENSASI AIM YANG BRUTAL: $i%" > /dev/null 2>&1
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
echo "█▓▒▒░░░WELCOME TO INSTALASI░░░▒▒▓█"
echo ""
sleep 0.5
echo ""
echo "
░█████╗░██╗███╗░░░███╗
██╔══██╗██║████╗░████║
███████║██║██╔████╔██║
██╔══██║██║██║╚██╔╝██║
██║░░██║██║██║░╚═╝░██║
╚═╝░░╚═╝╚═╝╚═╝░░░░░╚═╝
░██████╗██╗░░░██╗██████╗░███████╗██████╗░
██╔════╝██║░░░██║██╔══██╗██╔════╝██╔══██╗
╚█████╗░██║░░░██║██████╔╝█████╗░░██████╔╝
░╚═══██╗██║░░░██║██╔═══╝░██╔══╝░░██╔══██╗
██████╔╝╚██████╔╝██║░░░░░███████╗██║░░██║
╚═════╝░░╚═════╝░╚═╝░░░░░╚══════╝╚═╝░░╚═╝"
sleep 1.5
echo ""
echo "111111¶11111111111111111111111111111111111111
111111¶11111111111111111111111111111111111111
111111¶¶1111111111111111111111111111111111111
111111¶¶1111111111111111111111111111111111111
11¶111¶11111111111111111111111111111111111111
11¶¶1¶¶11111111111111111111111111111111111111
111¶1¶¶11111111111111111111111111111111111111
111¶11¶¶1111111111111111111111111111111111111
11¶¶11¶¶1111111111111111111111111111111111111
11¶¶11¶¶1111111111111111111111111111111111111
1¶¶11¶¶11111111111111111111111111111111111111
¶¶11¶¶111111111111111111111111111111111111111
¶¶1¶¶1111111111111111111111111111111111111111
¶¶¶¶11111111111111111111111111111111111111111
1¶¶111111111111111111111111111111111111111111
11¶¶1111¶¶11111111111111111111111111111111111
111¶11¶¶¶¶¶1111111111111111111111111111111111
11111¶¶11¶¶¶111111111111111111111111111111111
1111¶¶¶1111¶¶¶1111111111111111111111111111111
111¶¶¶¶¶¶1111¶¶¶11111111111111111111111111111
1111¶¶¶¶¶¶¶1111¶¶¶111111111111111111111111111
111111¶¶¶¶¶¶¶¶1111¶¶¶111111111111111111111111
11111111¶¶¶¶¶¶¶¶1111¶¶¶1111111111111111111111
11111111111¶¶¶¶¶¶¶¶111¶¶¶¶1111111111111111111
1111111111111¶¶¶¶¶¶¶¶111¶¶¶¶11111111111111111
111111111111111¶¶¶¶¶¶¶¶11¶¶¶¶¶¶11111111111111
111111111111111111¶¶¶¶¶¶¶¶¶¶¶¶¶¶¶111111111111
1111111111111111111¶¶¶¶¶¶¶¶¶¶¶¶¶¶¶¶¶111111111
1111111111111111111¶¶1¶¶¶1¶¶¶¶¶¶1¶¶¶¶¶¶111111
1111111111111111111¶1¶¶¶¶¶¶¶1¶¶¶1¶¶1¶¶¶¶11111
1111111111111111111¶¶¶¶¶¶¶¶¶¶¶11¶¶1¶¶1¶¶¶1111
1111111111111111111¶¶¶¶¶¶¶¶¶¶¶1¶¶¶¶¶¶¶11¶¶111
1111111111111111111¶¶¶¶¶¶¶¶¶¶¶¶¶¶¶¶¶¶¶¶¶¶¶111
1111111111111111111111¶¶¶¶¶¶¶¶¶¶¶¶¶¶11¶11¶¶11
111111111111111111111111¶¶¶¶¶¶¶¶¶¶¶¶¶¶1¶¶¶¶¶¶
111111111111111111111111¶¶¶¶¶¶¶¶¶111¶¶¶¶111¶¶
111111111111111111111111¶¶¶111¶¶¶11111¶¶¶1111
111111111111111111111111¶¶¶111¶¶¶¶111111¶¶111
111111111111111111111111¶¶¶11¶¶¶¶¶11¶¶11¶1111
111111111111111111111111¶¶¶¶11¶11¶1¶¶¶¶1¶¶111
11111111111111111111111111¶¶¶¶11¶¶1¶¶¶¶¶1¶111
1111111111111111111111111111¶¶¶¶¶11¶¶¶¶¶1¶¶11
111111111111111111111111111111¶¶¶1¶¶¶¶¶¶1¶¶11
111111111111111111111111111111¶¶11¶¶¶¶¶¶1¶¶11
111111111111111111111111111111¶¶1¶¶¶¶¶¶¶1¶111
11111111111111111111111111111¶¶1¶¶¶¶¶¶¶¶1¶111
11111111111111111111111111111¶11¶¶¶¶¶¶¶1¶¶111
1111111111111111111111111111¶¶11¶¶¶¶¶¶11¶¶111
1111111111111111111111111111¶¶¶1111¶¶¶1¶¶1111
111111111111111111111111111111¶¶¶¶1111¶¶¶1111
11111111111111111111111111111111¶¶¶¶¶¶¶¶11111
"
sleep 3
(
#New
# **Meningkatkan Responsivitas Sentuhan**
settings put global block_untrusted_touches 0
settings put system pointer_speed 7
settings put system touch.size.calibration geometric
settings put system touch.size.isSummed 1
settings put system touch.size.scale 1
settings put system touch.pressure.calibration amplitude
settings put system touch.pressure.scale 0.01
settings put system touch.orientation.calibration interpolated
#Mengurangi Latensi Sentuhan
settings put global tap_duration 10
settings put global long_press_timeout 300
settings put global touch.response_time 0
settings put global touch.pressure.threshold 1
#Optimasi Input Lag untuk Kontrol Lebih Akurat
settings put global input.lag_reduction_mode 1
settings put global input.lag_compensation_mode 1
settings put global input.reduce_motion_blur 1
settings put global input.reduce_jitter 1
settings put global input.high_precision_mode 1
settings put global input.low_latency_mode 1
settings put global input.predictive_input 1
settings put global input.auto_adjust_sensitivity 1
# **Mengoptimalkan Sensor Gyro untuk Aim yang Stabil**
settings put global sensor.gyro.latency_reduction 1
settings put global sensor.gyro.low_latency_mode 1
settings put global sensor.gyro.stabilization 1
settings put global sensor.gyro.drift_correction 1
settings put global sensor.gyro.noise_reduction 1
settings put global sensor.gyro.sensitivity 7
settings put global sensor.acceleration_filtering 1
# **Meningkatkan Respons Kontroler (Jika Menggunakan Gamepad)**
settings put global gamepad.sensitivity 7
settings put global gamepad.deadzone_reduction 1
settings put global gamepad.input_latency_optimization 1
settings put global gamepad.aim_assist_optimization 1
#Mengaktifkan Rendering dengan Latensi Rendah
setprop debug.hwui.renderer opengl
setprop debug.hwui.use_vulkan false
setprop debug.hwui.disable_vsync true
setprop debug.hwui.fps_divisor 1
setprop debug.sf.disable_backpressure 1
#NEWV5
#Pengaturan refresh rate Dan Aim 
settings put system R.integer.config_defaultRefreshRate 240
settings put system PEAK_REFRESH_RATE 240
settings put system R.integer.config_defaultPeakRefreshRate 240
settings put system MIN_REFRESH_RATE 240
settings put system peak.refresh.rate 240
settings put system peak_refresh_rate 240
settings put global surface_flinger.use_content_detection_for_refresh_rate 240
settings put global surface_flinger.set_touch_timer_ms 240
settings put global surface_flinger.set_idle_timer_ms 240
settings put global surface_flinger.set_display_power_timer_ms 240
settings put system display_refresh_mode 240
settings put system display_refresh_mode 3
settings put system min_refresh_rate 240
settings put system user.screen.refresh.rate 240
settings put system user.refresh.rate 240
settings put system user_refresh_rate 240
settings put system user_screen_refresh_rate 240
settings put system custom.game.access.com.pubg.mobile.fps 240.0
settings put system custom.game.access.com.pubglite.fps 240.0
settings put system custom.game.access.com.netease.newspike.fps 240.0
settings put system custom.game.access.com.dts.freefireth.fps 240.0
settings put system custom.game.access.com.dts.freefiremax.fps 240.0
settings put system custom.game.access.com.garena.game.codm.fps 240.0
settings put system custom.game.access.com.activision.callofduty.warzone.fps 240.0 
settings put system pointer.speed 100
settings put system pointer.speed 100
) >/dev/null 2>&1

(
#Fixgyrodelay
settings put global Sensor.TYPE_ORIENTATION 0
settings put global Sensor.TYPE_ACCELEROMETER 0
settings put global Sensor.TYPE_MAGENTIC_FIELD 0
settings put global SensorManager.getRotationMatrix 0
settings put global SensorManager.getOrientation 0
settings put global Sensor.TYPE_ORIENTATION 0
settings put global Surface.ROTATION 0
settings put global Surface.ROTATION 90
settings put global Surface.ROTATION 180
settings put global Surface.ROTATION 270
) >/dev/null 2>&1

(
#Acceleration
setprop debug.performance.tuning 1
setprop debug.enabletr true
setprop debug.overlayui.enable 1
settings put global config.disable.hw.accel false
settings put global product.gpu.driver 1
settings put global config.enable.hw.accel true
settings put global sf.compbypass.enable 0
settings put global sf.blurs.are.expensive 0
settings put global surface.flinger.supports.background.blur 0
setprop debug.sf.hw 1
setprop debug.egl.hw 0
setprop debug.gralloc.gfx.ubwc.disable 0
setprop debug.mdpcomp.logs 0
setprop debug.sf.enable.hwc.vds 1
setprop debug.sf.enable.gl.backpressure 1
setprop debug.sf.hw 0
setprop debug.sf.latch.unsignaled 1
settings put system boot.fps 10
settings put global qti.core.ctl.max.cpu 12
settings put global qti.core.ctl.min.cpu 8
) >/dev/null 2>&1

#V4AIM SUPER
(
settings put system TYPE.TOUCH_SPEED true
settings put system TYPE_VIEW_HOVER_ENTER true
settings put system TYPE_VIEW_HOVER_EXIT true
setprop debug.Touch_xRotation 400
settings put system one-click_apply true
settings put system touchX.debuggable  1
settings put system service.gestures.speed 1
settings put system Mouse.raiz.ci_scripts 56
settings put system SlideOnPress OEM
settings put system map_area_each_Screen_tap true
settings put system Screen.autoclickToLandscapeRight  true
settings put system Screen.autoclickToPortrait true
settings put system Screen.autoclickToPortraitUpsideDown true
settings put system Screen.autoclickToLandscapeLeft true
) >/dev/null 2>&1

##New###
(
settings put system NV_FPSLIMIT 240
settings put system NV_POWERMODE 1 
settings put system NV_PROFVER 15 
settings put system NV_STEREOCTRL 0 
settings put system NV_STEREOSEPCHG 0 
settings put system NV_STEREOSEP 20 
) >/dev/null 2>&1

##Optimized Gyro##
settings put system purgeable_assets 1 >/dev/null 2>&1
settings put system use_16bpp_alpha 1 >/dev/null 2>&1
setprop debug.touch.orientationAware 0 >/dev/null 2>&1
setprop debug.touch.size.scale 1 >/dev/null 2>&1
setprop debug.touch.size.isSummed 0 >/dev/null 2>&1
setprop debug.touch.pressure.scale 0 >/dev/null 2>&1
setprop debug.SurfaceOrientation 0 >/dev/null 2>&1
setprop debug.TapDragInterval 0.1ms >/dev/null 2>&1
setprop debug.QuietInterval 0.1ms >/dev/null 2>&1
setprop debug.MovementSpeedRatio 0.8 >/dev/null 2>&1
settings put system ui.hw 1 >/dev/null 2>&1
setprop debug.touch.size.calibration geometric >/dev/null 2>&1
setprop debug.touch.size.bias 0 >/dev/null 2>&1
setprop debug.touch.distance.calibration area >/dev/null 2>&1
setprop debug.touch.distance.scale 0 >/dev/null 2>&1
setprop debug.touch.coverage.calibration box >/dev/null 2>&1
setprop debug.touch.gestureMode spots >/dev/null 2>&1
setprop debug.MultitouchMinDistance 1px >/dev/null 2>&1
setprop debug.MultitouchSettleInterval 0.1ms >/dev/null 2>&1
setprop debug.TapInterval 0.1ms >/dev/null 2>&1
setprop debug.TapSlop 1px >/dev/null 2>&1

#New aim boosted
settings put system dev.pm.dyn_samplingrate 1 >/dev/null 2>&1
setprop debug.touch.pressure.calibration amplitude >/dev/null 2>&1
setprop debug.windowsmgr.max_events_per_sec 60 >/dev/null 2>&1
setprop debug.view.scroll_friction 0 >/dev/null 2>&1
settings put global min_pointer_dur 8 >/dev/null 2>&1
setprop debug.touch.deviceType touchScreen >/dev/null 2>&1

cmd device_config put touchscreen input_drag_min_switch_speed 500 >/dev/null 2>&1
pm log-visibility --disable "$2" > /dev/null 2>&1
pm log-visibility --disable "$1" > /dev/null 2>&1
x1=$(expr $RANDOM % 1000 + 1) >/dev/null 2>&1
y1=$(expr $RANDOM % 1000 + 1) >/dev/null 2>&1
x2=$(expr $RANDOM % 1000 + 1) >/dev/null 2>&1
y2=$(expr $RANDOM % 1000 + 1) >/dev/null 2>&1
duration=$(expr $RANDOM % 1000 + 500) >/dev/null 2>&1
input swipe $x1 $y1 $x2 $y2 $duration > /dev/null 2>&1

(
settings put secure long_press_timeout 300
settings put system device_config.runtime_native.usap_pool_enabled true
setprop debug.touch.pressure.calibration amplitude
settings put system touch_switch_set_touchscreen 14005
settings put system touchpanel_game_switch_enable 1
settings put system touchpanel_oppo_tp_direction 1
settings put system touchpanel_oppo_tp_limit_enable 0
settings put system touchpanel_oplus_tp_limit_enable 0
settings put system touchpanel_oplus_tp_direction 1
settings put system use_dithering 0
settings put system use_dithering false
settings put system double_tap_timeout 100
settings put system haptic_feedback_duration 20
settings put system long_press_timeout 300
settings put system multi_press_timeout 40
settings put system pointer_gesture_duration 40
settings put system touch_sensitivity 1.2
settings put system touch_slop 8
settings put global DragMinSwitchSpeed 99999.0px/s
settings put global SwipeMaxWidthRatio 1
settings put system MovementSpeedRatio 1
settings put system ZoomSpeedRatio 1
settings put system SwipeTransitionAngleCosine 2.6
settings put system mot.proximity.distance 1
settings put system mot.proximity.delay 250
settings put system PointerVelocityControlParameters 1
settings put system lowThreshold 0
settings put system highThreshold 0
settings put system VirtualKeyQuietTime 0
settings put system KeyRepeatDelay 0
settings put system KeyRepeatTimeout 0
settings put system stune_background_schedtune.boost 20
settings put system stune_background_schedtune.prefer_idle 0
settings put system stune_background_schedtune.colocate 0
settings put system stune_background_schedtune.sched_boost_enabled 0
settings put system stune_foreground_schedtune.boost 20
settings put system stune_foreground_schedtune.prefer_idle 0
settings put system stune_foreground_schedtune.colocate 0
settings put system stune_foreground_schedtune.sched_boost_enabled 0
settings put system stune_rt_schedtune.boost 20
settings put system stune_rt_schedtune.prefer_idle 0
settings put system stune_rt_schedtune.colocate 0
settings put system stune_rt_schedtune.sched_boost_enabled 0
) >/dev/null 2>&1
echo""
echo "🔥 SUPER AIM INSTALLATION IN PROGRESS... 🔥"
echo ""
sleep 1.5
echo "📂 Menyiapkan file instalasi..."
sleep 1

echo "🔧 Mengoptimalkan sistem untuk pengalaman AIM terbaik..."

sleep 1

echo "🎯 Menyesuaikan sensitivitas dan stabilitas AIM..."

sleep 1.5
echo ""

for i in {1..3}; do
    echo -ne "⌛ Loading"
    for j in {1..5}; do
        echo -ne "."
        sleep 0.3
    done
    echo -ne "\r"
    sleep 0.5
done


sleep 0.5
echo ""
echo "✅ Instalasi Dimulai!"
sleep 0.5

echo "🎯 AIM STABIL | RESPONSIF | SUPER AKURAT 🎯"
echo ""

sleep 0.5

echo "🎮 Siapkan dirimu untuk AIM yang lebih PRESISI dan RESPONSIF! 🎯"
echo ""

sleep 1

echo "💀 AIMBOT MODE ON 💀"
echo ""

sleep 1
echo""
echo "█▓▒▒░░░THANKS FOR USING MODULE ░░░▒▒▓█"
echo""
