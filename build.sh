#!/bin/sh
# Builds build/gmlamp-debug.apk, or with "release" build/gmlamp-release.apk,
# with the Android SDK command-line tools only.
set -eu

cd "$(dirname "$0")"

fail() {
    echo "build.sh: $*" >&2
    exit 1
}

case "${1:-}:$#" in
    :0) MODE=debug ;;
    release:1) MODE=release ;;
    *) echo "usage: ./build.sh [release]" >&2; exit 2 ;;
esac

ANDROID_HOME="${ANDROID_HOME:-$HOME/android-sdk}"
BUILD_TOOLS="$ANDROID_HOME/build-tools/35.0.0"
ANDROID_JAR="$ANDROID_HOME/platforms/android-35/android.jar"
DEBUG_KEYSTORE="$HOME/.android/debug.keystore"
GMLAMP_RELEASE_KEYSTORE="${GMLAMP_RELEASE_KEYSTORE:-$HOME/.config/gmlamp/release.keystore}"
GMLAMP_RELEASE_KEY_ALIAS="${GMLAMP_RELEASE_KEY_ALIAS:-gmlamp}"

# The release key is HC's to create and keep outside the repo, so this script
# only explains how to make one and never makes it itself.
check_release_key() {
    if [ ! -f "$GMLAMP_RELEASE_KEYSTORE" ] || [ -z "${GMLAMP_RELEASE_STORE_PASS:-}" ]; then
        [ -f "$GMLAMP_RELEASE_KEYSTORE" ] \
            || echo "build.sh: release keystore not found: $GMLAMP_RELEASE_KEYSTORE" >&2
        [ -n "${GMLAMP_RELEASE_STORE_PASS:-}" ] \
            || echo "build.sh: GMLAMP_RELEASE_STORE_PASS is not set" >&2
        cat >&2 <<EOF

A release build needs a keystore outside the repository and its password:
  GMLAMP_RELEASE_KEYSTORE    (default \$HOME/.config/gmlamp/release.keystore)
  GMLAMP_RELEASE_KEY_ALIAS   (default gmlamp)
  GMLAMP_RELEASE_STORE_PASS  (required; used for both store and key)

To create the keystore by hand:
  mkdir -p "$(dirname "$GMLAMP_RELEASE_KEYSTORE")"
  keytool -genkeypair -keystore "$GMLAMP_RELEASE_KEYSTORE" \\
      -alias "$GMLAMP_RELEASE_KEY_ALIAS" \\
      -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=gmlamp"
EOF
        exit 1
    fi
}

[ "$MODE" = release ] && check_release_key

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

# No --debug-mode here and no android:debuggable in the manifest, so neither
# build is debuggable; debug and release differ only in their signing key.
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

sign_debug() {
    if [ ! -f "$DEBUG_KEYSTORE" ]; then
        echo "creating debug keystore at $DEBUG_KEYSTORE"
        mkdir -p "$(dirname "$DEBUG_KEYSTORE")"
        keytool -genkeypair -noprompt \
            -keystore "$DEBUG_KEYSTORE" -storepass android \
            -alias androiddebugkey -keypass android \
            -keyalg RSA -keysize 2048 -validity 10000 \
            -dname "CN=Android Debug,O=Android,C=US"
    fi

    echo "apksigner sign"
    "$BUILD_TOOLS/apksigner" sign \
        --ks "$DEBUG_KEYSTORE" --ks-pass pass:android \
        --ks-key-alias androiddebugkey --key-pass pass:android \
        --out build/gmlamp-debug.apk \
        build/aligned.apk
}

sign_release() {
    export GMLAMP_RELEASE_STORE_PASS
    echo "apksigner sign"
    "$BUILD_TOOLS/apksigner" sign --ks "$GMLAMP_RELEASE_KEYSTORE" \
        --ks-key-alias "$GMLAMP_RELEASE_KEY_ALIAS" \
        --ks-pass env:GMLAMP_RELEASE_STORE_PASS \
        --key-pass env:GMLAMP_RELEASE_STORE_PASS \
        --out build/gmlamp-release.apk build/aligned.apk

    echo "apksigner verify"
    "$BUILD_TOOLS/apksigner" verify build/gmlamp-release.apk
}

"sign_$MODE"
echo "built build/gmlamp-$MODE.apk"
