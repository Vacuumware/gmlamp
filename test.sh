#!/bin/sh
# Compiles the pure-Java status, refresh, and alert logic and its tests, then runs them,
# and checks the widget layout's proportions from the resource XML.
# Needs only a JDK: no android.jar, network, or device.
set -eu

cd "$(dirname "$0")"

rm -rf build/test
mkdir -p build/test

javac --release 11 -d build/test \
    src/app/gmlamp/Json.java \
    src/app/gmlamp/Lamp.java \
    src/app/gmlamp/Refresh.java \
    src/app/gmlamp/GmUrl.java \
    src/app/gmlamp/Runs.java \
    src/app/gmlamp/Alerts.java \
    test/app/gmlamp/LampTest.java \
    test/app/gmlamp/LayoutTest.java \
    test/app/gmlamp/GmUrlTest.java \
    test/app/gmlamp/AlertsTest.java

java -cp build/test app.gmlamp.LampTest
java -cp build/test app.gmlamp.LayoutTest
java -cp build/test app.gmlamp.GmUrlTest
java -cp build/test app.gmlamp.AlertsTest
