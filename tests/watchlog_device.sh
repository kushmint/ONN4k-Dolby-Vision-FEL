#!/system/bin/sh
# watchlog_device.sh <seconds> : once a second, display mode + video_composer drops + dvfel counters -> /data/local/tmp/watchlog.txt
END=$(( $(cut -d. -f1 /proc/uptime) + ${1:-2400} )); O=/data/local/tmp/watchlog.txt; D=/sys/kernel/debug/dvfel/stats
echo "start $(date) margin=$(getprop vendor.media.c2.vdec.margin) sc2_buffers=$(getprop debug.dvfp.sc2_buffers)" > $O
while [ $(cut -d. -f1 /proc/uptime) -lt $END ]; do
  echo "$(cut -d' ' -f1 /proc/uptime) $(cat /sys/class/display/mode) | $(cat /sys/class/video_composer/drop_cnt) | $(grep -E '^wait checks' $D) | $(grep -E '^bl paired' $D) | $(grep -E '^session' $D | head -1) | $(grep -E '^el_margin' $D | sed 's/.*early) //')" >> $O
  sleep 1
done
echo "end $(date)" >> $O
