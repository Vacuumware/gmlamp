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
src/app/gmlamp/LampWidget.java  AppWidgetProvider: fetch, draw, tap
src/app/gmlamp/Lamp.java        pure Java: status JSON -> lamp state
src/app/gmlamp/Json.java        pure Java: tiny JSON parser
test/app/gmlamp/LampTest.java   plain-Java tests, no JUnit
build.sh                        builds the debug APK
test.sh                         runs the tests
README.md
.gitignore                      ignores build/
```

`Lamp.java` and `Json.java` must not import anything from `android.*`, so
they compile and run on a plain JVM. All Android code lives in
`LampWidget.java`.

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
    "projects": [
      {
        "project": "...",
        "branch": "...",
        "runs": [
          { "state": "...", "stale": false, "base_sha": "...", "head_sha": "...", "...": "..." }
        ]
      }
    ]
  }
}
```

gmlamp ignores every field it does not name in this spec.

## 4. Lamp state

The result of reading the status is one of:

| Lamp  | Meaning                                   | Ring allowed |
|-------|-------------------------------------------|--------------|
| green | at least one run is busy (RUNNING)        | yes          |
| red   | status is known and no run is busy (IDLE) | yes          |
| grey  | status is unknown (UNKNOWN)               | never        |

Plus one yes/no fact, **attention**, which draws the orange ring. When
the lamp is grey, attention is always no.

In code: `Lamp.fromJson(String body)` returns a small value holding a
`Kind` (`RUNNING`, `IDLE`, `UNKNOWN`) and a `boolean attention`. It never
throws; every failure becomes `UNKNOWN` with no attention. A separate
`Lamp.unknown()` gives the same value for network failures.

### 4.1 Run states

gm reports these run states: `queued`, `changing`, `checking`,
`landing`, `waiting_gate`, `running` (legacy), `accepted`, `unchecked`,
`rejected`, `errored`, `failed`, `merged`, `cancelled`, `superseded`.

### 4.2 Busy (green lamp)

A run is **busy** if its `state` is one of:
`queued`, `changing`, `checking`, `landing`, `waiting_gate`, `running`.

This matches gm's `runstate.Busy`.

The lamp is **green** if any run in any project is busy. Otherwise it is
**red**.

### 4.3 Settled

A run is **settled** if either:

- its `state` is `merged`, `cancelled`, or `superseded`; or
- its `state` is `accepted` or `unchecked`, **and** `head_sha` equals
  `base_sha`, **and** `stale` is `false`.

### 4.4 Attention (orange ring)

A run **needs attention** if either:

- its `state` is `waiting_gate`; or
- it is **not busy and not settled**.

The ring shows if any run in any project needs attention. So these all
show the ring:

- `rejected`, `errored`, `failed`;
- `accepted` or `unchecked` with `head_sha` different from `base_sha`
  (changes still to merge);
- `accepted` or `unchecked` with `stale` true;
- `waiting_gate`;
- any state not listed in 4.1 (gmlamp cannot vouch that it is fine).

This mirrors the dashboard's "Needs you", except that the ring also shows
while other work is running. Green and ring can appear together.

### 4.5 Unknown (grey lamp, no ring)

The result is UNKNOWN if any of these happen:

- network error, DNS failure (for example Tailscale is off), or timeout;
- HTTP status other than 200;
- the body is not valid JSON;
- the top level is not an object, or `ok` is not exactly `true`;
- `data` is missing or not an object;
- `data.projects` is missing, or is neither an array nor `null`;
- a project is not an object, or its `runs` is missing, or is neither
  an array nor `null`;
- a run is not an object, or its `state` is missing or not a string;
- a run whose `state` is `accepted` or `unchecked` has `head_sha` or
  `base_sha` missing or not a string, or `stale` missing or not a
  boolean.

`null` for `data.projects` or a project's `runs` means an empty list:
the field is present and explicitly holds nothing, which is how a Go
JSON encoder writes a list that was never filled. A *missing* field is different: nothing in the contract says
what it means, so it is unknown. An empty project list is a known state:
red lamp, no ring.

The rule about accepted and unchecked runs is deliberate too: without
those three fields gmlamp cannot tell whether such a run is settled, so
it shows grey rather than guess a ring or its absence.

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

The layout is a root `FrameLayout` that fills the widget cell, with a
56dp `FrameLayout` centred inside it carrying the tile as background, and
the ring, lamp, and G as centred `ImageView`s inside that. The root is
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
- No services, no jobs, no alarms, no boot receiver.

### 6.2 Provider settings (`widget_info.xml`)

- `minWidth` and `minHeight` 40dp; `targetCellWidth` and
  `targetCellHeight` 1. 40dp is Android's documented minimum for one
  cell; a larger value can make older launchers reserve two cells. Real
  1x1 cells are wider than the 56dp tile on common launchers, so the tile
  fits.
- `resizeMode="none"`, `widgetCategory="home_screen"`.
- `initialLayout="@layout/widget"`.
- `updatePeriodMillis="1800000"` (30 minutes, Android's minimum).

### 6.3 Refresh

The only refresh trigger is `onUpdate`, which Android calls:

- when the widget is added;
- every 30 minutes from `updatePeriodMillis` (Android may delay this
  while the device sleeps; it does not wake the device);
- after a reboot or app update, when the home screen restores widgets.

That is the whole schedule. There is no manual refresh and no background
service. The lamp can therefore be up to about 30 minutes old. That is
accepted for the first version.

### 6.4 Fetch and draw (`LampWidget.onUpdate`)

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
5. Apply it to every widget id passed to `onUpdate`.
6. Call `finish()` on the pending result in a `finally` block.

Every fetch replaces the previous look. A failed fetch turns a green or
red lamp grey; gmlamp never keeps showing an old state it can no longer
back up.

## 7. Tests

Command: **`./test.sh`**

It needs only a JDK. It compiles `src/app/gmlamp/Json.java`,
`src/app/gmlamp/Lamp.java`, and `test/app/gmlamp/LampTest.java` with
plain `javac` into `build/test/`, then runs `java -cp build/test
app.gmlamp.LampTest`. It does not touch `android.jar`, the network, or a
device. `LampTest` has a `main` method, uses simple check helpers (no
JUnit), prints each failure, and exits non-zero if any check failed.

`LampTest` covers at least:

- each busy state alone -> green; `waiting_gate` alone -> green with ring;
- `merged`, `cancelled`, `superseded` alone -> red, no ring;
- `accepted` and `unchecked` with equal SHAs and `stale` false -> red,
  no ring;
- `accepted` and `unchecked` with different SHAs -> red with ring;
- `accepted` and `unchecked` with `stale` true -> red with ring;
- `rejected`, `errored`, `failed` -> red with ring;
- an unlisted state such as `"mystery"` -> red with ring;
- a busy run in one project and a `rejected` run in another -> green
  with ring;
- empty `projects`, `projects: null`, and a project with `runs: null`
  -> red, no ring;
- each unknown rule in 4.5 that does not need the network -> grey, no
  ring (including `ok: false`, missing `ok`, missing `data`, missing
  `projects`, a project without `runs` such as
  `{"ok":true,"data":{"projects":[{}]}}`, invalid JSON, empty body, run
  without `state`, accepted run without `stale`);
- `Json.parse` on strings with escapes and `\uXXXX`, nested arrays and
  objects, numbers, and rejection of trailing garbage.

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
  `status.json`, the widget fetches it when added and about every 30
  minutes, and grey means it could not get or read the status;
- where the URLs live (`res/values/strings.xml`).

## 10. Manual check for HC

After sideloading, with Tailscale on:

1. Add the widget. It shows the tile and a lamp with the G, and no text.
2. The lamp colour and ring match the dashboard (green if anything is
   working; ring if "Needs you" is not empty, or if something is
   `waiting_gate`).
3. Tap it: the dashboard opens in the browser.
4. Turn Tailscale off, remove and re-add the widget: the lamp is grey
   with no ring.
