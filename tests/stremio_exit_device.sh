# stloop.sh <valid exits> <play s> <uri>
i=0; k=0; while [ $i -lt $1 ] && [ $k -lt $(($1*2)) ]; do k=$((k+1))
 am force-stop com.stremio.one; sleep 1
 am start -a android.intent.action.VIEW -d "$3" com.stremio.one >/dev/null 2>&1
 w=0; while [ $w -lt 20 ] && [ "$(cat /sys/class/display/mode)" != 2160p24hz ]; do sleep 1; w=$((w+1)); done
 [ $w -ge 20 ] && { echo "- did not play"; continue; }
 i=$((i+1)); sleep $(($2 + i % 4)); read b _ < /proc/uptime; input keyevent KEYCODE_BACK; sleep 1
 [ "$(cat /sys/class/display/mode)" = 2160p24hz ] && input keyevent KEYCODE_BACK; sleep 4
 dmesg | grep -E 'set_vsif_pkt: type|announced to' | awk -F'[][ ]+' -v b=$b -v i=$i -v m="$(cat /sys/class/display/mode)" '$2>b{l=$0; if($0~/type=/){match($0,/type=[0-9]/); s=s substr($0,RSTART+5,1)} else s=s "U"} END{print i,m,"msgs",s,(l~/type=5/)?"STUCK":"ok"}'
done
grep -E '^ahead|^bl paired' /sys/kernel/debug/dvfel/stats
