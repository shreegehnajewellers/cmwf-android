# ᑕᗰᗯᖴ — Android app

A native Android shell around **https://cmwf-2fo.pages.dev**. The app loads the live site, so every
Cloudflare upload shows up in the app straight away. A new APK is only needed when the native part changes.

## What the app adds over the website
- Fingerprint, face or PIN **app lock** (Settings › Login & security › App lock)
- Real **haptics** instead of the web's buzz
- The phone's own **share sheet**
- **Save to gallery** on full-screen photos, and real file downloads (Downloads/CMWF)
- **Home-screen shortcuts**: long-press the icon for Messages, Reels, Discover, My profile
- **Streak reminder** at 9 PM when a streak would break tonight
- **Back button** that goes back instead of closing the app
- Status bar that matches the light or dark theme, a splash screen with the logo, and an offline screen
- ᑕᗰᗯᖴ links can open in the app

## How the APK is built
Nothing is installed on this computer. GitHub builds it:
1. Upload this folder to a GitHub repo (branch `main`).
2. **Actions** builds it in about 5–10 minutes.
3. Download `cmwf.apk` from **Releases** on your phone and install it ("Install unknown apps" must be allowed for your browser).

The site-side code is `js/native.js` in the website. It does nothing in a normal browser.
