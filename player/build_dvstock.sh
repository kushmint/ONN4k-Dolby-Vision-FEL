#!/usr/bin/env bash
# Builds player/build/dvstock.dex: reads or re-enables the stock Dolby Vision setting through the
# vendor systemcontrol API (run by `dvfelctl stockdv`). No dependency on the vendor jar at build time.
set -euo pipefail
P=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
JAR=$P/sdk/platforms/android-34/android.jar
O=$P/build/dvstock
rm -rf "$O"; mkdir -p "$O/classes" "$O/dex"
javac --release 11 -nowarn -cp "$JAR" -d "$O/classes" "$P/dvstock/DvStock.java"
java -cp "$P/sdk/r8/r8.jar" com.android.tools.r8.D8 --release --min-api 26 --lib "$JAR" --output "$O/dex" "$O/classes/DvStock.class"
cp "$O/dex/classes.dex" "$P/build/dvstock.dex"
ls -l "$P/build/dvstock.dex"
