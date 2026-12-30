# El catálogo y la biblioteca de Luma Cine

## Explorar sin cuenta

Entra en **Explorar películas**. Prueba «Arrival 2016», abre la ficha y vuelve. En tendencias o búsquedas con más de una página, pulsa **Cargar más películas**. La selección editorial de 16 títulos sirve de respaldo si falla la red.

El APK lleva la dirección pública `https://luma-cine-catalogo.moviefilms.workers.dev`. En la compilación se puede sustituir con `LUMA_GUEST_ORIGIN`. El servicio de Cloudflare solo permite consultas de películas. No permite guardar, importar, iniciar sesión ni modificar datos de TMDB. El archivo CSV, los nombres de usuario y los datos de las cuentas no se envían a este servicio.

La app envía por HTTPS los campos necesarios para cada consulta. Pueden incluir el idioma, la página, el título, el año, el identificador de la película y el país seleccionado. Para descubrir películas incluidas en suscripciones, también envía los identificadores de las plataformas seleccionadas y el límite de duración. No usa la posición GPS. El teléfono guarda las preferencias de país y plataformas por perfil, separadas de la biblioteca de Drive.

Las versiones anteriores pueden seguir pidiendo una ficha sin país. Con país, el Worker pide [disponibilidad](https://developer.themoviedb.org/reference/movie-watch-providers) junto con la ficha y devuelve únicamente el país solicitado. El selector usa la [lista regional de proveedores](https://developer.themoviedb.org/reference/watch-providers-movie-list). La [búsqueda por suscripción](https://developer.themoviedb.org/reference/discover-movie) admite hasta 16 plataformas alternativas. Se comprueba la inclusión de cada candidata por ID y modalidad. Si faltan datos, la ficha continúa disponible y el filtro de suscripciones excluye el título. Las ofertas solo se reutilizan en memoria durante la pantalla de recomendaciones, como máximo 15 minutos. Datos de JustWatch vía TMDB.

Cloudflare recibe la IP para gestionar la conexión y limitar peticiones. El código del servicio no registra búsquedas ni guarda respuestas y tiene la observabilidad desactivada. Los límites son 60 solicitudes por minuto por IP y 150 por 10 segundos por ubicación. Son aproximados y no garantizan un tope global. Un tercero podría usar la URL pública y consumir cuota.

## Gestionar el secreto

1. En [TMDB](https://www.themoviedb.org/settings/api), elige el token de lectura de la aplicación. También se admite la clave v3. El token largo viaja a TMDB en una cabecera y evita poner la clave en la URL de la petición al proveedor.
2. En Cloudflare, abre **Workers & Pages → luma-cine-catalogo → Settings → Variables and Secrets**. En producción, crea o actualiza `TMDB_CREDENTIAL` de tipo **Secret** y despliega. Nunca lo copies al APK, a GitHub ni al chat.
3. Comprueba que la búsqueda devuelve la película correcta. Un estado 503 indica que falta la credencial o su formato es incompatible. Un 502 puede indicar un rechazo de TMDB. Un 429 indica que hay que esperar. Los errores de conexión anteriores a HTTP pueden deberse a la red o al certificado.

```sh
curl -sS -H 'Content-Type: application/json' -d '{"action":"search","title":"Arrival","year":2016,"page":1,"language":"es-ES"}' https://luma-cine-catalogo.moviefilms.workers.dev/movies
```

Revisa [Secretos de Workers](https://developers.cloudflare.com/workers/configuration/secrets/) y [límites de frecuencia](https://developers.cloudflare.com/workers/runtime-apis/bindings/rate-limit/). Para actualizar el catálogo se despliega solo el contenido de `catalog/public` con Wrangler. Conserva la configuración de producción. El archivo de pruebas no se importa en el Worker.

## Biblioteca de Google sin clave de TMDB

Usa **Mi biblioteca → Continuar con Google** para guardar el historial, las listas, los favoritos y las notas en el espacio privado de la app en Drive. Para cambiar de teléfono, elige la misma cuenta una vez completada la sincronización. La [guía de MOVIE FILMS](../docs/Google-Drive.md) explica el acceso en pruebas y la migración desde CSV o desde el perfil anterior.

## Perfil anterior de TMDB

- **Empezar de cero.** Conecta tu cuenta, continúa la configuración y marca «Ya la vi» solo en las películas que hayas visto. Puedes guardar otras en Watchlist para después. Abrir una ficha o ver un tráiler no registra una vista.
- **Traer un historial.** En la pantalla de cuenta conectada o en **Perfil → Importar historial**, elige un CSV descomprimido. Usa los archivos de [Letterboxd](https://letterboxd.com/user/exportdata/) o las exportaciones de [IMDb](https://help.imdb.com/article/imdb/featured-content/ratings-faq/G67Y87TFYYP6TWAV). Selecciona el destino correcto. Los CSV de vistas y pendientes de Letterboxd pueden compartir columnas. La vista previa muestra el destino elegido, un recuento y hasta cinco filas antes de cambiar datos.
- **Qué se guarda.** Se respeta el identificador de IMDb. Para películas sin identificador se comprueba el título local u original y el año y se omiten las coincidencias ambiguas. Una nota de Letterboxd de 4,5 sobre 5 se convierte en 9 sobre 10. Una nota de IMDb de 8 se conserva en 8. Solo la columna `Watched Date` proporciona fechas de visionado para el diario. Importar vistas puede actualizar notas y retirar pendientes. Revisa la vista previa y haz una copia si quieres conservar el estado anterior. Si sales durante la importación, las operaciones ya completadas se mantienen.
- **Límite actual.** La importación usa una cuenta vinculada y el acceso personal a TMDB. Los archivos no se suben al servicio público. Se consultan películas individuales en TMDB. No hay importación automática desde servicios de streaming ni sincronización en segundo plano de los archivos.

## Cambiar de teléfono si utilizas la copia manual anterior

1. En el teléfono anterior, abre **Perfil → Tus datos**. Guarda una copia ahora en tu Drive privado o configura la copia semanal y comprueba que se completó. Si el dispositivo ya no está disponible, necesitarás una copia previa para recuperar el diario.
2. En el teléfono nuevo, conecta la misma cuenta de TMDB y espera la sincronización de las listas, notas y favoritos. El acceso personal a TMDB sigue siendo independiente del catálogo gratuito de consulta.
3. Pulsa **Copia de seguridad o cambio de teléfono → Restaurar una copia** y elige el archivo desde la cuenta de Drive donde se guardó. Comprueba el número de entradas y confirma. Los datos presentes en el archivo reemplazan los correspondientes en el teléfono. No es una fusión.
4. Comprueba el diario y vuelve a configurar la copia semanal en el dispositivo nuevo. Evita escribir desde dos teléfonos sobre el mismo archivo. La recuperación del diario no es automática al iniciar sesión.

Las copias nuevas incorporan el identificador de cuenta para detectar confusiones. Se avisa si un archivo antiguo no incluye ese dato. Esta comprobación no garantiza la autenticidad de un archivo modificado. Guarda el JSON en una carpeta privada y restaura solo archivos propios. No se cifran desde Luma Cine. Las credenciales y sesiones quedan fuera.

## Pruebas locales y cuentas

La sincronización dentro de la app utiliza otra configuración. El servicio privado de desarrollo permite autorizar una cuenta de TMDB, añadir a Watchlist y hacer otras operaciones personales. No lo publiques como catálogo. Sin este servicio privado, el usuario puede guardar desde la web de TMDB o configurar su acceso personal para sincronizar en la app. La cuenta del responsable del catálogo nunca se comparte entre usuarios.

Usa Node.js 22 o posterior. El servicio utiliza únicamente módulos incluidos en Node. Las pruebas no consumen cuota ni requieren una clave.

```sh
node --test catalog/server.test.mjs catalog/public/worker.test.mjs
```

Para las consultas reales, el responsable de Luma Cine solicita una credencial de aplicación en [TMDB](https://www.themoviedb.org/settings/api). Inyecta el **API Read Access Token** en la variable de entorno `TMDB_READ_TOKEN` del proceso de Node desde un gestor de secretos. Evita escribirlo en el proyecto, los argumentos, el historial del terminal o las variables de compilación de Android. El token de lectura sirve para autenticar las operaciones de la API v3.

```sh
node catalog/server.mjs
```

El proceso escucha en el equipo local, en `127.0.0.1:8787`. Para una prueba controlada con un teléfono de desarrollo autorizado y conectado por USB, usa una segunda terminal en el proyecto.

```sh
adb reverse tcp:8787 tcp:8787
LUMA_LOCAL_CATALOG=1 gradle :app:assembleDebug
```

Usa únicamente un dispositivo y un ordenador de confianza. Esta configuración temporal de desarrollo utiliza la interfaz local del teléfono. Para terminar, detén el proceso y ejecuta `adb reverse --remove tcp:8787`. No distribuyas la variante de desarrollo. El APK de prueba compartido se mantiene independiente del ordenador.

## Servicio privado de cuentas

La compilación normal acepta solo el origen HTTPS público del servicio en `LUMA_CATALOG_ORIGIN`, sin ruta, claves ni barra final. GitHub Actions puede tomarlo de una variable de repositorio del mismo nombre. Si falta, las acciones de cuenta requieren credenciales personales. La aplicación nunca recibe el token del servicio. Una configuración privada anterior sigue utilizando su propia clave y sesión.

El servicio reenvía un conjunto limitado de operaciones a TMDB. Las búsquedas y sesiones viajan dentro del cuerpo de la solicitud. No guarda credenciales de usuario ni respuestas en disco. No registres cuerpos ni cabeceras de autenticación. Hay límites básicos de tamaño, concurrencia y frecuencia por proceso. Antes de abrirlo al público se necesita HTTPS, límites por cliente, protección de cuota, control de acceso operativo y una revisión de las condiciones para el uso previsto. Este servicio de cuentas se mantiene local.

El uso gratuito está previsto para proyectos no comerciales con atribución. Para explotación comercial hay que revisar la licencia con TMDB. La app mantiene la atribución en los créditos. Consulta [autenticación de la aplicación](https://developer.themoviedb.org/docs/authentication-application), [sesiones de usuario](https://developer.themoviedb.org/reference/authentication-how-do-i-generate-a-session-id), [atribución y licencias](https://developer.themoviedb.org/docs/faq), [límites](https://developer.themoviedb.org/docs/rate-limiting) y [condiciones de uso](https://www.themoviedb.org/api-terms-of-use).
