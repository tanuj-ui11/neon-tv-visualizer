#!/bin/sh
# Builds build/neon.apk with the Android SDK command-line tools. No Gradle needed.
set -e
cd "$(dirname "$0")"
. ./env.sh
[ -n "$SDK" ] || { echo "Android SDK not found. Set ANDROID_HOME."; exit 1; }
BT=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)
JAR=$(ls "$SDK"/platforms/android-*/android.jar | sort -V | tail -1)
rm -rf build/classes; mkdir -p build/classes
"$BT/aapt2" link -o build/base.apk -I "$JAR" --manifest AndroidManifest.xml
javac -nowarn -Xlint:-options -source 11 -target 11 -cp "$JAR" -d build/classes $(find src -name '*.java')
"$BT/d8" --min-api 28 --lib "$JAR" --output build $(find build/classes -name '*.class')
(cd build && zip -qj base.apk classes.dex)
"$BT/zipalign" -f 4 build/base.apk build/aligned.apk
KEY=${KEYSTORE:-$HOME/.android/debug.keystore}
if [ ! -f "$KEY" ]; then # the standard Android debug key, used only for installing on your own devices
  mkdir -p "$(dirname "$KEY")"
  keytool -genkeypair -keystore "$KEY" -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
fi
"$BT/apksigner" sign --ks "$KEY" --ks-pass pass:android --out build/neon.apk build/aligned.apk
ls -l build/neon.apk
