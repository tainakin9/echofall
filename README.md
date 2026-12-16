# ECHOFALL

*It hears everything.*

ECHOFALL is an atmospheric 2.5D side-scrolling horror escape game for Android (landscape only).
You play a young woman in a yellow raincoat, armed with nothing but an amber flashlight, trying to escape
**ECHO** - a tall, eyeless creature with glowing red cracks that hunts by **sound**.

## Download

- **Latest APK:** https://github.com/tainakin9/echofall/releases/latest/download/echofall.apk
- All builds: https://github.com/tainakin9/echofall/releases
- Every push builds the APK with GitHub Actions (`.github/workflows/build.yml`). It is also uploaded as the `echofall-apk` workflow artifact.

## How to play

| Control | What it does |
|---|---|
| Left-side joystick | Push gently to **walk** (quiet). Push all the way to **run** (loud). |
| JUMP | Jump over debris, gaps, and loose cans. |
| CROUCH | Toggle. Silent movement, smaller silhouette, fits under low pipes. |
| SLIDE | Fast dash under obstacles (makes some noise). |
| THROW | Throw a bottle. It shatters and lures ECHO toward that spot. You only have a few. |
| ACT | Context action: HIDE / LEAVE (lockers, wardrobes, hollow trunks), PULL switches, READ notes, VALVES puzzle. |
| LIGHT / DARK | Flashlight. On lets you see, but ECHO spots you from twice as far. |

### Core mechanics
- **Noise meter:** running, hard landings, cracking branches, kicking cans, turning valves and opening doors all make noise. The louder you are, the farther it carries. ECHO walks to the source of every sound it hears.
- **AI states:** stalking, investigating, searching, chasing, and checking hiding spots. The HUD tells you which one it is in.
- **Hide / run / distract:** hide out of its sight, outrun it and break line of sight, or throw a bottle to send it somewhere else.
- **It adapts:** hide in the same spot too often and it checks that spot (claw marks warn you). Use too many bottles and it stops falling for them for long. If it **sees** you hide, it will find you.
- **Fair deaths:** every death shows what went wrong and how to avoid it. You restart in the last **safe room** (checkpoint), and progress is saved.
- **Hazards:** timed steam vents, live rails that spark in cycles, collapsing floorboards, wide gaps, locked doors (keycards), powered gates (switches), and valve-lock doors that you open by matching symbols painted elsewhere in the level.

### Chapters
1. **The Facility** - an abandoned research facility. Learn to move quietly, hide, and find the red keycard.
2. **The Woods** - a dark forest. Dry branches are loud, there are wide gaps, ECHO is ahead of you, and a high route lets you skip the noisy ground.
3. **Line 9** - an abandoned subway station. Steam rhythms, live rails with safe ledges above, and a power switch.
4. **Ashgrove House** - an old isolated house. Rotten floors, lightning, and the first valve-lock puzzle.
5. **Lab Zero** - the underground laboratory. ECHO is faster and learns quicker. Everything combines into a final lockdown chase to the elevator.

## Tech
- Native Kotlin, custom `SurfaceView` game loop, no game engine and no third-party libraries.
- All graphics are drawn procedurally on a hardware-accelerated Canvas: parallax layers, fog, a flashlight cone and darkness mask, and flickering lights.
- All audio is synthesized at runtime (`AudioTrack` PCM): ambient drone, wind, a heartbeat, a pursuit score that intensifies with proximity, and every sound effect. There are no audio assets.
- minSdk 24, targetSdk 34, `sensorLandscape`, immersive full screen.
- Build locally with `./gradlew assembleDebug` (JDK 17, Android SDK 34).
- The debug keystore is committed on purpose so every CI build has the same signature, and new APKs install over old ones.

---

## راهنمای فارسی: دانلود و نصب

۱. روی گوشی این لینک را باز کن:
**https://github.com/tainakin9/echofall/releases/latest/download/echofall.apk**
(یا به صفحه‌ی [Releases](https://github.com/tainakin9/echofall/releases) برو و فایل `echofall.apk` آخرین نسخه را بزن.)

۲. بعد از دانلود، فایل را باز کن. اگر اندروید پیغام «نصب برنامه‌های ناشناس» داد، در تنظیمات به مرورگرت اجازه‌ی **Install unknown apps** بده و دوباره فایل را باز کن.

۳. **Install** را بزن. بعد بازی ECHOFALL را باز کن و گوشی را افقی نگه دار. با هدفون تجربه‌ی بهتری داری 🎧

نکته‌ها:
- با جوی‌استیک سمت چپ آرام هل بدهی، آهسته و بی‌صدا راه می‌روی. اگر تا ته هل بدهی، می‌دوی و صدا ایجاد می‌کنی.
- موجود با **صدا** شکار می‌کند. نشانگر NOISE را بالا سمت چپ زیر نظر داشته باش.
- با دکمه‌ی LIGHT چراغ‌قوه را خاموش کن تا از دور دیده نشوی. بطری پرت کن تا حواسش پرت شود.
- نسخه‌های جدید روی نسخه‌ی قبلی نصب می‌شوند و پیشرفت بازی‌ات حفظ می‌شود.
