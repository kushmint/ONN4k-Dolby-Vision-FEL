#!/system/bin/sh
# exitloop.sh <n> <play s> <url> : start a film in Syncler (its own AFR goes to 24 Hz), leave it with Back,
# report the last HDMI Dolby message after the return to 60 Hz. Run as root on the box.
N=$1; T=$2; U=$3; i=0
P=com.syncler/com.swordfish.ui.screen.videoplayer.exoPlayer.PlayerActivity
while [ $i -lt $N ]; do i=$((i+1))
  read a _ < /proc/uptime
  am start -a android.intent.action.VIEW -d $U -t video/x-matroska -n $P >/dev/null 2>&1
  sleep 3; input keyevent KEYCODE_MEDIA_PLAY; sleep $T; m1=$(cat /sys/class/display/mode)
  read b _ < /proc/uptime
  k=0; while dumpsys activity activities | grep topResumed | grep -q PlayerActivity && [ $k -lt 4 ]; do input keyevent KEYCODE_BACK; sleep 1; k=$((k+1)); done
  sleep 4; m2=$(cat /sys/class/display/mode); read c _ < /proc/uptime
  dmesg | grep -E 'set_vsif_pkt: type|announced to' | awk -F'[][ ]+' -v b=$b -v c=$c -v i=$i -v m="$m1 $m2" '$2>b{n++; l=$0; t=$2; if($0~/type=5/)f++; if($0~/announced to/)u++} END{printf "%d %s exit_msgs %d announce %d undone %d last %.1fs-ago %s %s\n",i,m,n,f,u,c-t,substr(l,match(l,/type|dvfel/),42),(l~/type=5/)?"STUCK":"ok"}'
done
