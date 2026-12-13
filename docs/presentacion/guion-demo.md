# Guion de la presentación final y de la demo

Presentación final del curso Desarrollo de Sistemas Móviles 2026-II (UNMSM), el 13 de diciembre de 2026 por la tarde.
Duración objetivo: **14 minutos**, más las preguntas. Diapositivas: [Cívika — Presentación final](https://claude.ai/artifact/VkGQ19MqzEB8wX9UxFrmXs)
(13 láminas, con notas del expositor en cada una).

- **Expone:** Pieers (tech lead). Lleva las láminas, el celular y el panel.
- **Si hay un ayudante:** solo cambia de ventana en la laptop y vigila el cronómetro. No habla.
- **Cuentas de demo** (las contraseñas están en el archivo fuera del repo, #50; nunca se escriben aquí ni se dictan):
  - **Ciudadano demo:** con reportes y apoyos del piloto. Es la sesión abierta en el celular.
  - **Entidad demo:** personal de la entidad que recibe las categorías del punto de la demo, con TOTP en la app
    autenticadora del tech lead.
  - **Moderador demo:** con TOTP. Solo se usa si preguntan por la moderación (RF-16).
  - El duplicado del paso 3 no necesita otra cuenta: los incidentes `DEMO-…` de `supabase/demo.sql` los reportaron
    ciudadanos ficticios.

## Minuto a minuto

| Tiempo | Habla | Qué se muestra | Qué se dice (idea, no texto leído) |
|---|---|---|---|
| 0:00–0:40 | Pieers | Lámina 1, portada | Quién soy, qué es Cívika, qué viene en 14 minutos. |
| 0:40–1:30 | Pieers | Láminas 2 y 3, problema y solución | Las tres preguntas sin respuesta y la solución en una frase. |
| 1:30–2:10 | Pieers | Lámina 4, actores | Ciudadano en la app; entidad y moderación en el panel. Reporte ≠ incidente. |
| 2:10–3:10 | Pieers | Lámina 5, arquitectura | KMP `shared` + Compose; panel React; Supabase; las reglas en RPC de SQL; push por FCM. |
| 3:10–3:50 | Pieers | Lámina 6, lo nativo | Cámara, ML Kit en el celular (≥ 0,6), mapa, sin conexión, push y widget. «Ahora lo verán». |
| 3:50–4:30 | Pieers | Lámina 7, duplicados | 30 → 1. Radio por categoría (50, 30 y 25 m) y ventana de 30 días. |
| 4:30–5:00 | Pieers | Lámina 8, transparencia | Sin cuenta, mismas cifras que el panel, umbral de 5. |
| 5:00–5:40 | Pieers | Lámina 9, calidad | 146 + 8 + 10, CI en cada PR, accesibilidad. |
| 5:40–6:20 | Pieers | Lámina 10, decisiones | ADR-2, ADR-6, ADR-9 y ADR-13, una frase cada una. |
| 6:20–6:30 | Pieers | Lámina 11, demo | «Vamos al celular». Cambiar a la ventana de scrcpy. |
| 6:30–7:10 | Pieers | **Paso 1. Ingreso** | Ver abajo. |
| 7:10–8:20 | Pieers | **Paso 2. Reporte con foto y sugerencia** | |
| 8:20–9:10 | Pieers | **Paso 3. Duplicado** | |
| 9:10–10:20 | Pieers | **Paso 4. Modo avión** | |
| 10:20–11:10 | Pieers | **Paso 5. Panel: la entidad cambia el estado** | |
| 11:10–11:40 | Pieers | **Paso 6. Push en el celular** | |
| 11:40–12:10 | Pieers | **Paso 7. Transparencia** | |
| 12:10–12:40 | Pieers | **Paso 8. Widget** | |
| 12:40–13:30 | Pieers | Lámina 12, trabajo futuro | Movimiento, acceso y seguridad. |
| 13:30–14:00 | Pieers | Lámina 13, cierre | Gracias, repositorio, preguntas. |

Si a los 6:30 ya vas tarde, salta las notas de las láminas 9 y 10 y di solo el título. Si a los 11:10 vas tarde,
recorta en este orden: paso 8 (widget), paso 7 (transparencia).

## Los pasos de la demo

### Paso 1. Ingreso (40 s)

- **Se muestra:** la app abierta en Home, sin sesión. «Ingresar» con la cuenta **Ciudadano demo** (el correo ya está
  escrito o autocompletado; la contraseña se escribe fuera de cámara o con el gestor).
- **Se dice:** «El registro manda un correo de confirmación; para no depender del correo en vivo, entro con una cuenta
  de demo». Mostrar que Home ya tiene incidentes del piloto en el mapa, con las señales de forma.
- **Plan B:** si Auth no responde, la sesión ya está abierta en el segundo celular o en el video de respaldo
  (minuto 0:00 del video). Si el docente quiere ver un registro en vivo, se hace al final, en las preguntas.

### Paso 2. Reporte con foto y sugerencia de ML Kit (70 s)

- **Se muestra:** «Reportar problema» → «Tomar foto». Fotografiar la **foto impresa de una vereda rota** que llevas
  (o una escalera o basura real del aula). En el paso de categoría aparece el chip de sugerencia con su porcentaje.
  Tocar el chip, escribir una descripción corta y «Enviar reporte». Mostrar el código `CVK-…`.
- **Se dice:** «La sugerencia la hace ML Kit dentro del celular: la foto no sale a nadie y funciona sin señal. Solo
  aparece si la confianza llega a 0,6, y yo siempre decido».
- **Plan B:** si no sale el chip (confianza baja), decirlo como virtud: «no adivina cuando no está seguro», y elegir
  la categoría a mano. Si la cámara falla, «Elegir de galería» con la foto de respaldo ya guardada en el celular.

### Paso 3. Detección de duplicado (50 s)

- **Se muestra:** un segundo reporte, de la misma categoría que un incidente `DEMO-…` abierto (por ejemplo DEMO-004,
  bache en la pista junto al comedor). En el paso de ubicación, el punto se mueve hasta ese incidente. Antes de enviar, la app muestra el incidente cercano y pregunta si es el mismo.
  «Sí, es el mismo» → apoyo registrado.
- **Se dice:** «Si 30 vecinos ven el mismo bache, la entidad recibe 1 incidente con 30 apoyos, no 30 quejas. El radio
  depende de la categoría y se mide en metros con PostGIS».
- **Plan B:** si no aparece el duplicado (GPS impreciso dentro del aula), acercarse a la ventana o mostrar el tramo
  del video. Contarlo con la lámina 7.

### Paso 4. Modo avión: cola y sincronización (70 s)

- **Se muestra:** activar el modo avión desde la cortina. Home muestra «Sin conexión · datos de hace X min» con la
  última lista. Crear un reporte: queda en «Mis reportes» como pendiente de envío. Desactivar el modo avión: en
  segundos pasa a enviado y recibe su código.
- **Se dice:** «Primero se guarda en Room y WorkManager lo reintenta. Cada reporte lleva un identificador generado en
  el celular, así que reintentar nunca crea duplicados».
- **Ojo:** scrcpy va **por cable USB**: el modo avión corta el Wi-Fi y mataría una conexión inalámbrica.
- **Plan B:** si la sincronización tarda más de 20 s, seguir con el paso 5 y volver a «Mis reportes» al final; o
  mostrar el tramo del video.

### Paso 5. Panel web: la entidad cambia el estado (50 s)

- **Se muestra:** el navegador con el panel publicado, ya dentro con **Entidad demo** (el segundo factor se ingresó
  antes de empezar). Abrir el incidente del paso 2 por su código, cambiarlo a «En atención» con un comentario público.
- **Se dice:** «La entidad trabaja en el panel web. Las transiciones permitidas las valida el servidor, no el botón».
- **Plan B:** si el panel publicado no carga, el panel local (`pnpm dev`) contra el mismo Supabase, ya abierto en otra
  pestaña. Si no hay red, el tramo del video.

### Paso 6. Push en el celular (30 s)

- **Se muestra:** volver a scrcpy. Llega el aviso del canal «Estado de reportes». Tocarlo abre el detalle con el
  rombo «En atención».
- **Se dice:** «Un trigger escribe la notificación y llama a la Edge Function, que envía el push por FCM. Le llega a
  todos los seguidores del incidente, no a quien hizo el cambio».
- **Plan B:** si el push no llega en 15 s, abrir la bandeja de Notificaciones de la app: la notificación está ahí
  aunque FCM falle (ADR-20).

### Paso 7. Transparencia (30 s)

- **Se muestra:** Home → «Transparencia». Indicadores de la zona: recibidos, resueltos, días de atención y % dentro
  del plazo. Si alguna zona tiene menos de 5 incidentes, señalar «Aún no hay datos suficientes».
- **Se dice:** «Sin cuenta y con exactamente el mismo cálculo que ve la entidad».
- **Plan B:** lámina 8.

### Paso 8. Widget (30 s)

- **Se muestra:** ir a la pantalla de inicio. El widget muestra el estado del último reporte («En atención», con su
  forma). Tocar «Reportar»: abre la cámara directo.
- **Se dice:** «Reportar en menos pasos y ver cómo va sin abrir la app».
- **Plan B:** si el widget no se actualizó, se dice que se actualiza con el push y se muestra en el video.

## Proyectar y grabar con scrcpy

Usa scrcpy 3.x por **cable USB** (ver el paso 4). Comprueba la versión con `scrcpy --version` y el celular con
`adb devices`.

```bash
# Proyectar durante la demo: toques visibles, pantalla siempre encendida, sin audio
scrcpy --show-touches --stay-awake --no-audio --max-size=1600 --window-title="Cívika"

# Grabar el video de respaldo viendo la ventana a la vez
scrcpy --record=demo.mp4 --show-touches --stay-awake --max-size=1600 --video-bit-rate=8M

# Grabar sin ventana (se detiene con Ctrl+C)
scrcpy --no-playback --no-window --record=demo.mp4
```

- El **video de respaldo** se graba en el ensayo con el guion completo (pasos 1 a 8), de corrido, sin cortes. Se anota
  el minuto en que empieza cada paso para saltar directo. Se guarda en la laptop y en una USB.
- No uses `--turn-screen-off`: el público no lo necesita, pero el celular tiene que mostrar la cámara.

## Checklist de 10 minutos antes

1. Celular cargado al 100 %, conectado por USB, «No molestar» activado **con excepción** de Cívika (o con las
   notificaciones de Cívika permitidas).
2. `adb devices` ve el celular; la ventana de scrcpy abierta con el comando de proyección.
3. App instalada en la versión final; sesión de **Ciudadano demo** abierta; ubicación activada y con precisión alta.
4. Modo avión **desactivado**; red de la sala probada abriendo el panel publicado.
5. Panel publicado abierto en el navegador con **Entidad demo**, el segundo factor ya ingresado; una segunda pestaña
   con el panel local por si acaso.
6. El incidente `DEMO-…` del paso 3 sigue abierto en el mapa.
7. La foto impresa de la vereda rota a la mano; la foto de respaldo guardada en la galería.
8. Widget de Cívika colocado en la pantalla de inicio.
9. Video de respaldo abierto en el reproductor, pausado en 0:00, en otra ventana.
10. Diapositivas en modo presentación en la lámina 1; cronómetro listo.

> El mapa del panel tiene un tope de 300 cargas al día (ADR-22) y cada vista con mapa cuenta. No recargues el panel
> de más en el ensayo del mismo día.

## Preguntas probables

| Pregunta | Respuesta corta |
|---|---|
| ¿Por qué Supabase y no un backend propio? | Por tiempo: da PostgreSQL, Auth, Storage y Edge Functions. Todo es PostgreSQL estándar, así que se puede migrar (ADR-1). |
| ¿Por qué la lógica en SQL? | Duplicados, ruteo y estados necesitan PostGIS y ser atómicos: una transacción, menos viajes y pruebas con pgTAP (ADR-2). |
| ¿ML Kit manda la foto a internet? | No. El modelo va empaquetado en la app, funciona sin señal y es gratis. Guardamos la sugerencia y su confianza para medir el acierto y apagarla si baja del 60 % (ADR-13). |
| ¿Qué pasa si el reporte se reintenta varias veces? | Lleva un `cliente_id` generado en el celular, único por usuario; la RPC usa `ON CONFLICT DO NOTHING`. Tres reintentos, un reporte (ADR-6). |
| ¿Por qué Kotlin Multiplatform si solo hay app Android? | El dominio vive en `shared` sin Android y se prueba en la JVM; la app es 100 % Kotlin. |
| ¿Por qué el panel no es Kotlin? | Compose Web sigue en Beta y dibuja en un `<canvas>`: sin accesibilidad ni HTML real. El panel es una herramienta de apoyo en React; las reglas las hace cumplir el servidor (ADR-17). |
| ¿Cómo evitan reportes falsos? | Límite anti-spam, denuncias y moderación: con 3 denuncias el incidente pasa a revisión (ADR-21). |
| ¿Y la privacidad? | Se borra el EXIF, las fotos se leen con URL firmada (ADR-19) y los indicadores no muestran zonas con menos de 5 incidentes. Ley 29733. |
| ¿Cómo llega el push? | Un trigger escribe la notificación y llama con `pg_net` a la Edge Function `notificar`, que envía por FCM HTTP v1. La bandeja funciona aunque FCM falle (ADR-20). |
| ¿Sirve fuera de la UNMSM? | Sí: las zonas son polígonos y las reglas de ruteo (categoría + zona → entidad) se configuran por datos. El piloto es Ciudad Universitaria (ADR-12). |
| ¿Por qué Google Maps? | Decisión del proyecto (ADR-22): claves restringidas por paquete y SHA-1 en Android y por dominio en el panel, con tope diario. |
| ¿Cómo saben que funciona? | 146 pruebas en `shared`, 8 flujos E2E con Robolectric, 10 suites pgTAP, Vitest en el panel y el test de Deno de `notificar`, todo en el CI de cada PR. |
| ¿Qué tan rápido se reporta? | La meta (RNF-01) es menos de 1 minuto y 5 pasos como máximo; el widget abre la cámara directo. |
