# MOVIE FILMS

Elige qué ver esta noche desde tu Watchlist.

**[Cómo empezar](#instalar)** · [English](../README.md) · [Contacto](https://github.com/Santiagoc57/LumaCine/issues/new?title=Contacto%20%7C%20MOVIE%20FILMS) · [![CI](https://github.com/Santiagoc57/LumaCine/actions/workflows/build.yml/badge.svg)](https://github.com/Santiagoc57/LumaCine/actions/workflows/build.yml)

**Primera prueba.** Pulsa **Explorar películas** sin iniciar sesión. Busca por título y año o por director en la selección local.

**Versión de prueba 3.10.1** · Antes Luma Cine. Para conservar tu perfil, actualiza sobre la instalación anterior sin desinstalarla. El acceso con Google está limitado a cuentas de prueba autorizadas.

En GitHub Actions, los cambios en `main` generan un APK firmado. Para anunciar una versión a todos los usuarios, ejecuta **Compilar APK** en `main` manualmente y marca **Publicar una actualización**.

## Instalar

Necesitas Android 8 o posterior. Puedes elegir español o inglés. La selección editorial funciona sin conexión. Los pósters y las consultas en vivo requieren internet.

1. En [GitHub Actions](https://github.com/Santiagoc57/LumaCine/actions/workflows/build.yml) abre una compilación exitosa. Con la sesión iniciada, descarga el artefacto `LumaCine-APK` si sigue disponible.
2. Descomprime el archivo e instala el APK en un dispositivo de prueba. Si el artefacto caducó, puedes compilar desde el código.

## Elegir una película

1. En **Explorar películas** puedes buscar por título y año, ver tendencias y cargar más resultados sin registrarte. Las 16 películas de la selección local están disponibles si falla el catálogo en línea. Desde **Mi biblioteca → Continuar con Google** puedes guardar y recuperar tus datos sin clave de TMDB. Consulta el [acceso en pruebas y la migración](Google-Drive.md).
2. Pulsa los destellos junto al buscador para abrir **¿Qué veo hoy?**. Elige el tiempo y toca una alternativa para destacarla. **Hoy no** se puede deshacer. **Me quedo con esta** conserva intactos el historial y la Watchlist.
3. Con Google puedes mezclar películas de la Watchlist con descubrimientos. Solo se consultan fichas con un identificador de película confirmado. Sin iniciar sesión puedes elegir país en **Dónde ver** o desde el botón de destellos. El filtro de plataformas solo acepta títulos incluidos en la suscripción. La ficha distingue opciones gratuitas, con anuncios, alquiler y compra. Datos de JustWatch vía TMDB.
4. Si tienes un perfil personal de TMDB, puedes filtrar por género y suscripciones, o pedir ayuda a la IA de forma explícita. En la Watchlist, el orden de guardado se aplica por separado a películas y series. **Comprobar más** revisa hasta ocho títulos cada vez.
5. El widget de Google abre tu biblioteca. Los widgets del perfil de TMDB conservan los pósteres y los filtros anteriores.

## Servicios opcionales

OMDb aporta puntuaciones adicionales. Para FilmAffinity puedes configurar RapidAPI. **Narrar** usa OpenAI para generar y leer una descripción. La búsqueda con IA y la narración pueden enviar consultas o información de películas al proveedor. Revisa sus tarifas antes de usarlas.

This product uses the TMDB API but is not endorsed or certified by TMDB.

## Compilar y probar

Usa JDK 21, Gradle 8.7 y Android SDK 34 desde la raíz del proyecto.

```sh
gradle :app:testDebugUnitTest :app:assembleDebug
```

El APK de prueba queda en `app/build/outputs/apk/debug/app-debug.apk`. El flujo de publicación exige la firma de distribución y se detiene si falta la clave.

## Contacto y colaboración

¿Te interesa MOVIE FILMS o quieres colaborar? [No dudes en contactarme por GitHub](https://github.com/Santiagoc57/LumaCine/issues/new?title=Contacto%20%7C%20MOVIE%20FILMS).

[Reporta un error](https://github.com/Santiagoc57/LumaCine/issues/new?template=bug.md) o [propón una mejora](https://github.com/Santiagoc57/LumaCine/issues/new?template=feature.md). Para empezar, prueba la guía y envía una corrección con el paso que te generó dudas.

Los reportes son públicos. Omite datos personales y credenciales. Si te resultó útil, puedes dejar una estrella o [ver mis otros proyectos](https://github.com/Santiagoc57?tab=repositories).
