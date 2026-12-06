# Publishing to Google Play: closed test checklist

Personal developer accounts created after 13 Nov 2023 must run a **closed test with at least 12 testers opted in for 14 continuous days** before applying for production. Start this as early as possible; app updates can ship during the test.

## 1. One-time: create the upload key (5 minutes, on your computer)

Android Studio includes `keytool`. In a terminal:

```bash
keytool -genkeypair -v -keystore upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 upload.jks > upload.jks.b64      # macOS: base64 -i upload.jks -o upload.jks.b64
```

Store `upload.jks` and its password in a password manager. **Never commit it.** With Play App Signing, Google holds the real app-signing key; if this upload key is lost, it can be reset through Play Console support.

Then on GitHub, go to **Settings → Secrets and variables → Actions → New repository secret** and add:

| Secret | Value |
|---|---|
| `UPLOAD_KEYSTORE_BASE64` | contents of `upload.jks.b64` |
| `UPLOAD_STORE_PASSWORD` | the keystore password |
| `UPLOAD_KEY_ALIAS` | `upload` |
| `UPLOAD_KEY_PASSWORD` | the key password (same as the store password if you pressed Enter) |

## 2. Build the bundle

Push a version tag (or run the **release** workflow manually from the Actions tab):

```bash
git tag v1.3.0 && git push origin v1.3.0
```

The workflow uploads `play-store-bundle` (the `.aab` file for Play) as an artifact. It also publishes the signed APK on the repo's **Releases** page, which gives you a permanent public download link for Reddit and F-Droid.

## 3. Play Console (about 45 minutes)

1. Go to https://play.google.com/console and register a personal account (US$25 one-time; identity verification can take a few days, so start now).
2. **Create app:** name *Jyotish Calc*, default language English (India), App, Free.
3. **App content**:
   - **Privacy policy URL:** `https://github.com/ronaksingh27/JyotishCalc/blob/main/PRIVACY.md`
   - **Ads:** No
   - **App access:** All functionality available without special access
   - **Content rating:** answer the questionnaire (no violence, user content, gambling and so on). Category: Reference/Lifestyle.
   - **Target audience:** 18+ (simplest; avoids the Families policy)
   - **Data safety:** "No data collected" and "No data shared". This is accurate because the app has no internet permission.
   - **Government apps / Financial features / Health:** No
   - **AI-generated content:** if Play Console asks, say that the app uses Google's on-device Gemini Nano (optional, off by default) to rephrase computed chart facts, and that users can report and hide AI text in the app ("Report" button).
4. **Store listing:** use the text below. Screenshots: at least 2 phone screenshots (Charts tab, Highlights, Kundli matching, Today's panchang, Dasha). Feature graphic: 1024×500.
5. **Testing → Closed testing → Create track:** upload `app-release.aab`, add release notes, then add testers as an email list (Google accounts). Save → Review → **Start rollout**.
6. Share the **opt-in link** with testers. Each tester must open the link, accept, and install from Play, then **stay opted in for 14 days**.
7. After 14 days with 12 or more testers: **Production → Apply for production access**, and answer the questions about your testing honestly and specifically.

### Finding 12 testers
Friends and family with Android phones, college or work groups, and tester-exchange communities. Recruit 15–20 to allow for dropouts. Message to send:

> I've built a free, offline Vedic astrology app (kundli, guna milan, daily panchang). Google requires 14 days of testing before it can go public. Could you join? 1) Open this link and tap "Become a tester": <opt-in link>  2) Install from Play  3) Keep it installed for 14 days. Feedback welcome, but not required. Thank you!

## Store listing text

**App name (30 max):** Jyotish Calc: Kundli Matching

**Short description (80 max):** Offline Vedic kundli, guna milan, panchang & dasha. No ads, no data collected.

**Full description:**

Jyotish Calc is a precise Vedic astrology calculator that works completely offline. No ads, no sign-up, no data collection.

KUNDLI (BIRTH CHART)
• Rasi chart and all 16 divisional charts: D1, D2, D3, D4, D7, D9 Navamsa, D10 Dasamsa, D12, D16, D20, D24, D27, D30, D40, D45, D60
• North Indian and South Indian chart styles
• Planet positions with nakshatra, pada, dignity, retrograde and combust flags
• Ashtakavarga (Bhinna and Sarva)

KUNDLI MATCHING (GUNA MILAN)
• 36-guna Ashtakoota: Varna, Vashya, Tara, Yoni, Graha Maitri, Gana, Bhakoot, Nadi
• Nadi and Bhakoot dosha with traditional exceptions
• Manglik (Mars) check from Lagna and Moon

DAILY PANCHANG
• Tithi, Nakshatra, Yoga, Karana with end times
• Rahu Kaal, Yamaganda, Gulika Kaal, Abhijit Muhurat
• Choghadiya and Hora for day and night

YOUR DAILY READING
• A Daily tab for every chart: today's rating, Tarabala, Chandrabala and Chandrashtama with exact times
• Your current Sookshma dasha and the planet changes that matter today
• Optional on-device AI (supported phones) explains it in plain words, privately on your phone

DASHA, TRANSITS AND HIGHLIGHTS
• Vimshottari dasha: Mahadasha to Prana, with the running period highlighted
• Transits on your chart, Sade Sati and Saturn/Jupiter positions, sign changes for the year
• Highlights: traditional Parashari meanings for your dasha, Lagna, Moon, nakshatra and yogas, each showing the chart fact behind it

ACCURATE AND PRIVATE
• Swiss Ephemeris astronomy, the same engine used by professional software
• Lahiri, True Chitra, Raman, KP and Yukteshwar ayanamsa; mean or true node
• No internet permission: your birth details never leave your phone
• Encrypted storage; optional password-protected backup and restore
• Share chart images, copy as text, or export full data as JSON
• Free and open source

**Hindi short description (80 max):** ऑफ़लाइन वैदिक कुंडली, गुण मिलान, पंचांग व दशा। विज्ञापन नहीं, डेटा संग्रह नहीं।

**Hindi full description (opening; add as the hi-IN translation):**

ज्योतिष कैल्क एक सटीक वैदिक ज्योतिष ऐप है जो पूरी तरह ऑफ़लाइन चलता है। न विज्ञापन, न साइन-अप, न कोई डेटा संग्रह।
• जन्म कुंडली: लग्न चार्ट और सभी 16 वर्ग चार्ट (D1 से D60), उत्तर व दक्षिण भारतीय शैली
• कुंडली मिलान: 36 गुण अष्टकूट, नाड़ी व भकूट दोष, मांगलिक जाँच
• दैनिक पंचांग: तिथि, नक्षत्र, योग, करण, राहु काल, यमगंड, गुलिक काल, अभिजीत मुहूर्त, चौघड़िया, होरा
• विंशोत्तरी दशा, गोचर, साढ़े साती, अष्टकवर्ग
• स्विस एफेमेरिस पर आधारित सटीक गणना
• आपकी जन्म जानकारी कभी आपके फ़ोन से बाहर नहीं जाती
