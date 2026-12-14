# Guiones de los 4 videos del Entregable 4

Entregable 4 de Desarrollo de Sistemas Móviles (UNMSM, 2026-II). El enunciado pide cuatro videos:

1. Comentar el **resumen ejecutivo** (.doc): para qué sirve Cívika a la comunidad.
2. Explicar la **funcionalidad por pantallas** y su interacción, con controles complejos (en Compose: `LazyColumn`,
   mapa con agrupación, cámara y widget).
3. Explicar la **configuración de las librerías**, cómo funcionan, las **dificultades** (instalación, versiones) y
   cómo se superaron.
4. Explicar el **código** (clases, métodos, XML, librerías) de forma simple y clara.

La columna «Qué se dice» trae ideas en frases cortas. No hay que leerlas palabra por palabra: dilas con tus palabras.
Para la demo en vivo está el [guion de la demo](guion-demo.md); este documento es solo para los videos.

Todo se graba con el producto **actual**: la app **v1.3.1** (GitHub Releases), el panel publicado
(https://civika-panel.vercel.app) y producción con los 24 casos de demostración `DEMO-001` a `DEMO-024`.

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
(minutos 4:50 a 6:10) o hacer la edición final y la subida al classroom.

## Cuentas para grabar

Las contraseñas están en `.env.e2e` (fuera de git): se escriben **fuera de cámara**.

| Cuenta | Para qué |
|---|---|
| `ciudadano.demo@civika.test` | La ciudadana que reporta y recibe el push (celular principal). Ya es autora de `DEMO-002`, `005`, `012` y `017`, apoya `003`, `007` y `019`, y tiene 9 notificaciones (3 sin leer) |
| `vecino1.demo@civika.test` | Apoya el reporte para mostrar el duplicado (segundo celular o emulador). Ya apoya `003`, `009` y `017` |
| `unmsm.demo@civika.test` | La entidad UNMSM en el panel, con MFA |
| `moderacion.demo@civika.test` | Moderación en el panel, con MFA. En su cola: `DEMO-002` y `021` en revisión y 2 denuncias |

Esos datos los crea `supabase/demo.sql` (ver su cabecera), ya cargado en producción. **No lo recargues entre una
grabación y otra:** vuelve a crear los casos `DEMO-…` con fechas nuevas, y aborta si hay reportes que no son de
demostración (por ejemplo, el que se hace en el video 2).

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
  ni la página de claves de Google Cloud o de Supabase.
- Celular al 100 % de batería, brillo alto, modo oscuro o claro (el mismo en todos los videos).
- Si te equivocas, haz una pausa de 2 segundos y repite la frase: luego se corta al editar.
- Mantén cada video entre 5 y 8 minutos. Mejor corto y claro que largo.

---

## Video 1. Resumen ejecutivo: para qué sirve Cívika a la comunidad

- **Duración objetivo:** 5 a 6 minutos.
- **Abre antes de grabar:** el Word `Resumen_Ejecutivo_Civika_Grupo10.docx` (carpeta `Civika-Entregable-4` de los
  Documentos de Pieers) y el celular con la app en Inicio, en scrcpy, con la sesión de `ciudadano.demo`.
- **Fuentes del contenido:** el propio resumen ejecutivo, [arquitectura.md](../arquitectura.md) §1, §5 y ADR-26, y
  la spec [#45](https://github.com/pieersx/app-civika/issues/45).

| Tiempo | Pantalla | Qué se dice |
|---|---|---|
| 0:00–0:30 | Carátula del resumen ejecutivo | «Hola, somos el Grupo 10. Les presentamos Cívika, una app para reportar problemas de la ciudad». Nombra a los cinco integrantes. |
| 0:30–1:30 | Sección «El problema» | «En la Ciudad Universitaria vemos veredas rotas, basura, postes apagados y escaleras sin baranda». «No sabes a quién avisar». «Ni si alguien lo arregló». «Y si 30 personas se quejan del mismo bache, llegan 30 quejas sueltas». |
| 1:30–2:20 | Sección «La solución»; luego el celular en Inicio | «Con Cívika reportas en 3 pasos: foto y categoría, lugar, y revisar y enviar». «Antes de enviar ya sabes quién lo va a atender». «Y sigues el caso hasta que se resuelve». |
| 2:20–3:30 | Sección «A quién beneficia»; en el celular, las tarjetas con foto | «Gana la comunidad: un solo canal, en 7 categorías, desde pistas y veredas hasta agua y desagüe». «Gana la entidad: recibe 1 caso con 30 apoyos, no 30 quejas». «Gana la transparencia: cualquiera ve cuántos se resolvieron y en cuántos días». «Y la accesibilidad tiene su propia categoría». |
| 3:30–4:20 | Sección «Cómo funciona», con los 3 actores | «El ciudadano usa la app. La entidad atiende desde un panel web. Moderación solo revisa las excepciones». «Al resolverse, la app pregunta: ¿sigue arreglado? Si tres dicen que no, se reabre». |
| 4:20–5:10 | Sección «Qué lo hace diferente» | «Es nativo: cámara, una sugerencia de categoría con inteligencia artificial dentro del teléfono, mapa, avisos y un widget». «Funciona sin señal: el reporte espera y se envía solo». «¿Robo o peligro? La app te manda al 105: Cívika no es un canal de emergencias». |
| 5:10–5:40 | Secciones «Resultados» y «Siguientes pasos» | «La app, el panel y el backend están publicados y con pruebas automáticas». «Los casos que ven son de demostración, con fotos reales con licencia libre». «Lo siguiente: probar con usuarios reales y entidades de verdad». |
| 5:40–6:00 | Celular en Inicio | «Cívika: tu reporte llega a quien lo resuelve, y ves qué pasó con él. Gracias». |

---

## Video 2. Funcionalidad: pantallas e interacción

- **Duración objetivo:** 7 a 8 minutos.
- **Narra:** propuesta, Valeria de 0:00 a 3:50 y Keyla de 3:50 al final.
- **Prepara antes de grabar:** APK v1.3.1 con la sesión de `ciudadano.demo`, ubicación con precisión alta, el widget
  de Cívika en la pantalla de inicio, una foto impresa (basura, vereda rota o escalera), el segundo celular con
  `vecino1.demo` y el panel abierto con `unmsm.demo` (MFA ya ingresado). El reporte se hace **dentro del campus**, para
  que lo atienda UNMSM.
- **Controles «complejos» que deben verse y nombrarse:** `LazyColumn` y `LazyRow` (el `RecyclerView` de Compose),
  Google Maps con agrupación de marcadores (`Clustering`), la cámara con CameraX, el chip de ML Kit, la cola con Room
  y WorkManager y el widget con Glance.

| Tiempo | Pantalla | Qué se dice |
|---|---|---|
| 0:00–0:20 | scrcpy: Inicio | «Vamos a recorrer la app pantalla por pantalla». |
| 0:20–1:10 | **Inicio**: bajar por «Problemas cerca»; tocar los chips de categoría | «Esta lista es un `LazyColumn`: solo dibuja lo que se ve». «Cada tarjeta tiene la foto, o el ícono de su categoría si no tiene, y dice categoría, quién lo atiende y a cuántos metros está». «Los chips de arriba son un `LazyRow` y filtran». «El estado tiene forma, color y texto: nunca solo color». |
| 1:10–1:30 | Señalar la campana y la tarjeta Transparencia | «Una sola entrada para cada cosa: la campana para los avisos y esta tarjeta para Transparencia». |
| 1:30–2:40 | «Reportar» → **Paso 1, Foto y categoría**: foto con la cámara; aparece el chip; tocarlo | «La cámara es CameraX, dentro de la app». «Este chip lo propone ML Kit en el celular, sin internet, solo si está seguro al 60 % o más». «No se elige solo: lo acepto con un toque o elijo otra de las 7 categorías». «Y abajo: ¿robo o peligro? Llama al 105». |
| 2:40–3:10 | **Paso 2, Lugar y descripción**: mover el mapa, escribir | «El pin sale del GPS y se ajusta arrastrando el mapa. Si cae fuera de la zona piloto, no deja continuar». |
| 3:10–3:50 | **Paso 3, Revisar y enviar**: «Lo atenderá: UNMSM» → «Enviar reporte» → se abre el detalle con «Enviado · CVK-… · Lo atenderá UNMSM»; luego el permiso de notificaciones | «Antes de enviar ya sé a quién le llega». «No hay pantalla de confirmación: voy directo al detalle, con el código». «El permiso de avisos se pide después, para no tapar el mensaje». |
| 3:50–4:20 | **Detalle**: fotos, «Seguimiento» (Reportado → Derivado a UNMSM, «Quedan N días») | «La línea de tiempo dice en qué paso va y cuántos días le quedan del plazo de su categoría». |
| 4:20–4:50 | Segundo celular, `vecino1.demo`: reportar lo mismo en el mismo lugar → paso 3: «¿Ya está reportado?» → «Apoyar ese» | «Si ya hay un problema igual cerca, la app me ofrece apoyarlo. Así la entidad recibe un caso con muchos apoyos». |
| 4:50–5:40 | Navegador: **panel** con `unmsm.demo`. Lista con filtro de categorías → abrir el CVK → historial → «Empezar atención» | «La entidad trabaja en este panel. Ve sus incidentes, su historial y sus apoyos». «Sus acciones son Empezar atención, Marcar como resuelto y Enviar a revisión. Las valida el servidor». |
| 5:40–6:10 | Panel: «Mapa» e «Indicadores» | «El mapa del panel también es Google Maps con agrupación. Indicadores muestra recibidos, resueltos y el plazo». |
| 6:10–6:40 | scrcpy: llega el **push** «Estado de reportes»; tocarlo: el detalle ya dice «En atención» | «Me llega el aviso al celular y la línea de tiempo avanza. Si el push fallara, el aviso queda en la campana». |
| 6:40–7:00 | **Mapa** de la app: alejar para ver los grupos; acercar; tocar un marcador | «Google Maps con agrupación: de lejos los marcadores se juntan con un número; al acercarte se separan». |
| 7:00–7:30 | **Modo avión**: Inicio dice «Sin conexión». Crear un reporte: «Guardado: se enviará al volver la señal». Quitar el modo avión | «Sin señal, la app muestra la última lista guardada. El reporte se guarda con Room y WorkManager lo envía solo». |
| 7:30–7:50 | `DEMO-007`, resuelto y apoyado por Ana: «Resuelto en N días», el mensaje de UNMSM y «¿Sigue arreglado?» | «Cuando se resuelve, quienes lo siguen confirman que sigue arreglado». |
| 7:50–8:00 | Pantalla de inicio: el **widget**; tocar «Reportar» | «Y el widget, hecho con Glance: el estado de mi último reporte y un botón que abre la cámara». |

---

## Video 3. Librerías: configuración, funcionamiento y dificultades

- **Duración objetivo:** 8 a 9 minutos.
- **Abre antes de grabar** (en el IDE, con letra grande):
  - [`gradle/libs.versions.toml`](../../gradle/libs.versions.toml): el catálogo con todas las versiones fijas.
  - [`shared/build.gradle.kts`](../../shared/build.gradle.kts) y [`androidApp/build.gradle.kts`](../../androidApp/build.gradle.kts).
  - [`webPanel/package.json`](../../webPanel/package.json).
  - [`docs/arquitectura.md`](../arquitectura.md) §12 (ADR) y, en la terminal, `git log --oneline`.
- **Regla del proyecto que conviene contar:** antes de añadir o subir una librería se revisa su documentación vigente
  con context7 y la versión se fija en el catálogo (ver `CLAUDE.md`). Dependabot propone las subidas de versión.

| Tiempo | Pantalla | Qué se dice |
|---|---|---|
| 0:00–0:30 | Diagrama de arquitectura ([`docs/img/v2/arquitectura.svg`](../img/v2/arquitectura.svg)) | «Contamos qué librerías usamos, cómo se configuran y qué problemas tuvimos». |
| 0:30–1:30 | `libs.versions.toml`, sección `[versions]` | «Todas las versiones viven en un solo archivo». «Kotlin 2.4.21, AGP 9.5.3, Compose Multiplatform 1.12.2, Koin 4.2.2, supabase-kt 3.8.0 sobre Ktor 3.5.1». «Para Android: Room, WorkManager, CameraX, Maps Compose, ML Kit, Glance y Coil 3 para las fotos». «Koin y Supabase usan un BOM: una sola versión para toda la familia». |
| 1:30–2:20 | `shared/build.gradle.kts`: el bloque `kotlin { android { … } jvm() }` | «**Dificultad 1: AGP 9.** Cambió la forma de configurar KMP: ya no es `androidTarget()`, sino el plugin Android-KMP. Y la app ya no necesita `kotlin-android`». «Lo resolvimos leyendo la documentación vigente antes de tocar Gradle (commits `595e93a` y `0ef8111`)». |
| 2:20–3:00 | ADR-9 y ADR-17; `webPanel/package.json` | «**Dificultad 2: el panel.** Empezó en Compose para web, pero dibuja en un `<canvas>`: sin HTML real no hay accesibilidad». «Lo pasamos a React con TypeScript y supabase-js (ADR-17, `dc7c75d`)». |
| 3:00–3:40 | ADR-22; `androidApp/build.gradle.kts`, la línea de la clave de Maps | «**Dificultad 3: el mapa.** De MapLibre pasamos a Google Maps con agrupación (ADR-22, `ad6e95a`)». «La clave está restringida por paquete y huella SHA-1, y en el panel por dominio, con tope diario». «Nunca está en el repo, y sin clave la app no se cae: avisa». |
| 3:40–4:20 | ADR-20; `supabase/functions/notificar/index.ts` | «**Dificultad 4: el push.** Si FCM fallaba, el usuario se quedaba sin aviso». «Ahora la base escribe la bandeja con un trigger y llama a la función con `pg_net` (ADR-20)». |
| 4:20–4:50 | ADR-15; en `libs.versions.toml`, el comentario de `androidx-test-espresso` | «**Dificultad 5: pruebas de interfaz.** El emulador en GitHub Actions era lento e inestable. Pasamos a Robolectric (ADR-15)». «Y fijamos espresso en 3.7.0, porque la 3.5 no sabía tocar la pantalla». |
| 4:50–5:40 | `supabase/migrations/20261213120000_bucket_fotos.sql`; en la terminal, `git show --stat b66b7e8` | «**Dificultad 6: el bucket que no existía.** En local, `config.toml` crea el bucket `fotos` al arrancar Supabase. Pero `db push` no aplica eso en la nube: en producción no se podía subir ninguna foto». «Lo resolvimos con una migración que crea el bucket con los mismos límites, y una prueba pgTAP que lo comprueba (commit `b66b7e8`)». |
| 5:40–6:30 | `androidApp/src/test/kotlin/pe/civika/app/e2e/MiniaturasE2ETest.kt`; `git show --stat 1261f71` | «**Dificultad 7: gráficos nativos en el CI.** La prueba de la miniatura decodificaba una foto con los gráficos nativos de Robolectric, y en el CI de Linux eso abortaba la JVM». «La solución: un interceptor de Coil que entrega una imagen ya hecha, sin red ni decodificar (commit `1261f71`)». |
| 6:30–7:10 | `androidApp/src/main/kotlin/pe/civika/app/navigation/CivikaNavegacion.kt`, el bloque del permiso; `git show --stat df17158` | «**Dificultad 8: el aviso tapado.** Al enviar, el diálogo de permiso de notificaciones tapaba el aviso con el código». «Ahora el permiso espera a que no haya aviso a la vista, a seguir en el detalle y a que la app esté en primer plano (commit `df17158`)». |
| 7:10–7:40 | `androidApp/src/main/kotlin/pe/civika/app/feature/mapa/MapaBase.kt` (`MapViewQueRetieneGestos`); `git show --stat 07a1b82` | «**Dificultad 9: el pin y el mapa.** El mapa del paso 2 estaba dentro de una pantalla desplazable, y el desplazamiento le quitaba el gesto al dedo: el pin no se movía bien. El mapa ahora retiene sus gestos». «Y el reporte recién enviado no aparecía en el mapa porque la pestaña nunca recargaba: ahora Inicio, Mapa y Mis reportes se avisan cuando algo cambia (commit `07a1b82`)». |
| 7:40–8:00 | `webPanel/src/sesion/retornoAuth.ts`; ADR-12 | «**Dificultad 10: el correo de confirmación** abría el panel con un error: ahora lleva a una página «Correo confirmado» (`d7456f9`)». «Y las entidades pasaron a ser las **reales** (UNMSM, Municipalidad de Lima, Pluz Energía y Sedapal), con un aviso «i» de piloto académico (`00d0cc8`, ADR-12)». |
| 8:00–8:20 | ADR-24 y ADR-14 | «Además: cada cambio de Room sube la versión con su migración, nunca borrando la base, porque se perdería la cola. Y una Action semanal evita que el plan gratis de Supabase se pause». |
| 8:20–8:50 | Terminal con `git log --oneline -12` | «Cada problema quedó escrito como una decisión (ADR) y resuelto en un commit. Así cualquiera entiende por qué el proyecto es como es». |

---

## Video 4. El código, explicado simple

- **Duración objetivo:** 7 a 8 minutos.
- **Idea guía:** seguir un reporte desde la pantalla hasta la base de datos y de vuelta al celular. Pantalla →
  ViewModel → repositorio → RPC en SQL → trigger → Edge Function → push.
- **Archivos a abrir, en este orden** (todos existen en `main`; las líneas son aproximadas, contadas en `b66b7e8`):

| # | Archivo | Qué mostrar |
|---|---|---|
| 1 | [`androidApp/src/main/kotlin/pe/civika/app/feature/home/HomeScreen.kt`](../../androidApp/src/main/kotlin/pe/civika/app/feature/home/HomeScreen.kt) | `koinViewModel()` (~74), `collectAsStateWithLifecycle()` (~76), `LazyColumn` (~112), `LazyRow` (~142) y `TarjetaIncidente` (~174) |
| 2 | [`androidApp/src/main/kotlin/pe/civika/app/ui/components/MiniaturaIncidente.kt`](../../androidApp/src/main/kotlin/pe/civika/app/ui/components/MiniaturaIncidente.kt) | `MiniaturaIncidente` (~48): `AsyncImage` de Coil con `memoryCacheKey`/`diskCacheKey` por ruta; el ícono de la categoría si no hay foto o falla |
| 3 | [`shared/src/commonMain/kotlin/pe/civika/shared/data/UrlsFirmadas.kt`](../../shared/src/commonMain/kotlin/pe/civika/shared/data/UrlsFirmadas.kt) | `UrlsFirmadas` (~18), `urls()` (~34) con el `Mutex` y `firmarPorPartes()` (~58) |
| 4 | [`androidApp/src/main/kotlin/pe/civika/app/feature/home/HomeViewModel.kt`](../../androidApp/src/main/kotlin/pe/civika/app/feature/home/HomeViewModel.kt) | `sealed interface HomeUiState` (~37), el constructor con **interfaces** (~73), `elegirCategoria` (~122), `refrescar` (~127) y las `portadas` (~142) |
| 5 | [`shared/src/commonMain/kotlin/pe/civika/shared/data/Repositorios.kt`](../../shared/src/commonMain/kotlin/pe/civika/shared/data/Repositorios.kt), [`SupabaseIncidenteRepository.kt`](../../shared/src/commonMain/kotlin/pe/civika/shared/data/SupabaseIncidenteRepository.kt) y [`Fakes.kt`](../../shared/src/commonMain/kotlin/pe/civika/shared/data/Fakes.kt) | `interface IncidenteRepository` (~50) con `entidadQueAtiende` (~88); en la real, `createSignedUrls` (~88) y la llamada a `entidad_que_atiende` (~156); `FakeIncidenteRepository` (~244) |
| 6 | [`shared/src/commonMain/kotlin/pe/civika/shared/di/SharedModule.kt`](../../shared/src/commonMain/kotlin/pe/civika/shared/di/SharedModule.kt) y [`androidApp/src/main/kotlin/pe/civika/app/di/AppModule.kt`](../../androidApp/src/main/kotlin/pe/civika/app/di/AppModule.kt) | Koin elige Supabase o los `Fake…`; `viewModelOf(::HomeViewModel)` (~66 de AppModule) |
| 7 | [`supabase/migrations/20261212090000_categorias_y_entidad_que_atiende.sql`](../../supabase/migrations/20261212090000_categorias_y_entidad_que_atiende.sql) | `private.ruteo` (~87) con `ST_Covers` (~97) y su `revoke` (~106); `entidad_que_atiende` (~115) con `security definer`, `set search_path = ''` y `revoke … from public, anon` (~136); `crear_reporte` (~143), el bloqueo por `cliente_id` (~200) y el uso de `private.ruteo` (~257) |
| 8 | [`androidApp/src/main/kotlin/pe/civika/app/feature/incidente/LineaDeTiempo.kt`](../../androidApp/src/main/kotlin/pe/civika/app/feature/incidente/LineaDeTiempo.kt) y [`LineaDeTiempoTest.kt`](../../androidApp/src/test/kotlin/pe/civika/app/feature/incidente/LineaDeTiempoTest.kt) | `sealed interface Plazo` (~14), `lineaDeTiempo()` (~36) y `plazoDe()` (~95); un test, por ejemplo `resueltoDiceEnCuantosDiasSeResolvio` (~70) |
| 9 | [`supabase/migrations/20261113090400_push_notificaciones.sql`](../../supabase/migrations/20261113090400_push_notificaciones.sql) y [`supabase/functions/notificar/index.ts`](../../supabase/functions/notificar/index.ts) | El trigger que lee Vault (~31) y llama con `net.http_post`; en la función: `obtenerTokenGoogle` (~84), `manejar` (~125) y el `fetch` a FCM v1 (~171) |
| 10 | [`androidApp/src/main/AndroidManifest.xml`](../../androidApp/src/main/AndroidManifest.xml) y [`androidApp/src/main/res/xml/widget_civika_info.xml`](../../androidApp/src/main/res/xml/widget_civika_info.xml) | El `receiver` del widget (~51), la clave de Maps como `meta-data` (~64) y `updatePeriodMillis="1800000"` (30 min) |

| Tiempo | Pantalla | Qué se dice |
|---|---|---|
| 0:00–0:30 | Árbol del proyecto: `shared/`, `androidApp/`, `webPanel/`, `supabase/` | «Cuatro partes: `shared` con las reglas, `androidApp` con las pantallas, `webPanel` con el panel y `supabase` con la base». «Vamos a seguir un reporte de la pantalla a la base y de vuelta». |
| 0:30–1:10 | Archivo 1, `HomeScreen.kt` | «La pantalla Inicio, en Jetpack Compose: la interfaz son funciones de Kotlin». «`koinViewModel()` da el ViewModel y `collectAsStateWithLifecycle()` redibuja cuando cambia el estado». «El `LazyColumn` es nuestro RecyclerView: solo dibuja lo visible». |
| 1:10–1:50 | Archivo 2, `MiniaturaIncidente.kt` | «La miniatura de cada tarjeta. Coil descarga la foto con `AsyncImage`». «La clave de la caché es la ruta, no la URL: la URL firmada cambia cada vez, y con ella la foto parpadearía». «Si no hay foto o falla, se ve el ícono de la categoría». |
| 1:50–2:30 | Archivo 3, `UrlsFirmadas.kt` | «Las fotos son privadas: se leen con una URL firmada que vence». «Esta clase guarda las URL en memoria hasta poco antes de vencer y pide las que faltan en un solo lote». «Si una ruta está rota, parte el lote en mitades hasta aislarla: las demás fotos se ven igual». |
| 2:30–3:10 | Archivo 4, `HomeViewModel.kt` | «El ViewModel guarda el estado y sobrevive a la rotación». «El estado es una `sealed interface`: Cargando, Error o Listo». «El constructor recibe **interfaces**: por eso se prueba sin internet». |
| 3:10–3:50 | Archivos 5 y 6: la interfaz, la real, el Fake y Koin | «`IncidenteRepository` dice *qué* se puede hacer; `SupabaseIncidenteRepository`, *cómo*, con supabase-kt». «El Fake hace lo mismo en memoria, para las pruebas». «Koin decide cuál recibe cada ViewModel». |
| 3:50–5:00 | Archivo 7, la migración con `private.ruteo` y `entidad_que_atiende` | «Esta es la regla de ruteo: con `ST_Covers` de PostGIS ve en qué zona cae el punto y busca la entidad de esa categoría». «`entidad_que_atiende` la usa para mostrar «Lo atenderá» antes de enviar, y `crear_reporte` la usa para derivar. Una sola función: lo anunciado y lo derivado nunca se contradicen». «Son `security definer` con `search_path` vacío y sin permiso para anónimos». «Y si el celular reintenta, `cliente_id` devuelve el mismo reporte: nunca se duplica». |
| 5:00–5:50 | Archivo 8, `LineaDeTiempo.kt` y su test; en la terminal, `./gradlew :androidApp:testDebugUnitTest --tests "*LineaDeTiempoTest"` | «La línea de tiempo del detalle es una función pura: recibe el caso y su historial y devuelve los pasos». «`Plazo` dice si quedan días, si está vencido o en cuántos días se resolvió». «El test lo comprueba sin abrir ninguna pantalla». |
| 5:50–6:50 | Archivo 9: el trigger y la Edge Function | «Cuando la entidad cambia el estado, un trigger guarda la notificación y llama a la Edge Function con `pg_net`; la URL y el secreto están en Vault». «La función, en TypeScript con Deno, pide un token a Google y envía el push por FCM v1». «Si falla, el cambio ya quedó guardado y el aviso está en la campana». |
| 6:50–7:30 | Archivo 10, los XML | «Y sí hay XML: el manifiesto declara el widget y la clave de Maps, y este archivo define el widget y que se actualice cada 30 minutos, el mínimo del sistema». |
| 7:30–8:00 | Terminal con los tests en verde | «Todo esto lo prueban cientos de pruebas automáticas que corren en cada cambio. Gracias». |

> **Números para citar sin inventar** (contados en `main`, commit `b66b7e8`, el 2026-12-13): 170 pruebas `@Test` en
> `shared`, 214 en `androidApp` (con 9 archivos de flujos E2E en Robolectric), 13 archivos pgTAP, 86 casos Vitest en
> el panel, 5 pruebas Deno de `notificar`, 18 migraciones SQL, 26 ADR y 40 PR fusionados.
