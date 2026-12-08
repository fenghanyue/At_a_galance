#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
PARENT="$(dirname "$PWD")"
BUILD_TOOLS="${BUILD_TOOLS:-$PARENT/emberward-loot/tooling/android/android-15}"
ANDROID_JAR="${ANDROID_JAR:-$PARENT/emberward-loot/tooling/android/android-35/android.jar}"
OUT="$PWD/out"
if [ ! -s assets/china-weather-regions.bin ]; then
    echo "Missing assets/china-weather-regions.bin; see README.md for local setup." >&2
    exit 1
fi
rm -rf "$OUT"/{gen,classes,dex,test,res-work}
mkdir -p "$OUT"/{gen,classes,dex,test,res-work}
cp -a res/. "$OUT/res-work/"
python3 scripts/widget_shadow_res.py "$OUT/res-work"
"$BUILD_TOOLS/aapt2" compile --dir "$OUT/res-work" -o "$OUT/res.zip"
"$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest AndroidManifest.xml -A assets --java "$OUT/gen"     -o "$OUT/res.apk" "$OUT/res.zip"
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options -encoding UTF-8 -cp "$ANDROID_JAR" -d "$OUT/classes" $(find src "$OUT/gen" -name '*.java')
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options -encoding UTF-8 -d "$OUT/test" src/com/hongliang/glance/Display.java tests/DisplayTest.java src/com/hongliang/glance/WeatherTiming.java tests/WeatherTimingTest.java src/com/hongliang/glance/TextShadow.java tests/TextShadowTest.java src/com/hongliang/glance/RegionIndex.java tests/RegionIndexTest.java
java -cp "$OUT/test" com.hongliang.glance.DisplayTest
java -cp "$OUT/test" com.hongliang.glance.WeatherTimingTest
java -cp "$OUT/test" com.hongliang.glance.TextShadowTest
java -cp "$OUT/test" com.hongliang.glance.RegionIndexTest assets/china-weather-regions.bin
"$BUILD_TOOLS/d8" --min-api 26 --lib "$ANDROID_JAR" --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')
cp "$OUT/res.apk" "$OUT/unsigned.apk"
(cd "$OUT/dex"; zip -q -0 "$OUT/unsigned.apk" classes.dex)
"$BUILD_TOOLS/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
umask 077
if [ ! -e "$OUT/test-signing.p12" ]; then
    keytool -genkeypair -keystore "$OUT/test-signing.p12" -storetype PKCS12 -storepass glance-testing \
        -keypass glance-testing -alias glance -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Desk Glance Playtest' >/dev/null
fi
"$BUILD_TOOLS/apksigner" sign --ks "$OUT/test-signing.p12" --ks-key-alias glance --ks-pass pass:glance-testing \
    --out "$OUT/DeskGlance-0.15.apk" "$OUT/aligned.apk"
"$BUILD_TOOLS/apksigner" verify --verbose "$OUT/DeskGlance-0.15.apk"
