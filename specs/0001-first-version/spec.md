# 0001 First version: spec

Read `intent.md` first. `VISION.md` wins over this file if they disagree.

## 1. Platform and tools

- Native Android app in **Java**. Android framework and Java standard
  library only. No third-party libraries, no Kotlin, no Gradle.
- **minSdk 26** (Android 8.0). **targetSdk 35**. Compile against
  **platform android-35** with **build-tools 35.0.0**.
- Build machine: Linux with a JDK (verified with OpenJDK 21), the Android
  SDK command-line tools (build-tools 35.0.0 and platform android-35
  installed, `ANDROID_HOME` set), and `zip`.
- Java source is compiled at Java 11 language level so `d8` handles it
  without surprises. For the app build use
  `javac --release 11 -classpath "$ANDROID_HOME/platforms/android-35/android.jar"`:
  `android.*` classes come from `android.jar` on the class path, and
  `java.*` comes from the JDK's own Java 11 API. Do not use
  `-bootclasspath`; JDK 9 and later reject it for target 9 or higher.
  The tests use plain `javac --release 11` with no `android.jar`.
- Application id and Java package: `app.gmlamp`.
- Licence: MIT, as in `LICENSE`.

## 2. Files

```
AndroidManifest.xml
res/values/strings.xml          app name and the two URLs
res/xml/widget_info.xml         widget provider settings
res/layout/widget.xml           the widget layout
res/drawable/tile.xml           dark rounded-square tile
res/drawable/ring.xml           orange ring
res/drawable/lamp_green.xml     green lamp
res/drawable/lamp_red.xml       red lamp
res/drawable/lamp_grey.xml      grey lamp
res/drawable/g.xml              cream Gitomat G (vector)
src/app/gmlamp/LampWidget.java  AppWidgetProvider: refresh alarm, fetch, draw, tap
src/app/gmlamp/Lamp.java        pure Java: status JSON -> lamp state
src/app/gmlamp/Json.java        pure Java: tiny JSON parser
src/app/gmlamp/Refresh.java     pure Java: refresh alarm action, interval, decision
test/app/gmlamp/LampTest.java   plain-Java tests, no JUnit
build.sh                        builds the debug APK
test.sh                         runs the tests
README.md
.gitignore                      ignores build/
```

`Lamp.java`, `Json.java`, and `Refresh.java` must not import anything
from `android.*`, so they compile and run on a plain JVM. All Android
code lives in `LampWidget.java`.

### Why a tiny JSON parser

Android ships `org.json`, but on a plain JVM the classes in `android.jar`
are stubs that throw. The tests must run without a device, so gmlamp
carries its own small parser instead of adding a library.

`Json.parse(String)` handles standard JSON (RFC 8259): objects, arrays,
strings with all escapes including `\uXXXX`, numbers, `true`, `false`,
`null`. It returns `Map<String, Object>` (keeps `null` values),
`List<Object>`, `String`, `Double`, `Boolean`, or `null`. It throws an
exception on any malformed input or trailing non-whitespace. Nothing more.

## 3. Status source

- Status URL: `https://gitomat.anaconda-richter.ts.net/status.json`
- Dashboard URL: `https://gitomat.anaconda-richter.ts.net/`

Both live only in `res/values/strings.xml` as `status_url` and
`dashboard_url`. No other file contains them.

The status URL returns exactly the JSON of `gm --json status`. gm owns
the endpoint; gmlamp only sends `GET` requests to it. The shape gmlamp
relies on:

```json
{
  "ok": true,
  "data": {
    "overall": { "running": true, "needs_attention": false },
    "...": "..."
  }
}
```

gmlamp ignores every field it does not name in this spec, including
`data.projects` and the runs inside it. gm decides which run states mean
running and which need attention; gmlamp holds no such rules.

## 4. Lamp state

The result of reading the status is one of:

| Lamp  | Meaning                                       | Ring allowed |
|-------|-----------------------------------------------|--------------|
| green | `overall.running` is `true` (RUNNING)         | yes          |
| red   | `overall.running` is `false` (IDLE)           | yes          |
| grey  | status is unknown (UNKNOWN)                   | never        |

Plus one yes/no fact, **attention**, which draws the orange ring. When
the lamp is grey, attention is always no.

In code: `Lamp.fromJson(String body)` returns a small value holding a
`Kind` (`RUNNING`, `IDLE`, `UNKNOWN`) and a `boolean attention`. It never
throws; every failure becomes `UNKNOWN` with no attention. A separate
`Lamp.unknown()` gives the same value for network failures.

### 4.1 Running (green or red lamp)

The lamp is **green** if `data.overall.running` is `true` and **red** if
it is `false`.

### 4.2 Attention (orange ring)

The ring shows if `data.overall.needs_attention` is `true` and is hidden
if it is `false`. Green and ring can appear together.

### 4.3 Unknown (grey lamp, no ring)

The result is UNKNOWN if any of these happen:

- network error, DNS failure (for example Tailscale is off), or timeout;
- HTTP status other than 200;
- the body is not valid JSON;
- the top level is not an object, or `ok` is not exactly `true`;
- `data` is missing or not an object;
- `data.overall` is missing or not an object;
- `overall.running` or `overall.needs_attention` is missing or not a
  boolean (including `null`).

gmlamp never fills in a missing field with a guess; it shows grey rather
than a lamp colour or ring it cannot back up.

## 5. Look

The widget shows only these layers, back to front, all centred. No text
anywhere on the widget.

| Layer | Drawable         | Size  | Look |
|-------|------------------|-------|------|
| tile  | `tile.xml`       | 56dp square | solid `#2a3038`, corner radius 14dp, fully opaque |
| ring  | `ring.xml`       | 50dp  | oval, stroke 3dp `#f2a51a`, no fill |
| lamp  | `lamp_*.xml`     | 40dp  | solid oval: green `#2fbf5a`, red `#d94040`, grey `#7a828c` |
| G     | `g.xml`          | 40dp  | vector, cream `#F6F3F2` |

HC fixed every colour except the grey; `#7a828c` is chosen to read as
"off" against the tile while staying clearly different from it.

The tile, ring, and lamp are `<shape>` drawables. The ring is
`visibility="gone"` unless attention is yes.

The sizes above are the proportions at a 56dp tile; the widget scales
them all to fit its cell. The layout is a root `FrameLayout` that fills
the widget cell with 4dp padding, and the tile, ring, lamp, and G as
`ImageView`s inside it, each `match_parent` with `scaleType="fitCenter"`.
Every layer drawable has the same 56dp square intrinsic size (the ring,
lamp, and G are inset to it), so all layers scale by one factor to the
smaller side of the cell and stay square and centred. The root is
the tap target. The initial layout shows the grey lamp with no ring, so
a freshly added widget is honest before its first fetch.

### 5.1 The G

The G is the letter from the gitomat-web favicon, without the favicon's
green circle. The favicon draws it in a 256x256 viewBox inside
`translate(128 128) scale(0.8) translate(-128 -128)`, which is a scale of
0.8 around the centre. `res/drawable/g.xml` is exactly:

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="40dp"
    android:height="40dp"
    android:viewportWidth="256"
    android:viewportHeight="256">
    <group
        android:pivotX="128"
        android:pivotY="128"
        android:scaleX="0.8"
        android:scaleY="0.8">
        <path
            android:fillColor="#F6F3F2"
            android:pathData="M228 92 L228 72 L182 26 L74 26 L28 72 L28 184 L74 230 L182 230 L228 184 L228 134 L150 134 L150 166 L196 166 L196 198 L60 198 L60 58 L196 58 L196 92 Z" />
    </group>
</vector>
```

Because the G drawable is the same size as the lamp, the G sits on the
lamp in the same proportion as on the favicon.

## 6. Widget behaviour

### 6.1 Manifest

- `<uses-permission android:name="android.permission.INTERNET" />`.
  No other permissions.
- No activities. The app has no launcher icon; it appears only in the
  widget picker, labelled with `app_name` ("gmlamp").
- One `<receiver android:name=".LampWidget" android:exported="true">`
  with an intent filter for `android.appwidget.action.APPWIDGET_UPDATE`
  and `<meta-data android:name="android.appwidget.provider"
  android:resource="@xml/widget_info" />`.
- No services, no jobs, no boot receiver, no notifications. The only
  alarm is the widget's own refresh alarm (6.3). It targets `LampWidget`
  with an explicit intent, so it needs no extra intent filter and no
  permission; in particular, no `SCHEDULE_EXACT_ALARM` or
  `USE_EXACT_ALARM`.

### 6.2 Provider settings (`widget_info.xml`)

- `minWidth` and `minHeight` 40dp; `targetCellWidth` and
  `targetCellHeight` 1. 40dp is Android's documented minimum for one
  cell; a larger value can make older launchers reserve two cells. The
  tile scales to whatever cell size the launcher gives, so it fits.
- `resizeMode="none"`, `widgetCategory="home_screen"`.
- `initialLayout="@layout/widget"`.
- `updatePeriodMillis="1800000"` (30 minutes, Android's minimum). This
  is only a fallback; the refresh alarm in 6.3 does the regular work.

### 6.3 Refresh

The lamp should be no more than about a minute out of date while the
phone is awake. Android will not run `updatePeriodMillis` more often
than every 30 minutes, so `LampWidget` keeps its own repeating alarm.

- **The alarm.** `AlarmManager.setInexactRepeating` with
  `ELAPSED_REALTIME` (not a wakeup alarm), first trigger after 60
  seconds, interval 60 seconds. Its `PendingIntent` is
  `PendingIntent.getBroadcast` of an explicit intent for `LampWidget`
  with the action `app.gmlamp.action.REFRESH`, request code 0,
  `FLAG_IMMUTABLE`. Setting it again with the same `PendingIntent`
  replaces the old alarm, so there is never more than one.
- **Start.** `onUpdate` schedules the alarm, then fetches and draws.
  Android calls `onUpdate`:
  - when the widget is added;
  - every 30 minutes from `updatePeriodMillis`;
  - after a reboot or app update, when the home screen restores
    widgets. A reboot clears all alarms; this call puts the alarm back.
    There is no boot receiver.
- **Tick.** `onReceive` with `app.gmlamp.action.REFRESH` fetches and
  draws for every widget id from `AppWidgetManager.getAppWidgetIds`. It
  does not reschedule. If no widgets are left, it cancels the alarm
  instead. Every other intent goes to `AppWidgetProvider.onReceive` as
  before. `Refresh.onBroadcast(action, widgetCount)` makes this choice
  (`DELEGATE`, `CANCEL_ALARM`, or `REFRESH_ALL`) in pure Java so it can
  be tested; `LampWidget` only carries it out. `Refresh` also holds the
  action name and the 60-second interval.
- **Stop.** `onDisabled`, called when the last widget is removed,
  cancels the alarm.

The alarm is inexact: Android may batch it with other alarms or delay
it. Because it is not a wakeup alarm, it does not fire while the phone
is asleep; Android delivers the missed alarm when the phone wakes, so the
lamp catches up shortly after the screen comes on. Doze and app standby
may hold it back longer. That is accepted.

There is no manual refresh: tap opens the dashboard (6.4). There is no
foreground service and no notification.

### 6.4 Fetch and draw (`onUpdate` and the refresh alarm)

1. Call `goAsync()` and start one plain `Thread`.
2. On that thread, `GET` the status URL with `HttpURLConnection`:
   connect timeout 4 seconds, read timeout 4 seconds. These do not cap
   DNS lookup or the total download time, but for a body this small they
   keep the job inside the 10 seconds the `goAsync` documentation
   expects. Do not raise them.
3. If the response code is 200, read the body as UTF-8 and pass it to
   `Lamp.fromJson`. Otherwise, or on any exception, use `Lamp.unknown()`.
4. Build one `RemoteViews` from `R.layout.widget`:
   - lamp image: `lamp_green`, `lamp_red`, or `lamp_grey`;
   - ring: `VISIBLE` if attention, else `GONE`;
   - tap: on the root view, a `PendingIntent.getActivity` for
     `Intent.ACTION_VIEW` on the dashboard URL, with `FLAG_IMMUTABLE`.
5. Apply it to every widget id given (by `onUpdate`, or all ids on a
   refresh tick).
6. Call `finish()` on the pending result in a `finally` block.

Every fetch replaces the previous look. A failed fetch turns a green or
red lamp grey; gmlamp never keeps showing an old state it can no longer
back up.

## 7. Tests

Command: **`./test.sh`**

It needs only a JDK. It compiles `src/app/gmlamp/Json.java`,
`src/app/gmlamp/Lamp.java`, `src/app/gmlamp/Refresh.java`, and
`test/app/gmlamp/LampTest.java` with
plain `javac` into `build/test/`, then runs `java -cp build/test
app.gmlamp.LampTest`. It does not touch `android.jar`, the network, or a
device. `LampTest` has a `main` method, uses simple check helpers (no
JUnit), prints each failure, and exits non-zero if any check failed.

`LampTest` covers at least:

- all four combinations of `running` and `needs_attention` -> green or
  red, with or without ring;
- `data.projects` and its runs are ignored: runs that look busy, failed,
  or malformed do not change the result, and a missing `projects` is
  fine;
- each unknown rule in 4.3 that does not need the network -> grey, no
  ring (including `ok: false`, missing `ok`, missing `data`, missing
  `overall`, missing `running` or `needs_attention`, either one `null`
  or not a boolean, invalid JSON, empty body);
- `Json.parse` on strings with escapes and `\uXXXX`, nested arrays and
  objects, numbers, and rejection of trailing garbage;
- `Refresh.onBroadcast` (6.3): the refresh action with one or more
  widgets -> `REFRESH_ALL`; the refresh action with zero widgets ->
  `CANCEL_ALARM`; any other action, or none, with or without widgets ->
  `DELEGATE`; and the interval is 60 seconds.

The `AlarmManager` calls themselves are Android framework wiring in
`LampWidget`; `./build.sh` compiles them, and the manual check in
section 10 exercises them.

`build.sh` does not run the tests; they are separate commands.

## 8. Build

Command: **`./build.sh`**

Output: **`build/gmlamp-debug.apk`**, debug-signed, ready to sideload.

The script uses `set -eu`, fails with a clear message if `ANDROID_HOME`,
build-tools 35.0.0, platform android-35, `javac`, `keytool`, or `zip` is
missing, deletes `build/` first, and then runs, in order:

1. `aapt2 compile` the `res/` directory.
2. `aapt2 link` with `android.jar`, the manifest, `--min-sdk-version 26`,
   `--target-sdk-version 35`, generating `R.java` and an unsigned APK.
3. `javac --release 11 -classpath android.jar` all of `src/` plus the
   generated `R.java` (see section 1).
4. `d8 --min-api 26` the classes into `classes.dex`.
5. `zip` `classes.dex` into the APK.
6. `zipalign` the APK (4-byte alignment).
7. `apksigner sign` with the debug keystore.

### 8.1 Debug keystore

The script uses Android's standard debug keystore at
`~/.android/debug.keystore` (store and key password `android`, alias
`androiddebugkey`). If the file does not exist, the script creates it
with `keytool`. It is never inside the repository and never committed.
Reusing the same keystore lets HC install updates over the old APK.

## 9. README

`README.md` covers, briefly:

- what gmlamp is (one line, pointing to `VISION.md`);
- requirements and `./build.sh`;
- `./test.sh`;
- installing: copy `build/gmlamp-debug.apk` to the phone and open it, or
  `adb install -r build/gmlamp-debug.apk`; then add the widget from the
  home screen's widget picker;
- how status reaches the widget: Tailscale must be on, gm serves
  `status.json`, the widget fetches it when added and about once a
  minute while the phone is awake (Android may delay this while the
  phone sleeps), and grey means it could not get or read the status;
- where the URLs live (`res/values/strings.xml`).

## 10. Manual check for HC

After sideloading, with Tailscale on:

1. Add the widget. It shows the tile and a lamp with the G, and no text.
2. The lamp colour and ring match the dashboard (green if anything is
   working; ring if gm reports that something needs attention).
3. Tap it: the dashboard opens in the browser.
4. Turn Tailscale off, remove and re-add the widget: the lamp is grey
   with no ring.
5. Turn Tailscale back on and keep the screen on: within about a minute
   the lamp shows the dashboard's state again, without a tap.
