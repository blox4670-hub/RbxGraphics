#!/bin/bash
set -eu
sdk=${ANDROID_HOME:-$HOME/Android/Sdk}
tools="$sdk/build-tools/34.0.0"
jar="$sdk/platforms/android-35/android.jar"
classes=app/build/intermediates/javac/debug/compileDebugJavaWithJavac/classes
out="$PWD/app/build/audio-test"
mkdir -p "$out/classes"
javac --release 17 -cp "$jar:$classes" -d "$out/classes" tests/android/AudioProbe.java
"$tools/d8" --min-api 26 --lib "$jar" --classpath "$classes" --output "$out" "$out/classes/com/zertax/rbxgraphics/AudioProbe.class"
"$tools/aapt" package -f -M tests/android/AndroidManifest.xml -I "$jar" -F "$out/test.apk"
cd "$out"
"$tools/aapt" add test.apk classes.dex
"$tools/zipalign" -f 4 test.apk aligned.apk
"$tools/apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-key-alias androiddebugkey --ks-pass env:ANDROID_DEBUG_STORE_PASSWORD --key-pass env:ANDROID_DEBUG_STORE_PASSWORD --out probe.apk aligned.apk
