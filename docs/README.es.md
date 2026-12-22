# Luma Cine

Elige qué ver esta noche desde tu lista de TMDB.

**[Cómo empezar](#instalar)** · [English](../README.md) · [Contacto](https://github.com/Santiagoc57/LumaCine/issues/new?title=Contacto%20%7C%20Luma%20Cine) · [![CI](https://github.com/Santiagoc57/LumaCine/actions/workflows/build.yml/badge.svg)](https://github.com/Santiagoc57/LumaCine/actions/workflows/build.yml)

**Primera prueba.** Conecta tu cuenta de TMDB y añade el widget a la pantalla de inicio de Android. Pulsa **Explorar** para ver nueve afiches a la vez.

<img src="assets/social-preview.png" width="480" alt="Luma Cine · Android · Watchlist">

## Instalar

Necesitas Android 8 o posterior, conexión para consultar el catálogo y tus propias credenciales. La interfaz está en español.

1. En [GitHub Actions](https://github.com/Santiagoc57/LumaCine/actions/workflows/build.yml) abre una compilación exitosa. Con la sesión iniciada, descarga el artefacto `LumaCine-APK` si sigue disponible.
2. Descomprime el archivo e instala el APK en un dispositivo de prueba. Si el artefacto caducó, puedes compilar desde el código.

## Elegir una película

1. Añade una película a tu lista en TMDB. En **Tu cuenta**, configura tu clave de API v3 de TMDB y pulsa **Conectar** para autorizar el acceso.
2. Añade el widget a la pantalla de inicio. Amplíalo para ver sinopsis, puntuaciones y plataformas cuando haya datos.
3. En **Explorar** filtra la cuadrícula 3 × 3 con la lupa. Si la lista está vacía, comprueba que conectaste la misma cuenta de TMDB.

## Servicios opcionales

OMDb aporta puntuaciones adicionales. Para FilmAffinity puedes configurar RapidAPI. **Narrar** usa OpenAI para generar y leer una descripción. La búsqueda con IA y la narración pueden enviar consultas o información de películas al proveedor. Revisa sus tarifas antes de usarlas.

This product uses the TMDB API but is not endorsed or certified by TMDB.

## Compilar y probar

Usa JDK 21, Gradle 8.7 y Android SDK 34 desde la raíz del proyecto.

```sh
gradle :app:testDebugUnitTest :app:assembleDebug
```

El APK de prueba queda en `app/build/outputs/apk/debug/app-debug.apk`. El flujo de Actions usa una firma de depuración si falta la clave de publicación.

## Contacto y colaboración

¿Te interesa Luma Cine o quieres colaborar? [No dudes en contactarme por GitHub](https://github.com/Santiagoc57/LumaCine/issues/new?title=Contacto%20%7C%20Luma%20Cine).

[Reporta un error](https://github.com/Santiagoc57/LumaCine/issues/new?template=bug.md) o [propón una mejora](https://github.com/Santiagoc57/LumaCine/issues/new?template=feature.md). Para empezar, prueba la guía y envía una corrección con el paso que te generó dudas.

Los reportes son públicos. Omite datos personales y credenciales. Si te resultó útil, puedes dejar una estrella o [ver mis otros proyectos](https://github.com/Santiagoc57?tab=repositories).
