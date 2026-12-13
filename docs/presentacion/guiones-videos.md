# Guiones de los 4 videos del Entregable 4

Entregable 4 de Desarrollo de Sistemas Móviles (UNMSM, 2026-II). El enunciado pide cuatro videos:

1. Comentar el **resumen ejecutivo** (.doc): para qué sirve Cívika a la comunidad.
2. Explicar la **funcionalidad por pantallas** y su interacción, con controles complejos (en Compose: `LazyColumn`,
   mapa con agrupación, cámara y widget).
3. Explicar la **configuración de las librerías**, cómo funcionan, las **dificultades** (instalación, versiones) y
   cómo se superaron.
4. Explicar el **código** (clases, métodos, XML, librerías) de forma simple y clara.

La columna «Qué se dice» trae ideas en frases cortas. No hay que leerlas palabra por palabra: dilas con tus palabras.
Para la demo en vivo del 13 de diciembre está el [guion de la demo](guion-demo.md); este documento es solo para los
videos.

## Quién narra cada video

Los cinco integrantes participan. La propuesta sigue los roles del [plan de desarrollo](../plan-desarrollo.md#2-roles),
pero **la elección es libre**: cámbienla como prefieran y anoten aquí el nombre final.

| Video | Tema | Propuesta según el rol | Narrador final |
|---|---|---|---|
| 1 | Resumen ejecutivo | Emily (UI/UX y experiencia del ciudadano) | |
| 2 | Pantallas e interacción | Valeria (flujo de reporte y cámara) y Keyla (mapa e incidentes): una mitad cada una | |
| 3 | Librerías y dificultades | Alex (panel web y notificaciones) | |
| 4 | Código | Pieers (tech lead) | |

Si prefieren un video por persona exacto, la quinta persona puede tomar la parte del panel web del video 2
(minutos 5:00 a 6:30) o hacer la edición final y la subida al classroom.

## Cómo grabar

### El celular, con scrcpy

Conecta el celular **por cable USB** (el modo avión del video 2 corta el Wi-Fi y mataría una conexión inalámbrica).
Comprueba que se ve con `adb devices`.

```bash
# Graba el celular a 1080 de alto como máximo (Ctrl+C para terminar)
scrcpy --record video.mp4 --max-size 1080

# Recomendado para el video 2: toques visibles y pantalla siempre encendida
scrcpy --record video.mp4 --max-size 1080 --show-touches --stay-awake
```

- scrcpy guarda solo la imagen del celular. La voz se graba con OBS (abajo) o se agrega al editar.
- Si quieres verte a ti y al celular a la vez, deja la ventana de scrcpy abierta **sin** `--record` y captúrala con
  OBS como «Captura de ventana».

### La pantalla y la voz, con OBS Studio

1. **Ajustes → Vídeo:** resolución base y de salida 1920x1080, 30 FPS.
2. **Ajustes → Salida → Grabación:** formato `mp4` (o `mkv` y luego «Archivo → Remux a mp4»), calidad «Alta».
3. **Fuentes:** «Captura de pantalla» o «Captura de ventana» (el IDE, el navegador o la ventana de scrcpy) y
   «Captura de entrada de audio» con tu micrófono.
4. **Mezclador de audio:** habla normal y revisa que la barra quede en amarillo, sin llegar al rojo. Agrega el filtro
   «Supresión de ruido» al micrófono.
5. Graba 10 segundos de prueba y escúchalos antes de grabar el video completo.

### Consejos

- **1080p.** En el IDE (Android Studio o VS Code) sube la fuente del editor a 18–20 pt y usa el modo de presentación
  o cierra los paneles laterales: el código tiene que leerse en un celular.
- **Voz clara:** micrófono cerca, sala sin eco, sin música de fondo. Habla un poco más lento de lo normal.
- **Cierra las notificaciones** de la laptop (Windows: «No molestar») y del celular («No molestar» con excepción de
  Cívika, porque en el video 2 sí debe llegar el push). Cierra el correo, WhatsApp y las pestañas personales.
- **Nunca muestres secretos:** no abras `local.properties`, `keystore.properties`, `.env*` ni `google-services.json`,
  ni la página de claves de Google Cloud o de Supabase. Las contraseñas de las cuentas de demo se escriben fuera de
  cámara.
- Celular al 100 % de batería, brillo alto, modo oscuro o claro (el mismo en todos los videos).
- Si te equivocas, haz una pausa de 2 segundos y repite la frase: luego se corta al editar.
- Mantén cada video entre 5 y 8 minutos. Mejor corto y claro que largo.

---

## Video 1. Resumen ejecutivo: para qué sirve Cívika a la comunidad

- **Duración objetivo:** 5 a 6 minutos.
- **Narra:** ver la tabla de arriba.
- **Abre antes de grabar:** el Word `Resumen_Ejecutivo_Civika_Grupo10.docx` (carpeta `Civika-Entregable-4` de los
  Documentos de Pieers) y el celular con la app en la pantalla Inicio, en scrcpy.
- **Fuentes del contenido:** el propio resumen ejecutivo, [arquitectura.md](../arquitectura.md) §1 y §5 y la spec
  [#45](https://github.com/pieersx/app-civika/issues/45).

| Tiempo | Qué se muestra en pantalla | Qué se dice |
|---|---|---|
| 0:00–0:30 | Carátula del resumen ejecutivo | «Hola, somos el Grupo 10. Les presentamos Cívika, una app para reportar problemas de la ciudad». Nombra a los cinco integrantes. |
| 0:30–1:30 | Sección 1, «El problema» | «En la Ciudad Universitaria vemos veredas rotas, baches, basura y rampas bloqueadas». «Hoy no hay un canal simple para avisar». «No sabes a quién le toca ni si alguien lo arregló». «Y si 30 personas se quejan del mismo bache, llegan 30 quejas sueltas». |
| 1:30–2:15 | Sección 2, «La solución», y luego el celular en Inicio | «Cívika permite reportar en menos de un minuto: foto, ubicación y categoría». «El sistema detecta si ya lo reportaron, lo asigna a la entidad y te avisa cada cambio». |
| 2:15–3:30 | Sección 3, «A quién beneficia» | «Gana la comunidad universitaria y los vecinos: un solo canal y seguimiento de su caso». «Gana la entidad: recibe 1 incidente con 30 apoyos, no 30 quejas». «Gana la transparencia: cualquiera ve cuántos problemas se resolvieron y en cuántos días». «Y la accesibilidad: hay una categoría para rampas y escaleras bloqueadas». |
| 3:30–4:20 | Sección 4, «Cómo funciona», con los 3 actores | «Hay tres actores. El ciudadano usa la app. La entidad atiende desde un panel web. El moderador solo revisa las excepciones». «Cuando algo se marca resuelto, la app pregunta: ¿sigue arreglado? Si tres dicen que no, se reabre». |
| 4:20–5:10 | Sección 5, «Qué lo hace diferente» | «Es nativo del celular: cámara, una sugerencia de categoría con inteligencia artificial dentro del teléfono, mapa, avisos push y un widget». «Funciona sin señal: el reporte espera y se envía solo». «Respeta la privacidad: la foto no se envía a terceros para clasificarla». |
| 5:10–5:40 | Secciones 7 y 8, «Resultados» y «Siguientes pasos» | «La app, el panel y el backend están terminados y probados con pruebas automáticas». «El siguiente paso es probarla con usuarios reales y llevarla a un distrito completo». |
| 5:40–6:00 | Celular en Inicio | «Cívika: tu reporte sí llega y sí ves qué pasó con él. Gracias». |

---

## Video 2. Funcionalidad: pantallas e interacción

- **Duración objetivo:** 7 a 8 minutos.
- **Narra:** ver la tabla de arriba (propuesta: Valeria de 0:00 a 3:40 y Keyla de 3:40 al final).
- **Prepara antes de grabar:** app instalada (versión `v1.0.0`) con la sesión del **Ciudadano demo** abierta, ubicación
  con precisión alta, widget de Cívika ya colocado en la pantalla de inicio, una foto impresa de una vereda rota o
  basura real, el panel web abierto en el navegador con la **Entidad demo** (segundo factor ya ingresado) y un
  incidente `DEMO-…` abierto para el duplicado (ver [guion-demo.md](guion-demo.md#paso-3-detección-de-duplicado-50-s)).
- **Controles «complejos» que deben verse y nombrarse:** `LazyColumn` y `LazyRow` (equivalentes en Compose al
  `RecyclerView`), el mapa de Google con agrupación de marcadores (`Clustering`), la cámara con CameraX, el chip de
  ML Kit, el trabajo en segundo plano con WorkManager y el widget con Glance.

| Tiempo | Qué se muestra en pantalla | Qué se dice |
|---|---|---|
| 0:00–0:20 | scrcpy: Inicio | «Ahora vamos a recorrer la app pantalla por pantalla». |
| 0:20–1:20 | **Inicio**: bajar despacio por «Tu reporte en curso» y «Cerca de ti»; tocar los chips de categoría | «Esta lista es un `LazyColumn`, el equivalente de RecyclerView en Jetpack Compose: solo dibuja lo que se ve, así que aguanta cientos de incidentes». «Los chips de arriba son un `LazyRow` horizontal y filtran por categoría». «Cada estado tiene forma, color y texto, nunca solo color». |
| 1:20–2:00 | Tocar un incidente: **Detalle** con fotos, historial y «Apoyar» | «El detalle muestra las fotos en otra lista horizontal, la entidad asignada y el historial de estados». «Con Apoyar digo: yo también lo vi». |
| 2:00–3:10 | «Reportar» → **Paso 1, Foto**: tomar la foto con la cámara. **Paso 2, Ubicación**: mover el punto. **Paso 3, Categoría**: aparece el chip con el porcentaje, tocarlo, escribir la descripción | «La cámara es CameraX, dentro de la app». «La ubicación sale del GPS y se puede ajustar en el mapa». «Este chip lo propone ML Kit dentro del celular, sin internet. Solo aparece si está seguro al 60 % o más, y yo decido». |
| 3:10–3:40 | **Paso 4, Duplicados** y **Paso 5, Enviado** con el código `CVK-…` | «Antes de enviar, la app busca incidentes iguales cerca. Si no hay, se envía y recibo un código». |
| 3:40–4:30 | Nuevo reporte en el punto del `DEMO-…`: la app pregunta «¿Es el mismo problema?» → «Sí, es el mismo» | «Si ya existe un problema igual a pocos metros, la app me ofrece apoyarlo. Así la entidad recibe un solo incidente con muchos apoyos». |
| 4:30–5:00 | **Mapa**: alejar para ver los grupos con número; acercar hasta que se separen; tocar un marcador | «Este es Google Maps con agrupación: de lejos los marcadores se juntan en grupos con un número, y al acercarte se separan». «Tocar un marcador abre su detalle». |
| 5:00–6:00 | Navegador: **panel web**. Lista de incidentes → abrir el del paso 3 → cambiar a «En atención» con un comentario público | «La entidad trabaja en este panel web. Ve sus incidentes ordenados por prioridad y cambia el estado». «Los cambios permitidos los valida el servidor, no el botón». |
| 6:00–6:30 | scrcpy: llega el **push** «Estado de reportes»; tocarlo abre el detalle | «Al instante me llega el aviso al celular. Si el push fallara, la notificación igual queda en la bandeja de la app». |
| 6:30–7:10 | Activar **modo avión**: Inicio dice «Sin conexión · datos de hace X min». Crear un reporte: queda pendiente en «Mis reportes». Quitar el modo avión: pasa a enviado | «Sin señal, la app muestra la última lista guardada». «El reporte se guarda en el celular con Room y WorkManager lo envía solo cuando vuelve la red». |
| 7:10–7:40 | Inicio → **Transparencia** | «Sin cuenta, cualquiera ve por zona cuántos incidentes se recibieron y resolvieron, en cuántos días y cuántos dentro del plazo». |
| 7:40–8:00 | Pantalla de inicio del celular: el **widget**; tocar «Reportar» abre la cámara | «Y este es el widget hecho con Glance: muestra el estado de mi último reporte y con un toque abre la cámara». |

---

## Video 3. Librerías: configuración, funcionamiento y dificultades

- **Duración objetivo:** 7 a 8 minutos.
- **Narra:** ver la tabla de arriba.
- **Abre antes de grabar** (en el IDE, con letra grande):
  - [`gradle/libs.versions.toml`](../../gradle/libs.versions.toml): el catálogo con todas las versiones fijas.
  - [`shared/build.gradle.kts`](../../shared/build.gradle.kts) y [`androidApp/build.gradle.kts`](../../androidApp/build.gradle.kts).
  - [`webPanel/package.json`](../../webPanel/package.json).
  - [`docs/arquitectura.md`](../arquitectura.md) §12 (ADR) y, en la terminal, `git log --oneline`.
- **Regla del proyecto que conviene contar:** antes de añadir o subir una librería se revisa su documentación vigente
  con context7 y la versión se fija en el catálogo (ver `CLAUDE.md`). Dependabot propone las subidas de versión.

| Tiempo | Qué se muestra en pantalla | Qué se dice |
|---|---|---|
| 0:00–0:30 | Diagrama de arquitectura ([`docs/img/v2/arquitectura.svg`](../img/v2/arquitectura.svg)) | «En este video contamos qué librerías usamos, cómo se configuran y qué problemas tuvimos». |
| 0:30–1:40 | `libs.versions.toml`, sección `[versions]` | «Todas las versiones viven en un solo archivo, el catálogo de versiones de Gradle». «Kotlin 2.4.21, AGP 9.5.3, Compose Multiplatform 1.12.2, Koin 4.2.2, supabase-kt 3.8.0 sobre Ktor 3.5.1». «Para Android: Room, WorkManager, CameraX, Maps Compose, ML Kit y Glance». «Koin y Supabase usan un BOM: una sola versión para toda la familia». |
| 1:40–2:40 | `shared/build.gradle.kts`: el bloque `kotlin { android { … } jvm() }` | «El módulo `shared` es Kotlin Multiplatform: tiene el dominio y el acceso a datos sin nada de Android». «**Dificultad 1: AGP 9.** El plugin de Android 9 cambió la forma de configurar KMP: ya no se usa `androidTarget()`, sino el plugin Android-KMP (`com.android.kotlin.multiplatform.library`). Y en la app ya no hace falta el plugin `kotlin-android`, porque AGP 9 trae Kotlin integrado». «Lo resolvimos revisando la documentación vigente antes de tocar Gradle; las subidas de AGP llegaron por Dependabot (commits `595e93a` y `0ef8111`)». |
| 2:40–3:40 | `arquitectura.md`: ADR-9 y ADR-17; luego `webPanel/package.json` | «**Dificultad 2: el panel web.** Al principio lo hicimos en Compose para web sobre Wasm (ADR-9)». «Pero estaba en Beta y dibuja todo en un `<canvas>`: sin HTML real no hay lectores de pantalla, ni búsqueda, ni pruebas por selectores, y el `.wasm` pesaba varios MB». «Lo pasamos a React + Vite + TypeScript con supabase-js (ADR-17, commit `dc7c75d`)». «Las reglas no se duplican: las hace cumplir el servidor». «Después cambiamos npm por pnpm (`6e1df08`) y hubo que corregir el lockfile en Vercel (`98a2c99`)». |
| 3:40–4:50 | ADR-3 y ADR-22; `androidApp/build.gradle.kts`, línea de la clave de Maps | «**Dificultad 3: el mapa.** Empezamos con MapLibre y teselas gratis de OpenFreeMap (ADR-3)». «MapLibre trae un motor nativo pesado: para achicar el APK filtramos arquitecturas (`16b8653`)». «Luego pasamos a Google Maps con Maps Compose y agrupación (ADR-22, commit `ad6e95a`)». «Lo difícil fue la clave: necesita facturación, así que la restringimos por paquete y huella SHA-1 en Android, y por dominio con tope de 300 cargas al día en el panel». «La clave nunca está en el repo: se lee de un archivo local o de una variable del CI, y sin clave la app no se cae, solo avisa». |
| 4:50–5:50 | ADR-7 y ADR-20; [`supabase/functions/notificar/index.ts`](../../supabase/functions/notificar/index.ts) arriba | «**Dificultad 4: las notificaciones push.** FCM usa ahora la API HTTP v1, que pide firmar un token de Google con la cuenta de servicio». «Primero la Edge Function guardaba la notificación; si FCM fallaba, el usuario se quedaba sin aviso (ADR-7)». «Lo cambiamos: la base de datos escribe la bandeja con un trigger y llama a la función con `pg_net`; la URL y el secreto se guardan en Vault (ADR-20)». «Además corregimos casos reales con el token del celular: `eb02142` y `e2a59c2`». |
| 5:50–6:50 | ADR-15 y, en `libs.versions.toml`, el comentario sobre `androidx-test-espresso` | «**Dificultad 5: las pruebas de interfaz.** Primero usábamos un emulador en GitHub Actions, pero era lento y fallaba de forma intermitente». «Las pasamos a Robolectric: corren en la JVM, sin emulador, en segundos (ADR-15, commits `d5c865e` y `84d3657`)». «Un detalle: Compose UI Test traía espresso 3.5, que no sabe tocar la pantalla en las versiones nuevas de Robolectric; lo fijamos en 3.7.0». «Y en los tests de ViewModel había que instalar el hilo principal de prueba antes de crearlos (`8698f87`)». |
| 6:50–7:30 | ADR-24 y ADR-14 | «**Dificultad 6: Room y Supabase.** Cada cambio de las tablas de Room sube la versión con su migración, nunca borrando la base, porque se perdería la cola de reportes (`a542d0e` y `8269295`)». «Y el plan gratis de Supabase pausa el proyecto tras 7 días sin uso: una GitHub Action semanal lo mantiene activo (ADR-14)». |
| 7:30–8:00 | Terminal con `git log --oneline` | «En resumen: cada problema quedó escrito como una decisión (ADR) y resuelto en un commit. Así cualquiera del equipo entiende por qué el proyecto es como es». |

---

## Video 4. El código, explicado simple

- **Duración objetivo:** 7 a 8 minutos.
- **Narra:** ver la tabla de arriba.
- **Idea guía:** seguir un dato desde la pantalla hasta la base de datos y de vuelta al celular. Pantalla →
  ViewModel → repositorio → RPC en SQL → trigger → Edge Function → push.
- **Archivos a abrir, en este orden** (todos existen en `main`; los números de línea son aproximados):

| # | Archivo | Qué mostrar |
|---|---|---|
| 1 | [`androidApp/src/main/kotlin/pe/civika/app/feature/home/HomeScreen.kt`](../../androidApp/src/main/kotlin/pe/civika/app/feature/home/HomeScreen.kt) | `koinViewModel()` (línea ~81), `collectAsStateWithLifecycle()` (~83), `LazyColumn` (~120) e `item {}`, `LazyRow` con `items(…, key = { it.id })` (~156) |
| 2 | [`androidApp/src/main/kotlin/pe/civika/app/feature/home/HomeViewModel.kt`](../../androidApp/src/main/kotlin/pe/civika/app/feature/home/HomeViewModel.kt) | `sealed interface HomeUiState` (Cargando, Error, Listo), el constructor (~70) que recibe **interfaces**, el `MutableStateFlow`, `elegirCategoria` (~116), `refrescar` (~121) y `alVolverLaRed()` (~102) |
| 3 | [`shared/src/commonMain/kotlin/pe/civika/shared/data/Repositorios.kt`](../../shared/src/commonMain/kotlin/pe/civika/shared/data/Repositorios.kt), [`SupabaseIncidenteRepository.kt`](../../shared/src/commonMain/kotlin/pe/civika/shared/data/SupabaseIncidenteRepository.kt) y [`Fakes.kt`](../../shared/src/commonMain/kotlin/pe/civika/shared/data/Fakes.kt) | `interface IncidenteRepository` (~49), la implementación real `listar()` (~39) y `FakeIncidenteRepository` (~198) |
| 4 | [`shared/src/commonMain/kotlin/pe/civika/shared/di/SharedModule.kt`](../../shared/src/commonMain/kotlin/pe/civika/shared/di/SharedModule.kt) y [`androidApp/src/main/kotlin/pe/civika/app/di/AppModule.kt`](../../androidApp/src/main/kotlin/pe/civika/app/di/AppModule.kt) | Koin elige Supabase o los `Fake…` (~54 y ~66); `viewModelOf(::HomeViewModel)` (~66 de AppModule) |
| 5 | [`shared/src/commonMain/kotlin/pe/civika/shared/domain/TransicionesEstado.kt`](../../shared/src/commonMain/kotlin/pe/civika/shared/domain/TransicionesEstado.kt) y [`shared/src/commonTest/kotlin/pe/civika/shared/domain/TransicionesEstadoTest.kt`](../../shared/src/commonTest/kotlin/pe/civika/shared/domain/TransicionesEstadoTest.kt) | El mapa `permitidas`, `permitida()` y `siguientes()`; dos tests con `assertTrue`/`assertFalse` |
| 6 | [`supabase/migrations/20261130090100_sugerencia_en_crear_reporte.sql`](../../supabase/migrations/20261130090100_sugerencia_en_crear_reporte.sql) | La firma de `crear_reporte` (~12), `security definer` y `set search_path = ''` (~31), el bloqueo por `cliente_id` (~66), `ST_Covers` (~127), `reglas_ruteo` (~135) y el `revoke … from public, anon` (~198) |
| 7 | [`supabase/migrations/20261113090400_push_notificaciones.sql`](../../supabase/migrations/20261113090400_push_notificaciones.sql) y [`supabase/functions/notificar/index.ts`](../../supabase/functions/notificar/index.ts) | El trigger que lee Vault y llama con `net.http_post` (~20–62); en la función: `manejar` (~125), `obtenerTokenGoogle` (~84) y el `fetch` a FCM v1 (~171) |
| 8 | [`androidApp/src/main/AndroidManifest.xml`](../../androidApp/src/main/AndroidManifest.xml) y [`androidApp/src/main/res/xml/widget_civika_info.xml`](../../androidApp/src/main/res/xml/widget_civika_info.xml) | El XML: el `receiver` del widget (~52), la clave de Maps como `meta-data` (~64) y `updatePeriodMillis="1800000"` (30 min) |

| Tiempo | Qué se muestra en pantalla | Qué se dice |
|---|---|---|
| 0:00–0:30 | Árbol del proyecto en el IDE: `shared/`, `androidApp/`, `webPanel/`, `supabase/` | «El proyecto tiene cuatro partes: `shared` con las reglas, `androidApp` con las pantallas, `webPanel` con el panel y `supabase` con la base de datos». «Vamos a seguir un dato de la pantalla a la base y de vuelta». |
| 0:30–1:40 | Archivo 1, `HomeScreen.kt` | «Esta es la pantalla Inicio, escrita en Jetpack Compose: en vez de XML, la interfaz son funciones de Kotlin». «`koinViewModel()` nos da el ViewModel y `collectAsStateWithLifecycle()` redibuja la pantalla cuando cambia el estado». «Aquí está el `LazyColumn`: es nuestro RecyclerView. Cada `item {}` es una fila y solo se dibuja lo visible». «Adentro, un `LazyRow` con los chips; la `key` evita redibujar filas que no cambiaron». |
| 1:40–2:50 | Archivo 2, `HomeViewModel.kt` | «El ViewModel guarda el estado de la pantalla y sobrevive a la rotación». «El estado es una `sealed interface` con tres casos: Cargando, Error y Listo. La pantalla dibuja uno de los tres, nunca un estado a medias». «Fíjense en el constructor: recibe **interfaces**, no clases concretas. Por eso podemos probarlo sin internet». «`refrescar()` vuelve a cargar, y `alVolverLaRed()` recarga solo cuando regresa la señal». |
| 2:50–3:50 | Archivo 3: la interfaz, la implementación real y el Fake | «`IncidenteRepository` dice *qué* se puede hacer: listar, ver el detalle, apoyar». «`SupabaseIncidenteRepository` dice *cómo*: llama a Supabase con supabase-kt». «Y `FakeIncidenteRepository` hace lo mismo con datos de ejemplo en memoria. Lo usamos en las pruebas y en el modo demostración». |
| 3:50–4:20 | Archivo 4, los módulos de Koin | «Koin es la inyección de dependencias: decide qué implementación recibe cada ViewModel. Si no hay URL de Supabase, la app arranca con los Fake». |
| 4:20–5:10 | Archivo 5, `TransicionesEstado.kt` y su test; en la terminal, `./gradlew :shared:jvmTest` | «Las reglas de negocio viven en `shared`, sin nada de Android. Esta tabla dice qué cambios de estado se permiten y quién puede hacerlos: por ejemplo, solo la entidad pasa de Derivado a En atención». «Y este es su test: comprueba que un moderador sí puede rechazar y una entidad no». «Escribimos primero el test y luego el código». |
| 5:10–6:20 | Archivo 6, la migración con `crear_reporte` | «Este es el corazón del backend: una función de PostgreSQL que se llama desde la app». «Es `security definer` con `search_path` vacío, y se le quita el permiso a los anónimos: solo un usuario con sesión la ejecuta». «Si el celular reintenta el mismo envío, busca el `cliente_id` y devuelve el mismo incidente: nunca se duplica». «Con `ST_Covers` de PostGIS ve en qué zona cae el punto, y con `reglas_ruteo` elige la entidad. Con regla, el incidente nace Derivado; sin regla, va a revisión». |
| 6:20–7:20 | Archivo 7: el trigger y la Edge Function | «Cuando se guarda una notificación, este trigger lee la URL y el secreto desde Vault y llama a la Edge Function con `pg_net`». «La función, en TypeScript con Deno, verifica el secreto, busca los tokens del usuario, pide un token a Google y envía el push por FCM v1». «Si algo falla, el cambio de estado ya quedó guardado: el push nunca lo bloquea». |
| 7:20–7:50 | Archivo 8, los XML | «Y sí hay XML: el manifiesto declara el widget y la clave de Maps, y este XML define el tamaño del widget y que se actualice cada 30 minutos, el mínimo del sistema». |
| 7:50–8:00 | Terminal con los tests en verde | «Todo esto lo prueban más de 300 pruebas automáticas que corren en cada cambio. Gracias». |

> **Números para citar sin inventar** (contados en `main` el 2026-12-12): 146 pruebas `@Test` en `shared`, 173 en
> `androidApp` (incluidos 8 flujos E2E con Robolectric), 10 suites pgTAP, 86 casos Vitest en el panel, 5 pruebas Deno
> de `notificar`, 15 migraciones SQL, 25 ADR y 36 PR fusionados.
