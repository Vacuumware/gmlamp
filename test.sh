#!/bin/sh
# Compiles the pure-Java status logic and its tests, then runs them.
# Needs only a JDK: no android.jar, network, or device.
set -eu

cd "$(dirname "$0")"

rm -rf build/test
mkdir -p build/test

javac --release 11 -d build/test \
    src/app/gmlamp/Json.java \
    src/app/gmlamp/Lamp.java \
    test/app/gmlamp/LampTest.java

java -cp build/test app.gmlamp.LampTest
