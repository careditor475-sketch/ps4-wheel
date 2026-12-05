# PS4 Wheel

Turns an Android phone (8.0+, with a gyroscope) into a Wi-Fi steering wheel for a PS4.
It speaks the Remote Play protocol through the protocol core of
[chiaki-ng](https://github.com/streetpea/chiaki-ng) (commit 43728af). No video or audio is decoded.

**Status:** the protocol code and JNI bridge were run on desktop Linux against a fake console,
and the steering logic has unit tests. It has not been built as an APK or tried on a real PS4 yet.

## 1. Build the APK

### From a phone, using GitHub (no computer)

1. Create a new **private** repository on github.com.
2. **Add file → Upload files**: upload `ps4-wheel.zip` as it is. Commit.
3. **Add file → Create new file**, name it `.github/workflows/build.yml`, paste the contents of
   `build.yml`, commit.
4. Open the **Actions** tab and wait for **Build APK** (the first run compiles OpenSSL, so it is slow).
5. Open the finished run, download **ps4-wheel-apk**, unzip it and tap `app-debug.apk`.
   Android asks you to allow installing from your browser or file manager.

If the run is red, copy the first error from the log of the failed step.

### From a computer (Linux or macOS)

Needs JDK 17, the Android SDK (platform 35, NDK 28.2.13676358, CMake 3.22.1), `protoc`,
Python 3 with the `protobuf` package, `perl` and `make`. Windows needs WSL.
The first build downloads OpenSSL 1.1.1w from openssl.org.

    ./gradlew testDebugUnitTest assembleDebug

## 2. Get your PSN Account ID (Base64)

This is not your username. It looks like `AbCdEfGhIjk=`.

- **Easiest:** open <https://psn.flipscreen.games/>, enter your Online ID, copy the **Encoded ID**.
  Your profile must be findable by "Anyone" in PSN privacy settings; you can change it back afterwards.
  This is a third-party site, and it only needs your Online ID. Never give it your password.
- **Without a third-party lookup:** run chiaki-ng's
  [`scripts/psn-account-id.py`](https://github.com/streetpea/chiaki-ng/blob/main/scripts/psn-account-id.py)
  (Python 3 with `requests`). It has you sign in on Sony's page.

## 3. Prepare the PS4 (system software 8.0 or newer)

1. **Settings → Remote Play Connection Settings**: tick **Enable Remote Play**.
2. **Settings → Account Management → Activate as Your Primary PS4**.
3. Optional, to wake it from the phone: **Settings → Power Save Settings → Set Features Available in
   Rest Mode**: enable **Stay Connected to the Internet** and **Enable Turning On PS4 from Network**.
4. Phone and PS4 on the same router. Use 5 GHz on the phone and a cable to the PS4 if you can.
   Guest networks and "AP isolation" block the connection.

## 4. Pair (once)

1. On the PS4: **Settings → Remote Play Connection Settings → Add Device**. Leave the 8-digit code on screen.
2. In the app: **SETUP → Find PS4** (or type the IP from Settings → Network → View Connection Status).
3. Paste the Account ID, type the code, press **Pair**.
4. Close the dialog and press **CONNECT**. If the PS4 user has a login passcode, the app asks for it.

## 5. Drive

1. Mount the phone in the wheel, hold the wheel straight, press **RECENTER**.
   The zero point is saved. Recenter again if it drifts.
2. Left edge = L2 (brake / reverse). Right edge = R2 (gas). Both work at once.
3. Volume Up = R1 (handbrake), Volume Down = Triangle.
4. Bottom row: menu buttons, PS, and **WALK** (pushes the left stick forward when you are on foot).

| On screen | PS4 button |
|---|---|
| HANDBRAKE | R1 |
| ENTER / EXIT | Triangle |
| CAMERA | Circle (GTA V cinematic camera) |
| OPTIONS | Options |
| ✕ □ ◀ ▲ ▼ ▶ PS | same |

Not included: right stick, L1, L3, R3, Share, touchpad. In GTA V that means no free camera,
radio wheel or R3 look-behind from the phone.

## Troubleshooting

| Message | What to do |
|---|---|
| Pairing failed | Code screen still open? Account ID belongs to the user signed in on the PS4? IP correct? |
| Remote Play on Console is already in use | Close other Remote Play apps, wait 30 seconds |
| Remote Play on Console crashed | Restart the PS4 |
| Connection Refused | PS4 off or in rest mode, wrong IP, or Remote Play disabled |
| RP-Version mismatch | Update the PS4 system software |

**SETUP → Show connection log** has the details. Reserve the PS4's IP address in your router so it
does not change.

Steering feels sluggish near the centre: GTA V has its own stick dead zone, so lower
**Max steering angle** and set the app's deadzone to 0.

## How it works

    app/src/main/java/com/ps4wheel/app/
      MainActivity.kt          screen, touch, volume keys, connection status
      SettingsDialog.kt        sliders, search, pairing, wake, log
      input/SteeringSensor.kt  game rotation vector -> steering angle
      input/SteeringMath.kt    angle, deadzone and stick mapping
      input/ControllerInput.kt combines buttons, pedals and steering
      net/                     discovery, saved keys, session lifecycle, JNI declarations
      ui/                      hold buttons and the wheel indicator
    app/src/main/cpp/
      wheel_jni.c              JNI bridge
      stubs.c                  inert replacements for internet Remote Play
      chiaki/                  vendored protocol core (aia.h and config.h replaced)
      third_party/             nanopb, jerasure, gf-complete

**Steering angle.** The rotation vector becomes a rotation matrix; its third row is "world up" seen
from the phone, and `atan2(R[7], R[6])` is the wheel's rotation. Euler angles from `getOrientation`
are avoided because they break down when a phone stands upright. Left stick X runs from -32768 to 32767.

**Network.** The PS4 still sends its smallest video stream; the app receives and discards it.
Leaving the app releases all controls and disconnects.

## License

Includes chiaki-ng code under AGPL-3.0 with an OpenSSL exception (see `LICENSE`), so the whole app
is under that license: if you give the APK to someone else, give them the source too.
nanopb, jerasure and gf-complete keep their own licenses, found in their folders.
`app/debug.keystore` is a throwaway debug key; do not use it to publish an app.
