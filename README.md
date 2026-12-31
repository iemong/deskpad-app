# teppan

**Use your phone as a trackpad and keyboard for an external monitor.**

When a Pixel is connected to an external display for desktop-style use, teppan turns the phone
screen into a trackpad and keyboard: drag to move the cursor, tap to click, two-finger scroll, and
typed text is inserted into the focused field on the big screen. It works through an
AccessibilityService, needs no internet or special permissions, and turns accessibility off
automatically when not in use so apps like PayPay are not blocked.

Source: [https://github.com/iemong/teppan](https://github.com/iemong/teppan)

No mouse, no dongle, no PC, no developer setup. You enable it once and it just works.

> **Status:** tested and working on a Pixel 9 Pro Fold — trackpad, cursor, drag, two-finger scroll,
> keyboard typing, Enter-to-send, and lock/unlock are all confirmed on real hardware.

<p align="center">
  <img src="docs/screenshot.png" width="760"
       alt="teppan on a phone — left: connected and ready with the on-screen keyboard; right: locked so no input reaches the desktop">
</p>

<p align="center"><sub>Left: connected (“Ready · display 3”) with the Gboard-style keyboard. Right: locked — no input reaches the desktop until you hold to unlock.</sub></p>

---

## What you need

- An Android phone that supports **Desktop mode** on an external display (e.g. Pixel 9 Pro Fold on
  current Android; requires Android 11 / API 30 or newer).
- A USB-C **DisplayPort** cable and a monitor (or a USB-C hub with HDMI).
- The teppan app (`teppan-release.apk`).

That's it. **You do not need adb, a rooted phone, Shizuku, or a computer.**

---

## Install

1. Copy `teppan-release.apk` to your phone and tap it to install.
   (You may need to allow "Install unknown apps" for your file manager the first time.)
2. Open **teppan**.

---

## Setup (about 20 seconds)

teppan needs one permission: an **Accessibility** service. This is what lets it move a cursor and
tap on the external display.

1. Open teppan and tap **Enable Accessibility** (or the status bar at the top).
2. In the Accessibility list, choose **teppan** and turn it **On**. Confirm the prompt.
3. Return to teppan. The banner disappears and the dot at the top turns green when it's ready.

By default teppan **turns Accessibility off when you leave the app**, close it, or unplug the
external display. That lets banking apps such as PayPay launch. The next time you open teppan,
tap **Enable Accessibility** again. You can keep the service on in the background from **Settings →
Auto-disable when leaving**.

There is **no keyboard to enable** — teppan types through the same accessibility permission, so once
the service is on, both the trackpad and keyboard work.

---

## Everyday use

1. Connect your phone to the monitor over USB-C and choose **Desktop** when prompted.
2. Open teppan. The top bar should read **"Ready · display …"**.
3. The whole phone screen is now your trackpad. A cursor appears on the monitor.

### Trackpad gestures

| Gesture on the phone | What happens on the desktop |
|----------------------|-----------------------------|
| Slide one finger | Move the cursor |
| Tap | Left click |
| Two-finger tap | Right click |
| Two-finger slide | Scroll |
| Tap, then press again and slide | **Grab and drag** (move a window, select text, drag a file) |

The drag follows your finger live — press, then keep sliding, and lift to drop.

### Settings

Tap the **settings icon** in the top bar to open settings:

- **Invert scroll direction** — off keeps the current swipe direction; on reverses two-finger scroll (natural / content-follows-finger).
- **Pointer speed** — how far the cursor moves for a given finger slide (default **1.4×**, range 0.4×–3.0×).
- **Scroll speed** — how far a two-finger swipe scrolls (default **1.0×**, same range).
- **Reset** restores those trackpad defaults.
- **Auto-disable when leaving** — on by default; turns Accessibility off when you leave teppan, close it, or unplug the display.
- **Turn off Accessibility** — turns the service off immediately while it is enabled.

Changes apply immediately and are saved across app restarts.

### Keyboard

1. Tap the **keyboard icon** in the top bar to show the keyboard.
2. **Click the text field you want on the desktop first** (with the trackpad) — that's where your
   typing goes.
3. Type. The layout is the familiar Gboard-style keyboard:
   - Letters, with **Shift** and a **?123** symbols page (and a further **=\<** page).
   - **Backspace**, **Space**, and **Enter**.
   - A **Copy / Paste / Cut / All** row for quick editing.
   - Each key gives a little pop-up preview and a haptic tap as you press it.
- Password fields are detected and left alone: teppan will not type into them, buffer their
  contents, or show character previews.

**Enter actually sends.** In a chat box it presses Send; in a browser address bar or a search box it
submits (Go / Search) — just like a real keyboard's Enter.

### Lock (so nothing happens by accident)

Tap the **padlock** in the top bar to **lock**. It changes to a closed lock, and a "Touchpad locked"
overlay appears — no taps, drags, scrolls, or keystrokes reach the desktop, and any drag, scroll,
or delayed Enter already in flight is aborted. This is handy when you set the phone down. To
unlock, press and **hold** the "Hold to unlock" button.

---

## Troubleshooting

- **Top bar says "connect a display (Desktop mode)"** — make sure the monitor is plugged in and you
  chose **Desktop** (not screen mirroring). When it's working the bar shows "Ready · display …".
- **Typing doesn't appear** — click the desktop text field with the trackpad *first*, then type.
  teppan types into the field you last clicked.
- **The status banner says Accessibility is off** — teppan turns the service off when you leave
  the app (default), or it was disabled in Settings. Tap **Enable Accessibility** and turn teppan
  back on.
- **A banking app won't open** — leave teppan or tap **Settings → Turn off Accessibility**, then open
  the banking app. Re-enable teppan when you come back.
- **Cursor feels too fast or too slow / scroll direction feels wrong** — tap **Settings** in the top bar
  and adjust pointer speed, scroll speed, or invert scroll. **Reset** restores the defaults.

---

## Is it safe? (privacy & permissions)

teppan is deliberately minimal:

- **No internet permission** — it can't send anything anywhere. Everything stays on your phone.
- **No "Display over other apps," no background service, no notifications, no root.**
- The one permission it uses (Accessibility) is scoped to exactly what it needs: dispatching taps to
  the external display and reading/writing the text field you're typing into. It watches **no**
  other accessibility events.
- By default the service turns itself off when teppan is not in the foreground, so it is not left
  running while you use other apps.
- The cursor is drawn using an accessibility overlay, so it needs no extra "draw over apps"
  permission.

---

## For developers

Project layout: a framework-free `core/` package (pure Kotlin gesture/pipeline/cursor logic, covered
by JUnit unit tests) with a thin Android layer on top — an `AccessibilityService` that
dispatches gestures and draws the cursor, and an Activity hosting the trackpad + on-screen keyboard.
No third-party runtime dependencies.

```bash
export ANDROID_HOME=/path/to/android-sdk

./gradlew :app:testDebugUnitTest    # run the core unit tests
./gradlew :app:lintDebug            # Android Lint (warnings fail the build)
./gradlew :app:assembleDebug        # -> app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:assembleRelease      # signed release (needs keystore.properties, see below)
```

**Signing:** release signing is loaded from a `keystore.properties` file at the repo root, which is
**gitignored** and not part of this repository. Copy `keystore.properties.example` to
`keystore.properties` and fill in your keystore path and passwords to produce signed release builds.
Without it, debug builds and an unsigned release still build fine.

**Tuning:** pointer speed, scroll speed, and scroll direction are user settings (Settings in the top
bar), persisted in `SharedPreferences`. Defaults and clamp bounds live in `core/InputConfig`.
Drag/tap timings remain constants in `AccessibilityInputSink`.

**Design:** see [ARCHITECTURE.md](ARCHITECTURE.md) for how it all fits together — the pure `core/`
pipeline, the accessibility techniques (coordinate-based typing, send-on-Enter, live drag), and the
threading model.

## Continuous integration

Pull requests and pushes to `main` run a single required check named **CI**. A green **CI**
result means:

- the Gradle Wrapper JAR checksum is valid, and `gradle-wrapper.properties` still pins the
  distribution SHA-256;
- the framework-free `core/` JUnit tests pass;
- Android Lint (`lintDebug`) reports no errors or warnings, except time-dependent version
  checks (`GradleDependency`, `NewerVersionAvailable`, `AndroidGradlePluginVersion`,
  `OldTargetApi`, and `ObsoleteSdkInt` for the adaptive-icon `mipmap-anydpi-v26` folder);
- the debug APK and an unsigned release APK both build;
- project invariants hold: `core/` stays free of Android imports, and the manifest does not
  declare `INTERNET`, `SYSTEM_ALERT_WINDOW`, or `FOREGROUND_SERVICE`.

Instrumented / emulator tests are not part of this gate. teppan drives a real external
Desktop-mode display through Accessibility, which GitHub-hosted runners cannot exercise
reliably; the gesture, lock, and text-target logic is covered by the JVM tests.

The debug APK is uploaded as the `teppan-debug-apk` artifact. When **CI** fails, test and
lint reports are uploaded as `teppan-ci-reports`.

After **CI** is set as a required status check on `main`, a pull request auto-merges once
that check is green.

---

## License

Released under the [MIT License](LICENSE) — free to use, modify, and distribute.

teppan is a fork of [auxiliaryutils/deskpad-app](https://github.com/auxiliaryutils/deskpad-app).
The original project and this fork remain under the MIT License.

*teppan (version 0.2). minSdk 30 · compileSdk 35 · Kotlin.*
