# Luma Cine

Android app + home-screen widget that tells you what to watch tonight from **your own list** (the TMDB watchlist that Cinematics syncs to).

- **Widget**: poster, title, ratings. Stretch it tall for the full card (backdrop, IMDb · Rotten Tomatoes · Metascore · FilmAffinity, platforms, synopsis). **Explorar** turns it into a live 3×3 grid with chips; the magnifier opens a search bar over the home screen that filters the grid as you type (Enter = AI search).
- **Narrar**: OpenAI writes what it is about and why to watch it, and reads it aloud.
- Data: TMDB (list, details, platforms), OMDb (IMDb/RT/Metascore), FilmAffinity (read from its page, one title at a time, cached a week; falls back to a link).
- Keys are typed in the app's settings and stay on the phone.

Plain Java, no libraries, like the other Luma apps. Built by GitHub Actions (JDK 21, Gradle 8.7).

This product uses the TMDB API but is not endorsed or certified by TMDB.
