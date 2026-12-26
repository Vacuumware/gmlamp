# gmlamp

A 1x1 Android home-screen widget that shows Gitomat (gm) status as a
lamp. See `VISION.md` for what it does and what it will never do.

## Requirements

- Linux with a JDK (tested with OpenJDK 21) and `zip`.
- The Android SDK command-line tools with build-tools 35.0.0 and
  platform android-35 installed. `ANDROID_HOME` points at the SDK
  (default `~/android-sdk`).

No Gradle and no third-party libraries.

## Build

```
./build.sh
```

builds `build/gmlamp-debug.apk`, signed with Android's standard debug
keystore at `~/.android/debug.keystore`. The script creates that
keystore if it is missing. It is never inside the repository.

### Release build

```
GMLAMP_RELEASE_STORE_PASS=... ./build.sh release
```

builds `build/gmlamp-release.apk`, signed with your release key, and
verifies the signature. It reads three environment variables:

| Variable | Default |
|----------|---------|
| `GMLAMP_RELEASE_KEYSTORE` | `$HOME/.config/gmlamp/release.keystore` |
| `GMLAMP_RELEASE_KEY_ALIAS` | `gmlamp` |
| `GMLAMP_RELEASE_STORE_PASS` | none, required. Used for both the store and the key. |

The release key is created by hand and kept outside the repository.
`build.sh` never creates it. If the keystore is missing or the password
is unset, the script stops before compiling and prints the
`keytool -genkeypair` command to create one, for example:

```
mkdir -p ~/.config/gmlamp
keytool -genkeypair -keystore ~/.config/gmlamp/release.keystore \
    -alias gmlamp -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=gmlamp"
```

Keep the keystore and its password safe: updates must be signed with
the same key.

Neither build is debuggable. The debug and release APKs are built the
same way and differ only in their signing key.

## Test

```
./test.sh
```

compiles and runs the plain-Java tests. It needs only a JDK: no
Android SDK, device, or network.

## Install

Copy the APK to the phone and open it, or:

```
adb install -r build/gmlamp-debug.apk
```

Then add the widget from the home screen's widget picker.

Android will not install a release-signed APK over a debug-signed one
(or the other way round). To switch, uninstall the old build first.
This removes the widget and the saved settings, so add the widget and
enter the URL again afterwards.

## Settings

Open the gmlamp app icon to get the settings screen. Its first row is
the **Gitomat URL**: the address of the Gitomat dashboard. The default
is `https://gitomat.anaconda-richter.ts.net/`. Tap the row to edit it.

- Tapping the widget opens this URL in the browser.
- The widget fetches `<URL>/status.json` (any trailing `/` is dropped
  first).
- The URL must be `http://` or `https://`, with a host and without a
  query or fragment. Otherwise Save shows an error, the dialog stays
  open, and nothing changes.
- Saving a valid URL, or just opening the settings screen, refreshes
  the widget straight away.

## Alerts

The settings screen also has a **Notifications** section with three
opt-in alerts. All three are off by default, and a new install asks
for nothing.

- **Idle (blue):** nothing has been running for the delay chosen in
  the **Delay** row below it (0, 5, 15, or 30 minutes).
- **Unreachable (gray):** gmlamp could not read the status for the
  delay chosen in its **Delay** row (1, 2, 5, or 15 minutes; default
  2). Is Tailscale on?
- **Action needed:** a run is `unvalidated`, `failed`, or `error`, or
  has stayed `passed` (unmerged) for 5 minutes, which gives bots time
  to merge it first. It alerts again only when a new run (or a new
  state) becomes due.

There is no separate error alert. `error` runs are covered by
**Action needed**.

Each notification shows the lamp on its right side, in the colour it
had when the notification was posted. Each alert goes away by itself
when its condition ends. Tapping one opens the Gitomat URL. On
Android 13 and later, turning a switch on asks for the notification
permission.

Alerts are only checked when the widget refreshes, so they need the
widget on the home screen. While the phone sleeps they may arrive late.

Sound, vibration, and quiet hours are set in Android's own
notification settings, not in gmlamp. **System notification settings**
on the settings screen opens them. Each alert has its own channel
there.

## How status reaches the widget

- Tailscale must be on: the dashboard is on HC's tailnet.
- gm serves `status.json` next to the dashboard. gmlamp only reads it.
- The widget fetches it when added, when the settings screen is opened
  or saved, and about once a minute while the phone is awake. Android
  may delay this while the phone sleeps.
- Blue means nothing is running and nothing is wrong.
- Green means at least one run is active.
- Red means gm reports an error. It outranks green and blue.
- An orange ring means something needs attention. It can appear with
  blue, green, or red.
- Grey means gmlamp could not get or read the status. It never has a
  ring. A new widget starts grey.

The default URL lives in `res/values/strings.xml` (`dashboard_url`).
