#!/usr/bin/env bash
# Standalone build with Android SDK 35 and JDK 17+. No Gradle or network needed.
set -euo pipefail
cd "$(dirname "$0")"
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
tools="${BUILD_TOOLS:-$sdk/build-tools/35.0.0}"
platform="${ANDROID_JAR:-$sdk/platforms/android-35/android.jar}"
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
src=app/src/main
unzip -q app/libs/onnxruntime-android-1.22.0.aar 'jni/*' classes.jar -d "$out"
mv "$out/jni" "$out/lib"
mkdir -p "$out/classes" "$out/generated" build
"$tools/aapt2" compile --dir "$src/res" -o "$out/res.zip"
sed 's/<manifest /<manifest package="app.waymark" /' "$src/AndroidManifest.xml" > "$out/AndroidManifest.xml"
"$tools/aapt2" link -I "$platform" --manifest "$out/AndroidManifest.xml" --min-sdk-version 29 \
    --target-sdk-version 35 --version-code 10 --version-name 5.4 -A "$src/assets" --java "$out/generated" \
    -o "$out/app.apk" "$out/res.zip"
compiler=(javac)
if [[ -n "${ECJ_JAR:-}" ]]; then compiler=(java -jar "$ECJ_JAR" -proc:none -warn:none); fi
"${compiler[@]}" -source 8 -target 8 -encoding UTF-8 -cp "$out/classes.jar" -bootclasspath "$platform:$tools/core-lambda-stubs.jar" -d "$out/classes" \
    "$src"/java/app/waymark/*.java "$out/generated/app/waymark/R.java"
"$tools/d8" --min-api 29 --lib "$platform" --output "$out" "$out/classes/app/waymark/"*.class "$out/classes.jar"
(cd "$out"; zip -qr app.apk classes.dex lib)
"$tools/zipalign" -f 4 "$out/app.apk" "$out/aligned.apk"
key="${WAYMARK_KEYSTORE:-$HOME/.android/waymark-debug.jks}"
mkdir -p "$(dirname "$key")"
if [[ ! -f "$key" ]]; then
    keytool -genkeypair -keystore "$key" -storepass android -keypass android \
        -alias waymark -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Waymark local build'
fi
"$tools/apksigner" sign --ks "$key" --ks-key-alias waymark --ks-pass pass:android \
    --out build/Waymark.apk "$out/aligned.apk"
"$tools/apksigner" verify --verbose build/Waymark.apk
