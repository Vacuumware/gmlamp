#!/bin/sh
# Builds build/gmlamp-debug.apk with the Android SDK command-line tools only.
set -eu

cd "$(dirname "$0")"

fail() {
    echo "build.sh: $*" >&2
    exit 1
}

ANDROID_HOME="${ANDROID_HOME:-$HOME/android-sdk}"
BUILD_TOOLS="$ANDROID_HOME/build-tools/35.0.0"
ANDROID_JAR="$ANDROID_HOME/platforms/android-35/android.jar"
KEYSTORE="$HOME/.android/debug.keystore"

[ -d "$ANDROID_HOME" ] || fail "Android SDK not found at '$ANDROID_HOME'; set ANDROID_HOME"
[ -x "$BUILD_TOOLS/aapt2" ] || fail "build-tools 35.0.0 not found in $BUILD_TOOLS"
[ -f "$ANDROID_JAR" ] || fail "platform android-35 not found: $ANDROID_JAR"
for tool in javac keytool zip; do
    command -v "$tool" >/dev/null 2>&1 || fail "'$tool' not found on PATH"
done

rm -rf build
mkdir -p build/gen build/classes build/dex

echo "aapt2 compile"
"$BUILD_TOOLS/aapt2" compile --dir res -o build/res.zip

echo "aapt2 link"
"$BUILD_TOOLS/aapt2" link \
    -I "$ANDROID_JAR" \
    --manifest AndroidManifest.xml \
    --min-sdk-version 26 \
    --target-sdk-version 35 \
    --java build/gen \
    -o build/unsigned.apk \
    build/res.zip

echo "javac"
find src build/gen -name '*.java' > build/sources.txt
javac --release 11 -classpath "$ANDROID_JAR" -d build/classes @build/sources.txt

echo "d8"
find build/classes -name '*.class' > build/classes.txt
"$BUILD_TOOLS/d8" --min-api 26 --lib "$ANDROID_JAR" --output build/dex @build/classes.txt

echo "zip"
(cd build/dex && zip -q ../unsigned.apk classes.dex)

echo "zipalign"
"$BUILD_TOOLS/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk

if [ ! -f "$KEYSTORE" ]; then
    echo "creating debug keystore at $KEYSTORE"
    mkdir -p "$(dirname "$KEYSTORE")"
    keytool -genkeypair -noprompt \
        -keystore "$KEYSTORE" -storepass android \
        -alias androiddebugkey -keypass android \
        -keyalg RSA -keysize 2048 -validity 10000 \
        -dname "CN=Android Debug,O=Android,C=US"
fi

echo "apksigner sign"
"$BUILD_TOOLS/apksigner" sign \
    --ks "$KEYSTORE" --ks-pass pass:android \
    --ks-key-alias androiddebugkey --key-pass pass:android \
    --out build/gmlamp-debug.apk \
    build/aligned.apk

echo "built build/gmlamp-debug.apk"
