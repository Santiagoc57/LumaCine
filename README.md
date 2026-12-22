# Luma Cine

Choose tonight’s film from your watchlist.

**[Get started](#install)** · [Español](docs/README.es.md) · [Contact](https://github.com/Santiagoc57/LumaCine/issues/new?title=Contact%20%7C%20Luma%20Cine) · [![CI](https://github.com/Santiagoc57/LumaCine/actions/workflows/build.yml/badge.svg)](https://github.com/Santiagoc57/LumaCine/actions/workflows/build.yml)

**Try it.** Connect your TMDB account, then add the widget to your Android home screen. Tap **Explorar** to browse nine posters at a time.

<img src="docs/assets/social-preview.png" width="480" alt="Luma Cine · Android · Watchlist">

## Install

You need Android 8 or later, internet access for catalog lookups and your own credentials. The interface is in Spanish.

1. Sign in to GitHub and open a successful [Android build](https://github.com/Santiagoc57/LumaCine/actions/workflows/build.yml). Download the `LumaCine-APK` artifact if available.
2. Extract the archive and install the APK on a test device. If the artifact has expired, build from source below.

## Pick a film

1. Add a movie to your TMDB watchlist. In **Tu cuenta**, enter your TMDB v3 API key and choose **Conectar** to authorize access.
2. Add the home-screen widget. Resize it for the synopsis, ratings and streaming platforms when available.
3. In **Explorar**, use the magnifier to filter a 3 × 3 grid. If the list appears empty, check that you connected the same TMDB account.

## Optional services

OMDb supplies additional ratings. FilmAffinity can use RapidAPI. **Narrar** uses OpenAI to write and read a description aloud. AI search and narration can share queries or movie details with the provider. Check API pricing before use.

This product uses the TMDB API but is not endorsed or certified by TMDB.

## Build and test

Use JDK 21, Gradle 8.7 and Android SDK 34 from the project root.

```sh
gradle :app:testDebugUnitTest :app:assembleDebug
```

Find the test APK at `app/build/outputs/apk/debug/app-debug.apk`. The Actions workflow falls back to debug signing when no release key is configured.

## Contact and contributions

Interested in Luma Cine or a collaboration? [Feel free to contact me on GitHub](https://github.com/Santiagoc57/LumaCine/issues/new?title=Contact%20%7C%20Luma%20Cine).

[Report a bug](https://github.com/Santiagoc57/LumaCine/issues/new?template=bug.md) or [suggest a feature](https://github.com/Santiagoc57/LumaCine/issues/new?template=feature.md). For a first contribution, try the setup guide and send a correction for any step that was unclear.

Issues are public. Leave out personal data and credentials. If this helped, consider a star or [explore my other projects](https://github.com/Santiagoc57?tab=repositories).
