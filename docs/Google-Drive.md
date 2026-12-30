# MOVIE FILMS · Google y cambio de teléfono

## Estado de la integración

MOVIE FILMS usa Drive API y clientes OAuth de Android. El acceso de Google está en modo de prueba para cuentas autorizadas. Antes de abrir el acceso a terceros se debe publicar el aviso de privacidad con un contacto de soporte y completar los requisitos de Google para producción.

Para actualizar una instalación de Luma Cine, instala el APK firmado sobre la app existente. Mantén la sesión anterior abierta. La biblioteca de Google se abre en **Mi biblioteca**, desde Novedades o desde Perfil. Si ya usabas el perfil de TMDB, puedes copiarlo una vez desde **Mi biblioteca → Opciones → Traer mi biblioteca de este teléfono**. La pestaña seleccionada muestra el número de registros. En Historial se cuentan las fechas de visualización, incluidas las repeticiones que viste en días distintos. Las acciones posteriores de la biblioteca antigua de TMDB se gestionan por separado. Para que un cambio viaje a otro teléfono, guárdalo en la biblioteca de Google y espera la confirmación de sincronización.

## Referencia para el responsable del proyecto

Los pasos siguientes ya están configurados para esta prueba. Evita crear clientes duplicados.

1. En [Google Cloud](https://console.cloud.google.com/projectcreate) utiliza un único proyecto para MOVIE FILMS. Para la biblioteca basta el [nivel estándar de Drive](https://developers.google.com/workspace/drive/api/guides/quotas), sujeto a cuotas. No hace falta vincular una tarjeta ni elegir el nivel de cuotas ampliadas.
2. Activa [Google Drive API](https://console.cloud.google.com/apis/library/drive.googleapis.com) en el proyecto. En [Google Auth Platform](https://console.cloud.google.com/auth/overview), configura MOVIE FILMS, el contacto del responsable y la audiencia. En pruebas, registra las cuentas que vayan a probar el acceso. Para acceso general hay que completar las condiciones de publicación de Google. Evita cambiar el proyecto después del lanzamiento.
3. En Acceso a datos, usa solo `https://www.googleapis.com/auth/drive.appdata`. Google reserva [una carpeta privada de la aplicación](https://developers.google.com/workspace/drive/api/guides/appdata) dentro de cada cuenta. Esta autorización no permite explorar los archivos personales del resto de Drive.
4. En [Clientes](https://console.cloud.google.com/auth/clients) registra los identificadores OAuth de Android. Cada combinación de paquete y certificado requiere su propio registro. Se han comprobado ambas huellas con apksigner.

| Variante | Paquete | SHA-1 público |
|---|---|---|
| MOVIE FILMS · Prueba | `com.lumacontrol.cine.prueba` | `00:41:EF:F4:C0:E0:31:D0:B6:32:76:81:74:AF:12:CB:99:97:72:51` |
| Aplicación original instalada | `com.lumacontrol.cine` | `34:89:DE:13:79:8C:37:5F:A3:6F:94:0B:3C:10:9A:A3:D4:24:67:28` |

El proceso de Android usa el selector de cuentas del dispositivo y [Google Identity Services](https://developer.android.com/identity/authorization) para autorizar el acceso a la biblioteca. La identidad se verifica a través del ID de la cuenta de Drive antes de sincronizar. No hay servidor de cuentas ni intercambio de una clave personal de TMDB. No se necesita descargar un secreto de cliente OAuth. Si se utiliza Google Play App Signing hay que registrar también la huella del certificado con que Google distribuye el APK.

## Prueba con dos dispositivos

1. Instala la misma variante firmada en ambos. En el primero abre **Mi biblioteca → Continuar con Google**, elige tu cuenta y autoriza el espacio privado de MOVIE FILMS. El catálogo sigue disponible sin cuenta.
2. Guarda una película en Pendientes. En otra elige «Ya la vi» y añade una fecha, una nota, un favorito y una lista. Espera **Sincronizado con Google Drive**.
3. En el segundo teléfono entra con la misma cuenta. Confirma las películas, ambas fechas si registraste dos visualizaciones, la nota y las listas sin usar un selector de archivos. Si el primer teléfono muestra «Sincronización pendiente», ese cambio aún no ha llegado al nuevo.
4. Elimina un pendiente desde un teléfono y añade un favorito desde el otro. Abre otra vez la biblioteca o pulsa **Opciones → Sincronizar ahora**. Deben conservarse ambos cambios. Comprueba también el aislamiento al cerrar sesión y entrar con otra cuenta.
5. Las bibliotecas del sistema anterior requieren una migración inicial. Desde el perfil original conectado abre **Mi biblioteca → Opciones → Traer mi biblioteca de este teléfono**. Revisa la cuenta antes de confirmar. Esta opción toma el diario, listas, valoraciones, favoritos y pendientes disponibles de ese perfil. Para un CSV de Letterboxd o IMDb usa **Importar vistas y notas** o **Importar pendientes**. Las copias JSON antiguas permiten recuperar el diario disponible. Las importaciones por CSV se identifican por IMDb o por título y año y pueden quedar separadas de una película guardada directamente por ID de TMDB.

## Datos y límites

Los datos de biblioteca viven en almacenamiento privado de la app y se sincronizan con Drive. No se copian a Cloudflare las listas ni los CSV. Cada dispositivo escribe su propia versión de la biblioteca. Las ediciones se combinan por película y campo, incluida la fecha de visionado. Para cambios contradictorios prevalece la edición con fecha de modificación más reciente, con desempate estable por dispositivo. Usa fecha y hora automáticas. Dos visualizaciones de la misma película en el mismo día se representan como una.

La biblioteca se recupera al conectar la cuenta y se actualiza al abrirla o modificarla. Android reintenta las escrituras pendientes cuando vuelve la red. Las copias de la app ocupan espacio en el Drive de cada persona. Si se revoca el acceso puede ser necesario autorizarlo otra vez. Si se eliminan los datos de la aplicación de Drive, un dispositivo nuevo no podrá recuperarlos de allí. No borres la instalación anterior hasta verificar el nuevo teléfono. No se trasladan contraseñas, sesiones, claves de TMDB, archivos de vídeo ni todos los ajustes del dispositivo. Cerrar sesión oculta la biblioteca y conserva la copia local privada para la misma cuenta.

## Validación realizada

Pasaron 74 pruebas unitarias de Android, incluidas seis específicas de la biblioteca. La combinación de listas, el diario, las puntuaciones y los fallos de red se probaron con un servicio simulado. En el Motorola se comprobó el acceso real con Google y la grabación de un pendiente de prueba. Una compilación con un espacio de almacenamiento local vacío recuperó ese pendiente al elegir la misma cuenta, sin seleccionar archivos. Al quitar el pendiente en ese espacio y regresar a la compilación normal de prueba se verificó que ya no aparecía. Se usó un teléfono físico. No se migró una biblioteca personal real ni se probó el proceso en un segundo dispositivo físico.

## Uso diario en la versión 3.9

Si también tienes una sesión de TMDB, en **Mi biblioteca → Opciones → Usar Google al iniciar** puedes elegir el catálogo conectado a Google como pantalla inicial. El cambio es opcional. Para volver al inicio personal usa **••• → Abrir perfil de TMDB**. Revisa qué perfil estás utilizando antes de guardar. Las bibliotecas se mantienen separadas.

**Exportar mi biblioteca** crea un archivo JSON personal en la ubicación que elijas. Contiene el historial, las listas, las notas y los cambios registrados, incluidos los descartes de elementos de las listas. Guárdalo en un lugar privado. **Recuperar copia de MOVIE FILMS** y **Traer mi biblioteca de este teléfono** muestran una comparación antes de importar. Ambas mantienen los campos que ya se hayan editado en la biblioteca de destino. Las listas inteligentes se copian como títulos, sin sus reglas.

La fecha junto al estado de sincronización corresponde al último intercambio correcto con Drive. Si hay cambios pendientes, conserva el teléfono hasta comprobar que se hayan sincronizado. El orden de guardado de una importación representa la secuencia disponible en el archivo o en el perfil de origen.
