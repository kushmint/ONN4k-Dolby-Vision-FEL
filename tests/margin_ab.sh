#!/bin/bash
# margin_ab.sh <rounds> <configs...>  config = margin:buffers ; Kodi FEL grinch 2160p24 60 s plays
export ANDROID_SERIAL=${ANDROID_SERIAL:-${ONN_BOX:?set ONN_BOX to the box adb address, e.g. ONN_BOX=192.168.1.20:5555}}
N=$1; shift
r() { adb shell su -c "'$1'"; }
for i in $(seq $N); do for c in "$@"; do
  m=${c%:*}; b=${c#*:}; L=mab_${m}_${b}_$i
  r "setprop vendor.media.c2.vdec.margin $m; setprop debug.dvfp.sc2_buffers $b; cmd display set-user-preferred-display-mode 3840 2160 24.000002"
  w0=$(r "grep ^wait\ checks /sys/kernel/debug/dvfel/stats" | awk '{print $3}')
  echo "STARTING: Kodi FEL grinch 2160p24 margin=$m sc2_buffers=$b round $i"
  timeout 120 adb shell su -c "'TRACE=1 sh /data/local/tmp/player_play_device.sh kodi /sdcard/Movies/fel/grinch.mkv $L 60'" >/dev/null 2>&1
  a=$(r "grep -h drop_cnt /sdcard/players/$L/vc_t15.txt" | sed -E 's/.*player_drop_cnt: ([0-9]+).*/\1/')
  z=$(r "grep -h drop_cnt /sdcard/players/$L/vc_t60.txt" | sed -E 's/.*player_drop_cnt: ([0-9]+).*/\1/')
  w1=$(r "grep -h ^wait\ checks /sdcard/players/$L/stats_t60.txt" | awk '{print $3}')
  h=$(r "grep -h ^el_margin /sdcard/players/$L/stats_t60.txt" | sed 's/.*early) //')
  mo=$(r "grep mode /sdcard/players/$L/vc_t60.txt")
  echo "RESULT $L lost_after_t15=$((z-a)) holds=$((w1-w0)) $mo | $h"
done; done
r "setprop vendor.media.c2.vdec.margin 20; setprop debug.dvfp.sc2_buffers 11; cmd display clear-user-preferred-display-mode"   # back to the module defaults
echo ALLDONE
