# DialLearn v3 — Interactive Kids Learning Lock & Telugu Voice Coach

A super-lightweight (~3–4 MB R8-minified), 100% offline Android app lock engineered for a 4-year-old child. Turns strict 2-minute app locks into joyful, zero-frustration 10-second learning moments with **interactive full-screen wallpapers**, **real family photos**, **parent voice clips**, and **9 kid-friendly mini-modules**.

## What's Inside v3
- **Hard App Block + Zero Audio Leak (Fixed Immediate Lock):** Immediately halts media, mutes `STREAM_MUSIC` to `0`, kicks locked apps to Home, and locks strictly every 2 minutes (1–15 min slider). Setup grace delay now applies *only* to Android Settings—never delays locking selected apps.
- **Interactive Full-Screen Wallpapers (4 Custom WebP Worlds + Gallery Photo):**
  - 🚀 **Space Stars**, 🌈 **Meadow Clouds**, 🌊 **Ocean Bubbles**, 🦁 **Safari Fireflies** — tapping anywhere on the lock sky spawns sparkling stars, ripples, and playful sound chimes.
- **Smart Phone Number Learning Curve:**
  - **Auto-Ladder (Backward Chaining):** Starts with only the last 2 digits blank and automatically advances (`2 → 3 → 5 → 7 → 10`) every 3 clean unlocks.
  - **Color-Coded Chunks (`5-5` / `3-3-4`)** + **5-Second Auto-Nudge** + **Anti-Mash 300ms Debounce**.
  - **Musical Xylophone Keypad** + `🎵` **Rhythm Chant** + **Stepping-Stone Mascot Progress** + **Green `📞 CALL` Button Finale**.
  - **Telugu Prompts + English-Only Numbers (`Zero`–`Nine`)** + **Real Gallery Photos** + **5-Second Custom Parent Voice Clips** + **Live 10-Digit Mastery Heatmap**.
- **8 Interactive Modules Beyond Phone Numbers (Parent Skill Mixer):**
  1. 🥭 **Pop-to-Count & Feed-the-Puppy Math**
  2. 🚂 **Pattern Detective (`ABAB` / `AAB` Trains)**
  3. ✏️ **Rainbow Finger-Tracing Canvas (`A–Z`, `0–9`, Shapes)**
  4. 🛡️ **My Name Builder, Home City & Street Safety**
  5. 🔤 **Phonics & Opposites ("I Spy")**
  6. 🦉 **Eye-Rest Owl** (10-second gentle eye break)
  7. 🐶 **Shake to Wake the Puppy** (Accelerometer + tap fallback)
  8. 🎂 **Blow Out the Candles** (Mic blow detection + tap-to-puff)
  9. 🌙 **Phone Is Sleepy** (Optional bedtime / daily cap moon screen) + **⏰ 10-Second Soft Heads-Up Pill**
- **1-Tap Stealth Home Widget (Anti-Kid):** Looks like a dull dark status pill (`DL · ON`). Main 75% body ignores taps; only the subtle top-right dot (`·`) toggles ON/OFF in 1 tap.
- **OLED 4-Tab Parent Dashboard (`Home`, `Skills`, `Themes`, `Setup`)** protected by Fingerprint/Math gate, zero internet permission, and blocked cloud/ADB backup.

## One-Click Build on GitHub Actions (Direct `.apk` Download — No Zip!)
1. Unzip `DialLearn-v3-Android-GitHub.zip` and push everything (including `.github/workflows/build-apk.yml`) to your GitHub repo:
   ```bash
   git init -b main
   git add -A
   git commit -m "DialLearn v3"
   git remote add origin https://github.com/<your-username>/<your-repo>.git
   git push -u origin main --force
   ```
2. Open the **Actions** tab → wait ~90s for unit tests + R8 Release build to pass.
3. Under **Artifacts**, tap **`DialLearn-v3.0-release.apk`** — it downloads directly as an `.apk` file ready to install!
