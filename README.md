# Jyotish Calc

An offline Vedic astrology calculator for Android. It computes Rasi and all 16 Shodasavarga charts, Vimshottari dashas, transits, panchang, Ashtakavarga and dignities from birth details. The calculations use the Swiss Ephemeris, the same astronomy library that professional desktop software such as Jagannatha Hora relies on.

* **Fast:** on a desktop JVM, a full chart takes about 0.25 ms once warm (18 ms cold), and a year of transit sign changes about 23 ms. Expect a few times that on a phone, which is still instant. The release APK should be about 5–6 MB (an estimate; not yet measured).
* **Private and secure:** the app has **no INTERNET permission**. Saved charts are encrypted with AES-256-GCM using a key in the Android Keystore, and they are excluded from cloud backup.
* **Dependable:** the engine is checked against the official Swiss Ephemeris Python binding on random births (8,720 checks, 0 failures). Positions agree to within 0.6″. Saves are atomic, and if the data files are ever missing the app falls back to the ephemeris's built-in model.

## Features (v1)

| Area | Details |
|---|---|
| Charts | D1, D2, D3, D4, D7, D9, D10, D12, D16, D20, D24, D27, D30, D40, D45, D60 (Parashari rules), North or South Indian style, vargottama flags |
| Planets | Sidereal longitude, sign, nakshatra and pada, star lord, whole-sign house, dignity (exalted, moolatrikona, own, friend, neutral, enemy, debilitated), retrograde, combust, D9 sign |
| Dasha | Vimshottari Mahadasha → Antardasha → Pratyantardasha → Sookshma tree, the running chain down to Prana, and the balance at birth |
| Transits | Any date; positions shown on the natal Lagna and counted from the natal Moon, with BAV/SAV bindus, Sade Sati and Ashtama/Ardhashtama Shani, and sign changes for the next 12 months (to the minute) |
| Panchang | Tithi, Vara (sunrise-based), Nakshatra, Yoga, Karana, sunrise and sunset |
| Ashtakavarga | Bhinnashtakavarga for 7 planets plus Sarvashtakavarga (always 337) |
| Settings | Ayanamsa (Lahiri, True Chitra, Raman, KP, Yukteshwar), mean or true node, dasha year length, chart style |
| Kundli matching | 36-guna Ashtakoota (Varna, Vashya, Tara, Yoni, Graha Maitri, Gana, Bhakoot, Nadi) with Nadi/Bhakoot dosha exceptions and a Manglik check from Lagna and Moon; copy the result as text |
| Daily panchang | For a home city chosen once (no location permission): tithi, nakshatra, yoga and karana with end times; Rahu Kaal, Yamaganda, Gulika, Abhijit; day and night Choghadiya and Hora, with the current one highlighted; summary card on the home screen |
| Highlights | Offline, rule-based Parashari interpretations: running Maha/Antardasha (planet theme + houses it occupies and rules) and the next change; Saturn (Sade Sati, Ashtama/Ardhashtama), Jupiter and Rahu–Ketu transits from the Moon with bindus; Lagna, Lagna lord, Moon sign, janma nakshatra; yogas (Gajakesari, Budhaditya, Pancha Mahapurusha, Chandra-Mangala, yogakaraka, Raja, Viparita, Parivartana, Neecha bhanga); strong and weak planets. Every item shows the chart fact behind it. Deliberately no health, death, legal or money predictions |
| Daily | A Daily tab on every chart: the day's rating (favourable, mixed or careful); Tarabala, Chandrabala and Chandrashtama with exact end times; the Moon's house theme; the running Sookshma dasha; and planet sign changes and stations that day. Each line is tagged Good or Caution and has its "Why", and it refreshes each day |
| On-device AI (optional) | On phones with Gemini Nano (such as recent Pixel and OnePlus flagships), Settings → On-device AI rewrites Highlights and the daily reading in plain words, on the phone. Off by default, greyed out on unsupported phones. It only rephrases computed facts, a filter removes sensitive topics, and users can report and hide any AI text in the app |
| Ask (AI chat, compatible phones only) | A per-chart chat that appears only on phones with Gemini Nano. Every question carries that chart's computed facts (never name, birth date or place). Health, death, self-harm, legal and money questions get a fixed reply (self-harm points to Tele-MANAS 14416) and never reach the model. Answers are filtered before display, every answer can be reported, and history is encrypted per chart |
| Share & export | Chart image (D1 + D9 + running dasha) through any app's share sheet; copy as plain text (for notes, messages or an AI assistant); save the full data as versioned JSON (`jyotishcalc.chart/1`: every position, all 16 vargas, three dasha levels, panchang, Ashtakavarga, the transit shown) |
| Backup | Back up all charts to one file and restore it on a new phone. An optional password encrypts it with AES-256-GCM (key from PBKDF2-SHA256, 150k iterations). Restore skips charts already on the phone. Still no storage or internet permission: files go through Android's own save/open screens |
| Input | Offline search of 34,000 cities with IANA time zones (historical DST is handled), manual coordinates, a UTC-offset override for old records, and warnings for DST gaps and overlaps |

## Architecture

```
native/                 Swiss Ephemeris C sources (AGPL) + swe_jni.c bridge + CMakeLists.txt
engine/                 Pure Kotlin/JVM: every astrology rule, no Android dependency
  Ephemeris.kt          interface (fakeable in tests) + SwissEph.kt JNI implementation
  Vargas / Dasha / Dignity / Ashtakavarga / Panchang / Transits / Chart.kt
  src/test/             JUnit rule tests (./gradlew :engine:test)
  verify/               golden cross-check vs pyswisseph (verify.sh)
app/                    Jetpack Compose UI, Material 3, single activity
  data/                 ProfileStore (Keystore-encrypted), CityDb (offline), Settings
  ui/                   Profiles, BirthForm, Chart (6 tabs), Settings, ChartDiagram (Canvas)
  assets/ephe/          sepl_18.se1 + semo_18.se1: 0.001″ precision, years 1800–2399
```

The design rule: all astrology logic lives in `engine/` and is tested on the JVM, while `app/` only displays results. The UI never calculates anything itself.

## Build

1. Install **Android Studio** (current stable). From SDK Manager, add **Android SDK 36**, **NDK (Side by side)** and **CMake 3.22.1**. Studio usually offers to install these on the first sync anyway.
2. Choose *File → Open* and select this folder. Wait for the Gradle sync to finish.
3. Run on a device or emulator (*Run ▶*), or from a terminal:
   ```bash
   ./gradlew :engine:test :app:assembleDebug
   # APK: app/build/outputs/apk/debug/app-debug.apk
   ```
4. If you push to GitHub, `.github/workflows/build.yml` builds the APK and runs the golden verification on every push.

> **Status:** the engine has been compiled and verified. The Android UI module was written against Compose BOM 2025.06 / AGP 8.10 but could not be compiled in the environment where it was written, because Google Maven was blocked there. Expect to fix a few small compile issues on the first build. If Studio offers newer AGP or BOM versions, accept them.

### Release build (Play Store)

See **PUBLISHING.md** for the CI release workflow, closed-test checklist and store listing text. To build locally:

```bash
keytool -genkey -v -keystore upload.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload
```
Create `keystore.properties` in the project root (it's git-ignored):
```
storeFile=upload.jks
storePassword=…
keyAlias=upload
keyPassword=…
```
Then run `./gradlew :app:bundleRelease` and upload `app/build/outputs/bundle/release/app-release.aab`. Keep `upload.jks` backed up somewhere safe. With Play App Signing a lost upload key can be reset, but resetting it is a slow process.

## Verifying accuracy

```bash
bash engine/verify/verify.sh 40
```
This builds the native library for your machine, generates random births (1900–2050, five regions, every ayanamsa, both node types) and compares the engine with `pyswisseph`. It checks positions, Lagna, ayanamsa, JD, signs, houses, padas, all 16 vargas (using an independent table-based implementation), Mahadasha dates, Antardasha nesting, Ashtakavarga totals and tithi.

For a manual check, enter a few charts you know into Jagannatha Hora or another trusted tool with the same ayanamsa and node settings, and compare.

## Licence

AGPL-3.0, required because the app links the Swiss Ephemeris (© Astrodienst AG). Publishing the source satisfies this and also makes a good portfolio piece. City data comes from GeoNames (CC BY 4.0).

## Roadmap

1. **Kundli matching** (Ashtakoota Guna Milan, Manglik check). This is the biggest search-traffic driver in India, so build it first.
2. Shadbala and Bhava Bala; common yogas (Gajakesari, Pancha Mahapurusha, Raja yogas, Kemadruma).
3. Jaimini: Chara karakas, Chara dasha, Arudha padas. KP: Placidus cusps, sub-lords.
4. Share a chart as an image or PDF; Hindi, Tamil, Telugu and Marathi UI; a "today's panchang" home-screen widget.

## Launch playbook

**Before you submit**
* Play Console costs a one-time US$25. **Personal accounts created after 13 Nov 2023 must run a closed test with at least 12 testers opted in for 14 continuous days** before production access. Start that clock on day 1, while you're still polishing. Friends and colleagues, or tester-exchange communities on Reddit, work well for finding testers.
* New apps must target **API 36**; this project already does.
* Fill in the **Data safety** form with "No data collected or shared". That claim is true here because the app has no internet permission, and it becomes your marketing line. You'll also need a privacy-policy URL; a short page on GitHub Pages saying exactly that is enough.

**Store listing (ASO)**
* Title: *Jyotish Calc: Kundli, Dasha & Navamsa*. Short description: *Offline Vedic birth chart: D1–D60, Vimshottari dasha, transits. No ads, no data collection.*
* Keywords to work into the description: kundli, janam kundali, vedic astrology, horoscope, navamsa, dasha, panchang, sade sati, ashtakavarga, lahiri.
* Screenshots: a North-style D1 chart, the D9 chart, the dasha tree with the running period highlighted, transits with Sade Sati, and a privacy screen. Add a Hindi listing, which costs little and reaches far more users.

**Distribution**
* **F-Droid:** open source, no trackers and builds from source, so it fits F-Droid's inclusion policy exactly. The F-Droid audience also files good bug reports.
* **GitHub Releases** with the signed APK, and a README GIF.
* **Communities:** Vedic astrology subreddits such as r/vedicastrology (lead with "free, offline, open source, verified against Swiss Ephemeris", not with a sales pitch), plus *Show HN* and r/androiddev, where the engineering angle (a JNI C ephemeris, 0.25 ms per chart, a golden test harness) gets attention.

**Metrics for your résumé** (there's no analytics SDK because of the privacy stance, so these come from the stores)
* Play Console: installs, monthly active users, ratings, and the crash-free rate from Android vitals.
* GitHub stars and forks, plus F-Droid downloads.
* Engineering numbers: chart time 0.25 ms, APK size, and accuracy verified to under 1″ across 8,720 automated checks.
