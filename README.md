# MOVIE FILMS

Choose tonight’s film from your watchlist.

**[Get started](#install)** · [Español](docs/README.es.md) · [Contact](https://github.com/Santiagoc57/LumaCine/issues/new?title=Contact%20%7C%20MOVIE%20FILMS) · [![CI](https://github.com/Santiagoc57/LumaCine/actions/workflows/build.yml/badge.svg)](https://github.com/Santiagoc57/LumaCine/actions/workflows/build.yml)

**Try it.** Choose **Explore movies** without signing in. Search by title and year, or by director in the offline selection.

**3.10.2 test build** · Formerly Luma Cine. Install over your existing app to keep your profile. Google access is limited to approved test accounts.

GitHub Actions signs an APK on pushes to `main`. To offer an update to all users, run **Compilar APK** manually on `main` with **Publicar una actualización** checked.

## Install

Android 8 or later. Choose English or Spanish on the welcome screen. The editorial shelf works offline. Posters and live results require internet access.

1. Sign in to GitHub and open a successful [Android build](https://github.com/Santiagoc57/LumaCine/actions/workflows/build.yml). Download the `LumaCine-APK` artifact if available.
2. Extract the archive and install the APK on a test device. If the artifact has expired, build from source below.

## Pick a film

1. Use **Explore movies** to search by title and year, see weekly trends and load more results without an account. The 16 local picks remain available if the service is offline. Use **My library → Continue with Google** to sync without a personal TMDB key. See [Google account testing and migration](docs/Google-Drive.md).
2. Tap the sparkles next to search to choose from up to three titles. Set a time limit and tap an alternative to bring it up front. You can undo **Not tonight**. Picking a film leaves your history and Watchlist unchanged.
3. With Google, mix Watchlist movies and discoveries. Only verified movie IDs are used for lookups. Guests can pick a country in a film’s **Where to watch** section or in the sparkles menu. The services filter checks subscription access only. Free, ad-supported, rental and purchase options are shown separately. Availability data from JustWatch via TMDB.
4. With a personal TMDB profile, filter by genre and subscriptions or explicitly ask AI. Watchlist save order is kept separately for films and shows. **Check more** looks up to eight titles at a time.
5. The Google widget opens your library. TMDB profile widgets retain their existing poster views and filters.

## Optional services

OMDb supplies additional ratings. FilmAffinity can use RapidAPI. **Narrar** uses OpenAI to write and read a description aloud. AI search and narration can share queries or movie details with the provider. Check API pricing before use.

This product uses the TMDB API but is not endorsed or certified by TMDB.

## Build and test

Use JDK 21, Gradle 8.7 and Android SDK 34 from the project root.

```sh
gradle :app:testDebugUnitTest :app:assembleDebug
```

Find the test APK at `app/build/outputs/apk/debug/app-debug.apk`. Debug builds only use the debug key. Without an explicit local signing configuration, `assembleRelease` produces an unsigned APK. Keep the R8 file `app/build/outputs/mapping/release/mapping.txt` private for each published build.

The release workflow on main signs the APK separately. It stops if the key is missing, the signing certificate differs from the certificate used for 3.7.5, the package or version differs, or debugging is enabled. Key rotation requires a separate review of update compatibility.

To check a downloaded APK locally with Android SDK Build Tools, use a trusted copy of the verifier. The version argument is optional.

```sh
bash scripts/verificar-apk.sh LumaCine-3.7.5.apk 3.7.5
```

The preview build has a different package and signing certificate and will fail this check by design.

## Contact and contributions

Interested in MOVIE FILMS or a collaboration? [Feel free to contact me on GitHub](https://github.com/Santiagoc57/LumaCine/issues/new?title=Contact%20%7C%20MOVIE%20FILMS).

[Report a bug](https://github.com/Santiagoc57/LumaCine/issues/new?template=bug.md) or [suggest a feature](https://github.com/Santiagoc57/LumaCine/issues/new?template=feature.md). For a first contribution, try the setup guide and send a correction for any step that was unclear.

Issues are public. Leave out personal data and credentials. If this helped, consider a star or [explore my other projects](https://github.com/Santiagoc57?tab=repositories).
