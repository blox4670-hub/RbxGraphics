#!/bin/bash
set -eu
sdk=${ANDROID_HOME:-$HOME/Android/Sdk}
tools="$sdk/build-tools/34.0.0"
android="$sdk/platforms/android-35/android.jar"
out=$(mktemp -d)
trap 'rm -f "$out/test.p12"' EXIT
mkdir -p "$out/classes"
javac --release 17 -cp "$android" -d "$out/classes" tests/android/ReductionProbe.java app/src/main/java/com/zertax/rbxgraphics/{StartupDetector,ClipPlayer,AudioClip,GameAudio,Lang,EqualPower,PlaybackFocus,TransitionPlayback}.java
jar cf "$out/test.jar" -C "$out/classes" .
"$tools/d8" --min-api 26 --lib "$android" --output "$out" "$out/test.jar"
cat > "$out/AndroidManifest.xml" <<'XML'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.zertax.rbxgraphics.reductionprobe">
 <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="34"/>
 <application android:label="RbxGraphics silent test"/>
 <instrumentation android:name="com.zertax.rbxgraphics.ReductionProbe" android:targetPackage="com.zertax.rbxgraphics.reductionprobe"/>
</manifest>
XML
"$tools/aapt" package -f -M "$out/AndroidManifest.xml" -I "$android" -F "$out/base.apk"
(cd "$out" && "$tools/aapt" add base.apk classes.dex)
"$tools/zipalign" -f 4 "$out/base.apk" "$out/aligned.apk"
export PROBE_PASSWORD=$(openssl rand -hex 24)
keytool -genkeypair -keystore "$out/test.p12" -storepass:env PROBE_PASSWORD -keyalg RSA -alias probe -dname CN=Probe -validity 1
mkdir -p app/build/audio-test
"$tools/apksigner" sign --ks "$out/test.p12" --ks-pass env:PROBE_PASSWORD --out app/build/audio-test/reduction-probe.apk "$out/aligned.apk"
