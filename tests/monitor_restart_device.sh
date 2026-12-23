#!/system/bin/sh
# Restarts the dvfelctl monitor under Magisk busybox as service.sh does at boot. $1=fresh removes req_mark.
MOD=/data/adb/modules/onn_dvfel
[ -n "$2" ] && { cp $2 $MOD/dvfelctl; chmod 755 $MOD/dvfelctl; chcon --reference=$MOD/service.sh $MOD/dvfelctl; }
for pid in $(ps -A -o PID,ARGS | awk '/\/data\/adb\/modules\/onn_dvfel\/dvfelctl monitor$/ && $2 != "awk" && $2 != "grep" {print $1}'); do kill $pid; done
[ "$1" = fresh ] && rm -f /data/adb/onn_dvfel/req_mark
cd /
ASH_STANDALONE=1 nohup /data/adb/magisk/busybox sh $MOD/dvfelctl monitor >> /data/adb/onn_dvfel/log.txt 2>&1 &
sleep 1; ps -A -o PID,ARGS | grep "dvfelctl monitor" | grep -v grep; ls -l /data/adb/onn_dvfel/req_mark 2>&1
