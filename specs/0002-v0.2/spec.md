# 0002 v0.2: spec

Read `VISION.md` and `specs/0001-first-version/spec.md` first. This file
only describes what changes in v0.2. Anything it does not mention stays
as in 0001. `VISION.md` wins if they disagree.

## 0. Vision gate (read this first)

HC approved this scope in ticket-011. Two parts of it go against
`VISION.md` as it reads today:

| v0.2 item | `VISION.md` today |
|-----------|-------------------|
| Notifications (section 6) | Permanent non-goal: "Send notifications, sounds, or vibrations of its own." |
| The action-needed notification names a run and its state (6.4) | Permanent non-goal: "Become a general dashboard, list runs, or show details." |

`VISION.md` is protected (`AGENTS.md`), and this spec ticket must not
change it. So:

- **Sections 1 to 5 and 7 can be built straight away.** HC approved
  them in ticket-011, and none of them hits a permanent non-goal. The
  vision does not describe a settings screen yet. The "How it works"
  line below adds that description so the vision matches the app, but
  the settings screen does not wait for it.
- **Section 6 (notifications) must not be built until HC has merged a
  change to `VISION.md`** that allows it. Plan ticket 0 is that change.
  The ticket must say explicitly that it changes `VISION.md`. The
  wording this spec assumes is:
  - In "Permanent non-goals", replace the notifications bullet with:
    "Send notifications, sounds, or vibrations except the opt-in alerts
    HC switches on in settings (idle, unreachable, action needed). Every
    alert is off by default, and the OS controls its sound and quiet
    hours."
  - In the "list runs" bullet, add: "An action-needed alert may name a
    single run and its state in one line. That is all it shows."
  - In "How it works", add: "A small settings screen, opened from the
    app icon, holds the Gitomat URL and the alert switches."

  If HC words the amendment differently, section 6 follows HC's wording.
  If HC rejects it, section 6 is dropped and the rest of v0.2 stands.

## 1. Version and files

- `AndroidManifest.xml` gets `android:versionCode="2"` and
  `android:versionName="0.2"` on `<manifest>`. (0001 set neither.)
- Platform, SDK levels, language, and tools stay as in 0001 section 1.
  Still Java, still no Gradle, and still no third-party libraries.

New files:

```
res/mipmap-anydpi-v26/ic_launcher.xml        adaptive icon (section 2)
res/drawable/ic_launcher_background.xml      icon background
res/drawable/ic_launcher_foreground.xml      icon foreground (lamp + G)
res/drawable/ic_notify.xml                   notification small icon (section 6)
res/layout/settings.xml                      settings screen (section 4)
src/app/gmlamp/SettingsActivity.java         settings screen (Android)
src/app/gmlamp/Notices.java                  channels, post, cancel (Android; section 6)
src/app/gmlamp/GmUrl.java                    pure Java: validate URL, derive status URL
src/app/gmlamp/Runs.java                     pure Java: runs that need HC (section 6)
src/app/gmlamp/Alerts.java                   pure Java: when to post or cancel (section 6)
test/app/gmlamp/GmUrlTest.java               plain-Java tests for GmUrl
test/app/gmlamp/AlertsTest.java              plain-Java tests for Runs and Alerts (section 6)
```

`Refresh.java` and `LampTest.java` also change (sections 3 and 7).

`GmUrl`, `Runs`, and `Alerts` import nothing from `android.*`, like
`Lamp`, `Json`, and `Refresh`. Android code lives in `LampWidget`,
`SettingsActivity`, and `Notices`.

The files listed for section 6 (`ic_notify.xml`, `Notices.java`,
`Runs.java`, `Alerts.java`, and `AlertsTest.java`) are added only after the
vision gate in section 0 is passed.

## 2. Adaptive app icon

The app gets a launcher icon because it now has an activity (section 4).
It is the widget's lamp, quiet and on the widget's own dark slate.

`res/mipmap-anydpi-v26/ic_launcher.xml`:

```xml
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
</adaptive-icon>
```

minSdk is 26, so no bitmap fallbacks are needed. There is no
`<monochrome>` layer, so Android 13 themed icons show the normal icon.

- **Background** (`ic_launcher_background.xml`): a `<shape>` rectangle,
  solid `#2a3038` (the widget tile colour), size 108dp.
- **Foreground** (`ic_launcher_foreground.xml`): a vector, 108dp, with
  viewport 108x108. Back to front:
  1. glow: a circle at (54, 54), radius 30, fill `#2fbf5a`, `fillAlpha`
     0.25;
  2. lamp: a circle at (54, 54), radius 22, fill `#2fbf5a`;
  3. the G: the exact path from 0001 section 5.1, colour `#F6F3F2`. It
     is placed so its 256 box covers the lamp's 44-unit diameter, which
     puts the G on the lamp in the same proportion as on the widget: an
     outer `<group>` with `translateX="32" translateY="32"
     scaleX="0.171875" scaleY="0.171875"` (44/256) holds 0001's inner
     `<group>` (pivot 128, scale 0.8) and path unchanged.

Everything stays inside the 66dp safe circle (glow radius 30 < 33), so
no launcher mask cuts it. The green is the widget's "running" green. It
is used here as the brand colour, not as a status.

## 3. Fetch: longer timeouts and one retry

These replace 0001 section 6.4 steps 2 and 3. HC approved raising the
timeouts, so 0001's "Do not raise them" no longer applies.

### 3.1 Attempts and retry

1. One **attempt**: `GET` the status URL (section 4.1) with
   `HttpURLConnection`, connect timeout **8 seconds**, read timeout **8
   seconds**, no redirects (as in 0001). A response code of 200 gives the
   UTF-8 body. Anything else, any exception, or running out of time
   (3.2) gives no body.
2. Read the lamp with `Lamp.fromJson(body)`, or `Lamp.unknown()` when
   there is no body.
3. If that lamp is `UNKNOWN`, sleep **1 second** and make **one** more
   attempt, but only if the deadline (3.2) leaves at least 2 seconds
   after the sleep. Otherwise the first result is final. The second
   result is final, even if it is also `UNKNOWN`. There is never a third
   attempt.
4. The final body (or no body) is what section 6 reads. Both the lamp
   and the alerts come from the same response.

The grey lamp still means "could not get or read the status". The retry
only stops a single short blip from turning it grey.

### 3.2 One deadline for the whole fetch

The connect and read timeouts do not bound DNS lookup or the total
download time (0001 section 6.4 already says so). So adding the timeouts
up gives no real worst case. Instead, the whole fetch, both attempts and
the sleep included, has one **fetch deadline of 20 seconds**, counted
from the moment the refresh starts.

- Each attempt runs the HTTP request on its own short-lived worker
  thread. The refresh thread waits for it with `Thread.join(remaining)`,
  where `remaining` is the time left until the deadline.
- If the worker has not finished by then, the refresh thread calls
  `disconnect()` on the attempt's connection (the worker publishes it
  through an `AtomicReference`, so the refresh thread sees it; if it is
  still `null`, there is nothing to close), which closes a socket that
  is stuck in a read, treats the attempt as "no body", and moves on. It
  never reads anything that worker produces later. A worker stuck in DNS
  cannot be stopped. It is left to end by itself, and its result is
  dropped.
- Pure Java in `Refresh`: `FETCH_DEADLINE_MILLIS = 20_000`,
  `ATTEMPT_TIMEOUT_MILLIS = 8_000`, `RETRY_PAUSE_MILLIS = 1_000`, and
  `static boolean shouldRetry(boolean unknown, long remainingMillis)`.
  It returns true only when `unknown` is true and `remainingMillis -
  RETRY_PAUSE_MILLIS >= 2_000`.

After the fetch, the refresh only checks whether it was superseded
(3.3), draws, and (after the vision gate) runs the alert step (6.6).
None of these touch the network. So `pending.finish()` is reached about
20 seconds after the refresh starts at most. That is inside Android's
60-second limit for background broadcasts, with room left over. It is
still longer than the ~10 seconds the `goAsync` documentation suggests.
This is accepted, and it only happens when the network hangs.

### 3.3 Superseded refreshes are discarded

Refreshes can overlap. Each one runs on its own thread, so a slow
refresh that started before a settings save could finish after the new
one, and then draw (and alert on) the old URL's status. To stop this:

- `Refresh` holds a static counter. `static synchronized int begin()`
  increments it and returns the new value. `static synchronized boolean
  isLatest(int id)` returns true only if no refresh has begun since
  `id`.
- `LampWidget.refresh` calls `Refresh.begin()` first, before it reads
  the URL from `SharedPreferences`. Then it fetches.
- After the fetch, the refresh thread takes a static lock. Inside the
  lock it calls `isLatest(id)`. If that is false, it does nothing more:
  no drawing, no alert state read or written, and no notification posted
  or cancelled. It then calls `pending.finish()`. If `isLatest(id)` is
  true, it draws, and after the vision gate runs the alert step (6.6),
  all still inside the lock.
- The fetch itself is never inside the lock. So a refresh waiting for
  the lock waits only for another refresh's drawing and alert step, and
  never for its network.

The newest refresh always gets to draw, because nothing newer has begun
to discard it. And it reads the URL after it has begun, so it uses the
URL the settings just saved. (`SharedPreferences.apply()` updates the
in-memory values at once, and the receiver runs in the same process.)
If several refreshes start close together, only the last one draws.
That is fine, since it is also the freshest.

## 4. Settings activity

### 4.1 The Gitomat URL

- Stored in `SharedPreferences` file `gmlamp`, key `dashboard_url`.
  Default: the `dashboard_url` string resource
  (`https://gitomat.anaconda-richter.ts.net/`).
- The widget tap, and the tap on every notification, open this URL.
  Both use one `PendingIntent.getActivity` with request code 0 for
  `ACTION_VIEW` on this URL. Its flags are
  `FLAG_UPDATE_CURRENT | FLAG_IMMUTABLE`. Intents with different URLs
  are different `PendingIntent`s, so a notification that is already
  showing keeps the URL it was posted with. That is why changing the URL
  cancels every alert (6.3).
- The status URL is derived from it and is no longer stored anywhere.
  The `status_url` string resource is removed. `dashboard_url` stays in
  `strings.xml` as the default and is the only URL in the source.
- `GmUrl.statusUrl(String dashboardUrl)` (pure Java) returns the status
  URL, or `null` if the input is not valid. Valid means: after trimming
  whitespace, `java.net.URI` parses it, the scheme is `http` or `https`
  (any case), the host is not empty, and there is no query and no
  fragment. The status URL is the URL with any trailing `/` removed,
  plus `/status.json`. Examples:
  - `https://gm.example.ts.net/` -> `https://gm.example.ts.net/status.json`
  - `http://100.64.0.1:8080` -> `http://100.64.0.1:8080/status.json`
  - `https://h/gm/` -> `https://h/gm/status.json`
  - `ftp://h/`, `h/`, `https://`, `https://h/?x=1` -> `null`
- If the stored URL is somehow invalid, the widget uses the default URL
  for both the fetch and the tap.
- `http://` URLs need cleartext traffic, which targetSdk 35 blocks by
  default. The `<application>` element gets
  `android:usesCleartextTraffic="true"`. This allows cleartext to any
  host HC enters, not only tailnet hosts. It is acceptable because the
  fetch is a read-only status request, and for the intended tailnet
  URLs the traffic travels inside the encrypted Tailscale tunnel.

### 4.2 Screen

`SettingsActivity` is a plain `android.app.Activity` (no AppCompat, no
`PreferenceActivity`) with the theme
`@android:style/Theme.DeviceDefault`. (`Theme.DeviceDefault.DayNight`
needs API 29, which is above minSdk 26.) Its layout,
`res/layout/settings.xml`, is a `ScrollView` with
`android:fitsSystemWindows="true"` (targetSdk 35 draws activities
edge to edge, and this keeps the content out from under the system
bars). Inside it is a vertical `LinearLayout`, with 16dp padding, that
holds, top to bottom:

1. A label "Gitomat URL", an `EditText` (`inputType="textUri"`) holding
   the current URL, and a **Save** button. Save trims the text and runs
   `GmUrl.statusUrl` on it. If the result is `null`, the field shows the
   error "Enter an http:// or https:// URL" (`EditText.setError`) and
   nothing is saved. Otherwise the URL is stored and the activity
   requests a refresh (4.3).
2. A **Notifications** heading and the controls from section 6.5. They
   are left out until the vision gate is passed.

The screen has no other controls, and nothing else is shown about gm.

### 4.3 Immediate refresh

The activity sends
`new Intent(context, LampWidget.class).setAction(Refresh.ACTION)` as a
broadcast:

- in `onResume`, so on opening the screen and on coming back to it (for
  example from Android's notification settings, where HC may have just
  turned notifications on);
- after every successful save. Saves are the URL Save button and every
  notification control change that is saved (6.5).

This goes down the existing `REFRESH_ALL` path (0001 section 6.3). With
no widgets on the home screen, it goes down the `CANCEL_ALARM` path
instead, which cancels the alarm and (after the vision gate) clears all
alerts (6.7).

### 4.4 Manifest

0001 section 6.1 said "No activities". v0.2 changes the manifest like
this:

- `<application>` gets `android:icon="@mipmap/ic_launcher"` and
  `android:usesCleartextTraffic="true"`.
- One `<activity android:name=".SettingsActivity"
  android:exported="true" android:label="@string/app_name">` with a
  `MAIN` / `LAUNCHER` intent filter. Opening the app icon opens the
  settings. Tapping the widget still opens the dashboard.
- After the vision gate: `<uses-permission
  android:name="android.permission.POST_NOTIFICATIONS" />`.

Still no services, jobs, boot receiver, or exact alarms. The widget's
refresh alarm is unchanged.

## 5. Release build

`./build.sh` with no argument is unchanged: it builds
`build/gmlamp-debug.apk` exactly as in 0001 section 8.

`./build.sh release` builds **`build/gmlamp-release.apk`**:

- Steps 1 to 6 (compile through `zipalign`) are the same as for the debug
  build. Neither build passes `--debug-mode` to `aapt2 link`, and the
  manifest never sets `android:debuggable`, so the release APK is not
  debuggable.
- Step 7 signs with the release keystore instead of the debug keystore:
  ```
  apksigner sign --ks "$GMLAMP_RELEASE_KEYSTORE" \
      --ks-key-alias "$GMLAMP_RELEASE_KEY_ALIAS" \
      --ks-pass env:GMLAMP_RELEASE_STORE_PASS \
      --key-pass env:GMLAMP_RELEASE_STORE_PASS \
      --out build/gmlamp-release.apk build/aligned.apk
  ```
  then `apksigner verify build/gmlamp-release.apk`.
- Environment variables:

  | Variable | Default |
  |----------|---------|
  | `GMLAMP_RELEASE_KEYSTORE` | `$HOME/.config/gmlamp/release.keystore` |
  | `GMLAMP_RELEASE_KEY_ALIAS` | `gmlamp` |
  | `GMLAMP_RELEASE_STORE_PASS` | none. Required. Used for both the store and the key, since a PKCS12 keystore (the `keytool` default) uses one password for both. |

- Before compiling anything, the script fails with a clear message if
  the keystore file does not exist or `GMLAMP_RELEASE_STORE_PASS` is
  unset. The message gives the `keytool -genkeypair` command HC would run
  to create the keystore. The script **never creates a release
  keystore**. Creating and keeping the release key is HC's job, and the
  key never goes in the repository.
- Any other argument prints `usage: ./build.sh [release]` and exits
  non-zero.

A release-signed APK cannot be installed over a debug-signed one.
Moving to it means uninstalling the debug build first, which removes the
widget and the settings.

## 6. Notifications (only after the vision gate)

### 6.1 Channels

`Notices` creates three channels with `NotificationManager.
createNotificationChannel`. Creating a channel again is harmless, so it
does this at the start of `Notices.postable()` (6.3), before every post,
and in `SettingsActivity.onCreate`.

| Channel id | Name | Importance | Notification id |
|------------|------|------------|-----------------|
| `idle` | Idle | `IMPORTANCE_DEFAULT` | 1 |
| `unreachable` | Unreachable | `IMPORTANCE_DEFAULT` | 2 |
| `action` | Action needed | `IMPORTANCE_DEFAULT` | 3 |

Sound, vibration, Do Not Disturb, and quiet hours are left to Android
and the per-channel settings. gmlamp sets none of them.

Every notification uses `ic_notify.xml` as its small icon: a white
24dp circle, radius 8 in a 24x24 viewport. Its tap intent is the same
`PendingIntent` the widget uses (4.1), and it uses
`setAutoCancel(true)`. There are no actions and no expanded content.

| Kind | Title | Text |
|------|-------|------|
| idle | Gitomat is idle | No run is working. |
| unreachable | Gitomat unreachable | Can't read status. Is Tailscale on? |
| action | Action needed | the line from 6.4 |

### 6.2 Settings and stored state

All in `SharedPreferences` file `gmlamp`:

| Key | Type | Default | Meaning |
|-----|------|---------|---------|
| `notify_idle` | boolean | false | idle alert on |
| `idle_grace_min` | int | 5 | one of 0, 5, 15, 30 |
| `notify_unreachable` | boolean | false | unreachable alert on |
| `unreachable_grace_min` | int | 15 | one of 5, 15, 30 |
| `notify_action` | boolean | false | action-needed alert on |
| `idle_since` | long | 0 | wall-clock ms when idle was first seen; 0 = not idle |
| `idle_notified` | boolean | false | idle alert posted for this stretch |
| `unreachable_since` | long | 0 | as above, for unknown |
| `unreachable_notified` | boolean | false | as above |
| `action_notified` | string set | empty | run keys (6.4) last seen while the action alert was on |
| `alert_url` | string | empty | the dashboard URL the state above belongs to |

The first five keys are **settings**; the rest are **alert state**. All
alerts are off by default. A new install asks for nothing.

### 6.3 Idle and unreachable

`Alerts.decide` (pure Java) takes the settings, the stored state, the
effective dashboard URL this refresh fetched from (4.1, read after
`Refresh.begin()`), the final lamp kind (section 3), the action-needed
run list from 6.4 (or `null`), the set of **postable** kinds, and `now`
(`System.currentTimeMillis()`). It returns the new state and a list of
changes, each one either *post kind text* or *cancel kind*.
`LampWidget` carries out the changes through `Notices` and saves the
state (6.6).

**Postable.** A kind is postable when Android would show it right now.
`Notices.postable()` works this out just before `decide`. It first
creates the channels (6.1), then counts a kind as postable when
`NotificationManager.areNotificationsEnabled()` is true (on API 33+
this is false until `POST_NOTIFICATIONS` is granted, and on every API
level it is false when HC has turned gmlamp's notifications off), and
that kind's channel exists and its importance is not
`IMPORTANCE_NONE`. A missing channel counts as not postable. The rules
below never post a kind that is not postable, and they **never record
an alert as sent unless they post it**. Wherever a rule says "post and
set `notified`" (or "post and set `action_notified`"), a kind that is
not postable gets neither: no post, and `notified` (or
`action_notified`) stays as it was. Cancels and the `since` timers are
not affected. So a condition that is still on when permission arrives
posts at the first refresh after that, with its grace already counted.

**URL changed.** `decide` checks this first. If the URL differs from
`alert_url`, the state belongs to another server. `decide` cancels every
kind that is showing (`idle_notified`, `unreachable_notified`, or a
non-empty `action_notified`), resets all alert state, and sets
`alert_url` to the new URL. Then it applies the rules below to the reset
state as usual. So the new server's grace periods start from `now`, a
condition seen on the old server never posts for the new one, and no
notification keeps the old server's link. On a new install `alert_url`
is empty and nothing is showing, so this only stores the URL.

Each of the two conditions has an **on**, an **off**, and a **no
news** case, decided by the lamp kind:

| Lamp kind | idle | unreachable |
|-----------|------|-------------|
| `IDLE` | on | off |
| `RUNNING` | off | off |
| `UNKNOWN` | no news | on |

Rules, the same for both conditions:

- **Switch off:** if `notified`, cancel. Reset `since` to 0 and
  `notified` to false.
- **On:** if `since` is 0, or later than `now` (the clock went back),
  set `since = now`. Then, if not `notified` and
  `now - since >= grace minutes x 60000`, post and set `notified`.
- **Off:** if `notified`, cancel. Reset `since` and `notified`.
- **No news:** change nothing.

So each sustained stretch posts at most once. A stretch shorter than its
grace posts nothing. The notification goes away by itself when the
condition ends. An unknown blip does not restart the idle stretch, and
it does not cancel an idle notification that is already showing.

### 6.4 Action needed

`Runs.needingYou(String body)` (pure Java) returns a list of run keys,
or `null` if it cannot read them:

- It returns `null` if `Lamp.fromJson(body)` is `UNKNOWN`, if
  `data.projects` is missing or not an array, if any project is not an
  object or its `runs` is missing or not an array, or if any run is not
  an object or lacks a string `project`, `run_id`, or `state`. It never
  throws.
- Otherwise it returns, in JSON order, one key
  `<project>/<run_id> · <state>` for every run whose `state` is exactly
  one of `passed`, `unvalidated`, `failed`, `error`. Example:
  `gitomat/ticket-074-run-001 · failed`. The full `run_id` is used
  as-is, and gmlamp does not shorten it. The middle dot is written as
  `"\u00b7"` in Java source, because `build.sh` and `test.sh` run
  `javac` without `-encoding`.

The field names were checked against real `gm --json status` output on
2026-12-25. Each run object carries its own `project`, `run_id`, and
`state`, as strings. Ticket 5 checks them again before fixing the rule.

This is gmlamp's own rule about run states, which 0001 avoided. It
drives only this notification. The orange ring still comes only from
`overall.needs_attention`, so the two can disagree; for example, gm may
flag a stale accepted run that is not in the list above.

`Alerts.decide`, for the action alert:

- **Switch off:** if `action_notified` is not empty, cancel. Clear it.
- **Run list is `null`:** change nothing.
- **Run list is empty:** if `action_notified` is not empty, cancel.
  Clear it.
- **Run list is not empty:** if it holds any key that is not in
  `action_notified`, post. The text is the single key when there is one
  run, else `<n> runs need you`. Either way, set `action_notified` to
  exactly the current keys. Exception (6.3, postable): if a post is due
  but `action` is not postable, nothing is posted and `action_notified`
  is left unchanged, so the new keys still count as new next time.

Every *post* change that `decide` returns also carries its **unsent
state**: the value that kind's sent marker had in the state `decide`
worked on, after the URL reset and before this post was recorded. For
idle and unreachable that is always `notified` false (they only post
when not yet notified). For action it is the `action_notified` set as
it stood after the URL reset: empty when the URL changed, otherwise the
stored set. The pure method `Alerts.postFailed(state, change)` returns
`state` with that kind's sent marker set back to the change's unsent
state. Everything else in `state`, including `alert_url` and the `since`
timers, is kept as `decide` left it. 6.6 uses it when a post throws.

A key includes the state, so a run that goes from `failed` to `error`
posts again. A shrinking list does not post and does not update the
text. If HC dismisses the notification, it stays dismissed until a new
key appears.

### 6.5 Settings controls

Under the **Notifications** heading on the settings screen, top to
bottom:

1. `Switch` "Idle (red)" and a `Spinner` with "0 min", "5 min",
   "15 min", "30 min".
2. `Switch` "Unreachable (gray)" and a `Spinner` with "5 min", "15 min",
   "30 min".
3. `Switch` "Action needed".
4. A button "System notification settings" that starts
   `Settings.ACTION_APP_NOTIFICATION_SETTINGS` with
   `Settings.EXTRA_APP_PACKAGE` set to the package name.

Every change saves at once and then sends the refresh from 4.3, except
a switch turned on while the permission below is missing. There is no
Save button for these.

**Permission.** On API 33 and later, when a switch is turned on and
`POST_NOTIFICATIONS` has not been granted:

1. The switch is **not saved**, and no refresh is sent. Its stored value
   stays off while the permission dialog is open, so no refresh can act
   on it yet.
2. The activity calls `requestPermissions`, with a request code that
   names the switch (1 idle, 2 unreachable, 3 action).
3. In `onRequestPermissionsResult`, for that request code:
   - **Granted:** save the switch on, show it on, and send the refresh
     from 4.3. That refresh re-evaluates the alerts with the permission
     in place, so an alert that is already due posts now.
   - **Denied** (or an empty result, which Android gives when the dialog
     is cancelled): show the switch off. Nothing needs saving, since it
     was never saved on. If Android no longer shows the dialog after
     earlier denials, the result arrives at once as denied; HC can then
     allow notifications through "System notification settings".

The result is matched by request code, not by the `Switch` object, so
it still works if the activity was recreated while the dialog was open.
Below API 33 no request is needed, and the switch saves at once. The
permission is never requested at any other time.

This screen keeps the stored setting honest. It is not what stops an
alert being recorded as sent too early: the postable check in 6.3 is,
because the permission or the app's notifications can also be turned
off later in Android's settings.

### 6.6 Wiring in `LampWidget`

This is the alert step from section 3.3. It runs only for a refresh
that is still the latest. It runs after the widget is drawn, inside the
same static lock, and the refresh thread does this:

1. reads the settings and the state;
2. calls `Runs.needingYou` on the final body (or uses `null` if there is
   no body);
3. calls `Notices.postable()` (6.3), then `Alerts.decide`, passing the
   dashboard URL this refresh read after `Refresh.begin()` (the one its
   fetch used);
4. cancels and posts as told, and only then saves the new state with
   `apply()`. If a post throws (for example a `SecurityException`
   because the permission was revoked a moment after step 3), that
   alert was not sent, so before saving the step replaces the new state
   with `Alerts.postFailed(newState, change)` (6.4). This rolls back
   only the recording of that post. It does **not** go back to what
   step 1 read: if the URL changed, step 1 still holds the old server's
   `action_notified`, and restoring it would mark the new server's
   matching keys as already sent. The next refresh then tries again.

The lock means two overlapping refreshes (a tick and a settings refresh)
cannot both post. The latest-only check means a superseded refresh
(for example, one still using the old URL) never changes the alert
state. None of the four steps touch the network, so the lock is held
only briefly.

### 6.7 No widget left: clear all alerts

Alerts need a widget (see the limits below), so when none is left they
are cleared rather than left behind. `LampWidget.clearAlerts` runs in
`onDisabled` (the last widget was removed) and on the `CANCEL_ALARM`
path (a refresh broadcast arrived with no widgets, for example from the
settings screen). It does this, in order:

1. calls `Refresh.begin()`. This makes every refresh still in flight a
   superseded one (3.3), so none of them can post later;
2. takes the same static lock as the alert step. A refresh already
   inside the lock finishes first, and anything it posted is cancelled
   in the next step;
3. cancels notification ids 1, 2, and 3 (cancelling one that is not
   showing is harmless) and resets all alert state (6.2) to its defaults,
   including `alert_url`. The settings are kept.

This also covers switching an alert off while no widget exists: the
settings screen's refresh goes down `CANCEL_ALARM`, which clears
everything. With a widget, the "switch off" rules in 6.3 and 6.4 do it.

Known limits, accepted for v0.2:

- Alerts are only checked when the widget refreshes. So they need the
  widget on the home screen.
- The refresh alarm does not wake the phone (0001 section 6.3), so while
  the phone sleeps, alerts arrive late, shortly after it wakes. Grace
  delays are measured from the first refresh that saw the condition.

## 7. Tests

`./test.sh` also compiles `GmUrl.java` and `test/app/gmlamp/GmUrlTest.java`
and runs `java -cp build/test app.gmlamp.GmUrlTest`. After the vision
gate it also compiles `Runs.java`, `Alerts.java`, and
`test/app/gmlamp/AlertsTest.java`, and runs `AlertsTest`. It still needs
only a JDK. The new tests use the same `main` and check helpers as
`LampTest`, with no JUnit.

`GmUrlTest` covers at least:

- `GmUrl.statusUrl`: every example in 4.1, plus uppercase `HTTPS`,
  surrounding whitespace, and several trailing slashes.

`LampTest` (its existing Refresh part) also covers:

- `Refresh.shouldRetry`: false when the lamp is not unknown; true when
  it is unknown and plenty of time is left; true at exactly 3 000 ms
  left; false at 2 999 ms and at 0 or less.
- `Refresh.begin` and `isLatest`, in this order: begin `a`; `isLatest(a)`
  is true; begin `b`; `isLatest(a)` is false and `isLatest(b)` is true.
  This is the "slow old refresh finishes after a newer one" ordering
  from 3.3. The old one must see that it is superseded.

`AlertsTest` (after the vision gate) covers at least:
- `Runs.needingYou`: each of the four states is picked, and other states
  (`working`, `queued`, `merged`) are not; runs across several projects
  keep JSON order; an empty `runs` gives an empty list; each `null` rule
  in 6.4; an unknown status gives `null`.
- `Alerts.decide`, for idle and unreachable: no post before the grace
  has passed; a post at exactly the grace; grace 0 posts on the first
  idle tick; no second post while the condition lasts; cancel when it
  ends, and a later stretch posts again; no news leaves the state alone,
  so an unknown blip neither cancels idle nor restarts its timer;
  switching off cancels and resets; a clock going back restarts `since`.
- `Alerts.decide`, for action needed: the first non-empty list posts;
  the same list does not post again; a new key posts; a shrinking list
  does not post; an empty list cancels; `null` changes nothing;
  switching off cancels and clears; the single-run and `<n> runs need
  you` texts.
- `Alerts.decide`, not postable (regression for the Android 13
  permission race, 6.3 and 6.5): with idle on, grace 0, and `idle` not
  postable, nothing is posted, `idle_notified` stays false, and
  `idle_since` is set; the next call, with `idle` postable, posts at
  once. With a non-empty run list and `action` not postable, nothing is
  posted and `action_notified` stays empty; the next call with the same
  list and `action` postable posts. A condition that ends while not
  postable still cancels and resets.
- `Alerts.decide`, URL changed (regression for 6.3): state from URL `A`
  with idle seen 30 minutes ago, idle and unreachable both notified, and
  a non-empty `action_notified`; call it with URL `B`, lamp `IDLE`, grace
  5. All three kinds are cancelled, nothing is posted, `idle_since` is
  `now`, and `alert_url` is `B`. A second call 5 minutes later with `B`
  posts idle. A call with an empty stored `alert_url` and nothing
  notified cancels nothing.
- `Alerts.postFailed` (regression for 6.6): idle and unreachable go back
  to `notified` false with `since` and `alert_url` kept. For action with
  the same URL, `action_notified` goes back to the stored set. URL
  changed plus failed post: stored state from URL `A` has
  `action_notified = {k}`; call `decide` with URL `B` and run list
  `[k]`. It cancels action and posts `k`. `postFailed` on that post
  gives `action_notified` empty and `alert_url` `B`, never `{k}`; a
  following `decide` with `B` and `[k]` posts `k` again.

The worker threads and `join` in 3.2, the lock in 3.3, `clearAlerts` in
6.7, the settings
screen, the channels, and the permission are Android wiring.
`./build.sh` compiles them, and section 9 checks them.

## 8. README

`README.md` (add it if it is still missing) also covers:

- opening the app icon for settings, and what the URL field does;
- `./build.sh release`, its three environment variables, and that the
  release key is created by hand and kept outside the repository;
- that installing the release APK over a debug install needs an
  uninstall first;
- that the debug build is not debuggable either (section 5); the two
  builds differ only in their signing key;
- after the vision gate: the three alerts, that they are off by default,
  that they need the widget on the home screen, and that quiet hours are
  set in Android's own notification settings.

## 9. Manual check for HC

With Tailscale on:

1. Install the new APK. The launcher shows the slate icon with the green
   lamp and G. Opening it shows the settings, laid out below the status
   bar.
2. Tapping the widget still opens the dashboard in the browser.
3. Enter `ftp://x` and press Save: an error appears, and nothing changes.
   Enter the real URL with no trailing slash and press Save: the widget
   redraws within a few seconds.
4. Turn Tailscale off for about 5 seconds and back on, with the screen
   on. The lamp does not go grey, or goes grey for at most one tick.
5. Superseded refresh: enter `http://100.64.0.254/` (an address on the
   tailnet range that does not answer, so its fetch hangs) and press
   Save. Within 2 seconds, enter the real URL again and press Save. The
   lamp shows the real status within a few seconds, and it does **not**
   turn grey about 20 seconds later when the hung fetch gives up. Then
   enter the hanging URL alone and save: the lamp turns grey no later
   than about 20 seconds afterwards, and the app does not crash. Finally
   enter the real URL again and save, and wait until the lamp shows the
   real status before going on.
6. `./build.sh release` with the variables set produces
   `build/gmlamp-release.apk`.
   `aapt2 dump xmltree --file AndroidManifest.xml build/gmlamp-release.apk`
   shows no `debuggable`, and `apksigner verify --print-certs` shows the
   release certificate. Without `GMLAMP_RELEASE_STORE_PASS` the script
   stops with a clear message. `./build.sh` still builds the debug APK.

After the vision gate:

7. On Android 13+, with a fresh install, turn on "Action needed". The
   permission prompt appears. Deny it: the switch turns off again.
8. Make sure at least one run needs you (for example a failed run). Turn
   "Action needed" on. While the prompt is open, wait over a minute (at
   least one widget tick), then allow. One notification with the run's
   key (or `<n> runs need you`) appears within a few seconds. It does
   not repeat each minute. Tapping it opens the dashboard. When the run
   is resolved, it goes away.
9. Set unreachable to 5 min and turn Tailscale off with the screen on.
   There is no notification for about 5 minutes, then one. Turning
   Tailscale on clears it.
10. "System notification settings" opens Android's page for gmlamp and
   shows the three channels.
11. With the unreachable alert showing, save a different reachable URL.
   The alert disappears at the next refresh, and no idle alert appears
   before the new server's grace has passed.
12. With an alert showing, remove the widget from the home screen. The
   alert disappears and does not come back. Add the widget again: alerts
   start fresh, with full grace periods.
13. With "Action needed" on, open "System notification settings" and
   turn gmlamp's notifications off. Wait for a widget tick while a new
   run needs you; no notification appears. Turn notifications back on
   and return to the settings screen. The notification for that run
   appears within a few seconds.
