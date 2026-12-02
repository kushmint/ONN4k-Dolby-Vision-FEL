#!/system/bin/sh
# smbplay_device.sh <url> <label> <seconds>: Kodi FEL plays a URL; counters every 10 s; run in the adb foreground (not nohup).
URL=$1; L=$2; T=${3:-300}; O=/sdcard/players/$L; D=/sys/kernel/debug/dvfel/stats; VC=/sys/class/video_composer
rm -rf $O; mkdir -p $O
input keyevent KEYCODE_WAKEUP; am force-stop org.xbmc.kodi.fel; sleep 3; logcat -c; dmesg -c >/dev/null
am start -a android.intent.action.VIEW -d "$URL" -t video/x-matroska -p org.xbmc.kodi.fel >/dev/null
T0=$(cut -d. -f1 /proc/uptime)
while [ $(( $(cut -d. -f1 /proc/uptime) - T0 )) -lt $T ]; do
  echo "$(( $(cut -d. -f1 /proc/uptime) - T0 )) $(cat /sys/class/display/mode) | $(cat $VC/drop_cnt) | $(grep -E '^fixes session' $D | cut -d' ' -f1-3) | $(grep -E '^wait checks' $D) | $(grep -E '^bl paired' $D) | $(grep -E '^el_margin' $D | sed 's/.*early) //')" >> $O/trace.txt
  sleep 10
done
cat $D > $O/stats_end.txt; cat /sys/kernel/debug/dvfel/dvstream > $O/dvstream.txt
logcat -d > $O/logcat.txt; dmesg > $O/dmesg.txt
am force-stop org.xbmc.kodi.fel
echo "$L done"
