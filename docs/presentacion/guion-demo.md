# Guion de la presentación final y de la demo

Presentación final del curso Desarrollo de Sistemas Móviles 2026-II (UNMSM), el 13 de diciembre de 2026 por la tarde.
Duración objetivo: **14 minutos**, más las preguntas. Diapositivas: [Cívika — Presentación final](https://claude.ai/artifact/VkGQ19MqzEB8wX9UxFrmXs)
(13 láminas, con notas del expositor en cada una).

- **Expone:** Pieers (tech lead). Lleva las láminas, el celular y el panel.
- **Si hay un ayudante:** solo cambia de ventana en la laptop, lleva el segundo celular y vigila el cronómetro. No
  habla.
- **Qué se muestra:** la app **v1.2.0** (APK de GitHub Releases, con miniaturas), el panel publicado
  (https://civika-panel.vercel.app) y producción con los 24 casos de demostración `DEMO-001` a `DEMO-024`.
- **Si una lámina quedó con «5 pasos» o «3 categorías»:** no la corrijas en vivo. Úsala de puente: «así era antes de
  la revisión del 30-nov; ahora verán cómo quedó».

## Cuentas de la demo

Las contraseñas están en `.env.e2e` (fuera de git). **Nunca** se escriben aquí, en las láminas ni se dictan: se
escriben fuera de cámara o con el gestor de contraseñas.

| Cuenta | Rol | Dónde | Para qué |
|---|---|---|---|
| `ciudadano.demo@civika.test` | Ciudadana («Ana») | Celular principal, en scrcpy | Reporta con foto real; recibe el push |
| `vecino1.demo@civika.test` | Ciudadano | Segundo celular (o emulador en la laptop) | Apoya el reporte recién creado |
| `vecino2.demo@civika.test` | Ciudadano | Reserva | Solo si `vecino1` falla |
| `unmsm.demo@civika.test` | Entidad (UNMSM) | Panel, ventana 1 | Cambia el caso a «En atención» |
| `moderacion.demo@civika.test` | Moderación | Panel, ventana 2 (perfil o ventana privada aparte) | Revisa la cola y las denuncias |

**Lo que cada cuenta ya trae** (lo crea `supabase/demo.sql`, cargado en producción; se reproduce igual en cada carga):

| Cuenta | Datos de partida |
|---|---|
| `ciudadano.demo` | Autora de `DEMO-002` (en revisión), `005` (derivado), `012` (resuelto) y `017` (en atención). Apoya `003`, `007` y `019`. 9 notificaciones, 3 sin leer. |
| `vecino1.demo` | Apoya `003`, `009` y `017`. Verificó `009` como «sigue arreglado». Denunció el reporte de `DEMO-023`. |
| `vecino2.demo` | Apoya `012`, `013` y `017`. Verificó `013` como «sigue igual». Denunció `DEMO-021`. |
| `unmsm.demo` | 3 comentarios públicos, en `007`, `015` y `017`. |
| `moderacion.demo` | En su cola: `DEMO-002` y `021` en revisión, y las 2 denuncias pendientes. |

- `unmsm.demo` y `moderacion.demo` tienen MFA obligatorio (TOTP en la app autenticadora del tech lead). Las dos
  sesiones se abren **antes** de empezar, cada una en su propio perfil del navegador: en la misma ventana, una sesión
  cierra la otra.
- El reporte en vivo se hace **dentro del campus**: ahí la regla de ruteo lo deriva a UNMSM, que es la entidad de
  `unmsm.demo`. En los alrededores lo atendería otra entidad (la Municipalidad de Lima, Pluz Energía o Sedapal) y el
  panel de UNMSM no lo vería.

## Minuto a minuto

| Tiempo | Pantalla | Qué se dice (idea, no texto leído) |
|---|---|---|
| 0:00–0:40 | Lámina 1, portada | Quién soy, qué es Cívika y qué viene en 14 minutos. |
| 0:40–1:20 | Láminas 2 y 3, problema y solución | ¿A quién le aviso? ¿Ya lo reportaron? ¿Lo arreglaron? La solución en una frase. |
| 1:20–1:50 | Lámina 4, actores | El ciudadano usa la app. La entidad y moderación, el panel. En la app se dice «problema»; en el panel, «incidente». |
| 1:50–2:40 | Lámina 5, arquitectura | KMP `shared` + Compose; panel en React; Supabase; las reglas en RPC de SQL; push por FCM. |
| 2:40–3:10 | Lámina 6, lo nativo | Cámara, ML Kit en el celular, Google Maps, sin conexión, push y widget. «Ahora lo verán». |
| 3:10–3:40 | Lámina 7, duplicados | 30 vecinos, 1 caso con 30 apoyos. El radio depende de la categoría (de 25 a 50 m), en 30 días. |
| 3:40–4:00 | Lámina 8, transparencia | Sin cuenta, las mismas cifras que el panel, con un mínimo de 5 casos por zona. |
| 4:00–4:30 | Lámina 9, calidad | Pruebas en cada PR (ver «Números» al final), accesibilidad AA y 48 dp. |
| 4:30–5:10 | Lámina 10, decisiones | ADR-2 (reglas en SQL), ADR-6 (cola sin duplicados), ADR-13 (ML Kit) y ADR-26 (lo que cambió tras la revisión). |
| 5:10–5:20 | Lámina 11, demo | «Vamos al celular». Cambiar a la ventana de scrcpy. |
| 5:20–5:50 | **Paso 1. Inicio** | Ver abajo. |
| 5:50–7:20 | **Paso 2. Reporte en 3 pasos con foto real** | |
| 7:20–7:50 | **Paso 3. Detalle y seguimiento** | |
| 7:50–8:40 | **Paso 4. Un vecino apoya (duplicado)** | |
| 8:40–9:30 | **Paso 5. Panel: la entidad empieza la atención** | |
| 9:30–10:00 | **Paso 6. Push y línea de tiempo** | |
| 10:00–10:40 | **Paso 7. Un caso resuelto** | |
| 10:40–11:20 | **Paso 8. Panel: moderación** | |
| 11:20–11:50 | **Paso 9. Transparencia sin cuenta** | |
| 11:50–12:10 | **Paso 10. Widget** (opcional) | |
| 12:10–13:20 | Lámina 12, trabajo futuro | Probar con usuarios reales, entidades de verdad y otro distrito. |
| 13:20–14:00 | Lámina 13, cierre | Gracias, repositorio y preguntas. |

Si a los 5:20 vas tarde, di solo el título de las láminas 9 y 10. Si a los 10:00 vas tarde, recorta en este orden:
paso 10 (widget), paso 7 (resuelto), paso 9 (Transparencia; queda la lámina 8).

## Los pasos de la demo

### Paso 1. Inicio (30 s) — `ciudadano.demo`, celular principal

- **Se muestra:** Inicio con la sesión ya abierta. Bajar despacio por «Problemas cerca»: cada tarjeta tiene la foto
  (o el ícono de su categoría), «Categoría · Entidad · a N m» y los apoyos con su ícono. Señalar la campana (la única
  entrada a Notificaciones, con 3 sin leer) y la tarjeta Transparencia (la única entrada a Transparencia). Si sobra
  un segundo, «Mis reportes»: sus 4 casos, cada uno en un estado distinto.
- **Se dice:** «En cada tarjeta se ve a quién le toca: UNMSM, la Municipalidad de Lima, Pluz Energía o Sedapal. Son
  las instituciones reales responsables, pero es un piloto académico: ninguna recibe todavía estos reportes, y la «i»
  junto a su nombre, antes de enviar y en el seguimiento, lo aclara. Las fotos son reales, con licencia libre, y los casos están marcados DEMO».
- **Plan B:** si Inicio muestra «Sin conexión», tocar reintentar; si sigue, pasar al video (tramo «Inicio»).

### Paso 2. Reporte en 3 pasos con foto real (90 s) — `ciudadano.demo`

- **Se muestra:** «Reportar».
  1. **Foto y categoría.** «Tomar foto» a la **foto impresa** (bolsas de basura, una vereda rota o una escalera sin
     baranda). Aparece el chip «Sugerencia: … · N %». Tocarlo. Señalar la grilla de 7 categorías con íconos y la línea
     «¿Robo o peligro? Llama al 105.».
  2. **Lugar y descripción.** El pin sale de «Usar mi ubicación»; se puede arrastrar el mapa. Escribir una
     descripción corta («Bolsas junto al paradero»).
  3. **Revisar y enviar.** Señalar «Lo atenderá: UNMSM» **antes** de enviar. «Enviar reporte».
- **Se dice:** «Antes eran 5 pantallas; ahora son 3». «La sugerencia la calcula ML Kit en el celular, sin internet.
  Nunca se elige sola: yo la acepto con un toque». «Y antes de enviar ya sé quién lo va a atender».
- **Plan B:**
  - Si no sale el chip: «no adivina cuando no está seguro» (pide 60 % o más) y elegir la categoría a mano. El
    modelo solo sugiere 4 de las 7 categorías: pistas y veredas, residuos, accesibilidad y parques.
  - Si la cámara falla: «Elegir de la galería» con la foto de respaldo ya guardada.
  - Si el pin cae fuera de la zona piloto, la app no deja continuar: arrastrar el mapa hacia el campus.

### Paso 3. Detalle y seguimiento (30 s) — `ciudadano.demo`

- **Se muestra:** no hay pantalla «Enviado»: se abre el detalle con el aviso «Enviado · CVK-… · Lo atenderá UNMSM».
  Si es el primer envío en ese celular, cuando el aviso se va aparece el permiso de notificaciones: **Permitir**.
  Bajar hasta «Seguimiento»: Reportado → Derivado a UNMSM, con «Quedan N días» junto al paso actual.
- **Se dice:** «El código sirve para seguir el caso. El permiso se pide después del aviso, para no taparlo».
- **Anota el código** `CVK-…` en un papel: se usa en el paso 5.
- **Plan B:** si el envío queda «pendiente» (mala señal), decirlo como virtud: «queda en la cola y WorkManager lo
  envía solo». Seguir con un caso `DEMO-…` derivado a UNMSM del campus: el suyo, `DEMO-005` (residuos frente a
  Medicina).

### Paso 4. Un vecino apoya: detección de duplicado (50 s) — `vecino1.demo`, segundo celular

- **Se muestra:** en el segundo celular, «Reportar» en el mismo lugar y con la misma categoría (foto a la misma foto
  impresa). En el paso 3 aparece «¿Ya está reportado?» con el caso de Ana, a pocos metros. «Apoyar ese».
- **Se dice:** «Si 30 vecinos ven lo mismo, la entidad recibe 1 caso con 30 apoyos, no 30 quejas. La distancia la
  mide PostGIS en metros». «En el detalle hay un solo botón Apoyar, con foto opcional».
- **Plan B:** si no aparece el parecido (GPS impreciso), abrir el caso desde «Problemas cerca» y tocar «Apoyar» en el
  detalle (la hoja permite añadir foto). Si no hay segundo celular: contarlo con la lámina 7 y seguir.

### Paso 5. Panel: la entidad empieza la atención (50 s) — `unmsm.demo`, panel ventana 1

- **Se muestra:** el panel ya dentro (MFA ingresado antes). Lista de incidentes con el filtro de 7 categorías;
  abrir el incidente con el código del paso 3. Mostrar el historial y los apoyos. «Empezar atención», con una nota
  corta.
- **Se dice:** «La entidad trabaja en el panel web. Solo ve lo suyo, y las transiciones permitidas las valida el
  servidor, no el botón». «Sus otras acciones son Marcar como resuelto y Enviar a revisión».
- **Plan B:** si el panel publicado no carga, el panel local (`pnpm dev`) contra el mismo Supabase, ya abierto en otra
  pestaña. Si no hay red, el tramo del video.

### Paso 6. Push y línea de tiempo (30 s) — `ciudadano.demo`

- **Se muestra:** volver a scrcpy. Llega el aviso del canal «Estado de reportes». Tocarlo abre el detalle: en
  «Seguimiento» el paso actual es «En atención».
- **Se dice:** «Un trigger guarda la notificación y llama a una Edge Function que envía el push por FCM. Les llega a
  quienes siguen el caso, no a quien hizo el cambio».
- **Plan B:** si el push no llega en 15 s, abrir la campana: la notificación está ahí aunque FCM falle (ADR-20).

### Paso 7. Un caso resuelto (40 s) — `ciudadano.demo`

- **Se muestra:** `DEMO-007` (pista con grietas en el campus), que Ana apoya. En «Seguimiento», «Resuelto en N
  días»; en «Mensajes de la entidad», el comentario de UNMSM; abajo, «¿Sigue arreglado?».
- **Se dice:** «Cuando la entidad marca resuelto, quienes siguen el caso confirman. Si tres dicen que sigue igual, se
  reabre. Así se evitan cierres falsos».
- **Plan B:** si «¿Sigue arreglado?» no aparece, abrir su propio caso resuelto, `DEMO-012`, o solo contarlo. Ojo:
  no respondas en `DEMO-009` ni `DEMO-013`, que los vecinos ya verificaron.

### Paso 8. Panel: moderación (40 s) — `moderacion.demo`, panel ventana 2

- **Se muestra:** cambiar a la ventana de moderación. «Moderación»: pestaña «En revisión» (por ejemplo `DEMO-002` y
  `DEMO-021`) y pestaña «Denuncias pendientes» (las 2 de los vecinos, sobre `DEMO-023` y `DEMO-021`). Luego «Mapa»
  (agrupación de Google Maps) e «Indicadores».
- **Se dice:** «La moderación es por excepción: lo que ninguna entidad reconoce o lo que los vecinos denuncian. Con 3
  denuncias un caso pasa solo a revisión».
- **Plan B:** si alguien ya resolvió las denuncias en el ensayo, decir que la pestaña se llena con la primera
  denuncia y seguir. No las resuelvas en el ensayo.

### Paso 9. Transparencia sin cuenta (30 s) — segundo celular, sin sesión

- **Se muestra:** en el segundo celular, Perfil → cerrar la sesión de `vecino1.demo`. Inicio muestra un solo bloque
  «Iniciar sesión». Tocar la tarjeta Transparencia: por zona, problemas recibidos y resueltos, días promedio de
  atención y % resueltos dentro del plazo.
- **Se dice:** «Esto lo ve cualquiera, sin cuenta, con el mismo cálculo que ve la entidad en su panel».
- **Plan B:** lámina 8.

### Paso 10. Widget (20 s, opcional) — `ciudadano.demo`

- **Se muestra:** la pantalla de inicio del celular principal. El widget muestra el estado del último reporte («Estado:
  En atención»). Tocar «Reportar»: abre directo la foto.
- **Se dice:** «Reportar con menos toques y ver cómo va sin abrir la app».
- **Plan B:** si no se actualizó, decir que se pone al día al abrir la app o cada 30 minutos.

## Si sobra tiempo o lo piden: modo avión

Activar el modo avión en el celular principal. Inicio muestra «Sin conexión» con la última lista. Hacer un reporte:
queda «Guardado: se enviará al volver la señal». Quitar el modo avión: en segundos tiene su código. «Primero se guarda
en Room y WorkManager lo reintenta. Cada reporte lleva un identificador del celular: reintentar nunca duplica».
**Ojo:** scrcpy va por **cable USB**; el modo avión corta el Wi-Fi y mataría una conexión inalámbrica.

## Proyectar y grabar con scrcpy

Usa scrcpy 3.x por **cable USB**. Comprueba la versión con `scrcpy --version` y el celular con `adb devices`.

```bash
# Proyectar durante la demo: toques visibles, pantalla siempre encendida, sin audio
scrcpy --show-touches --stay-awake --no-audio --max-size=1600 --window-title="Cívika"

# Grabar el video de respaldo viendo la ventana a la vez
scrcpy --record=demo.mp4 --show-touches --stay-awake --max-size=1600 --video-bit-rate=8M
```

- El **video de respaldo** se graba en el ensayo con los pasos 1 a 10, de corrido. Se anota el minuto en que empieza
  cada paso para saltar directo. Se guarda en la laptop y en una USB.
- No uses `--turn-screen-off`: el celular tiene que mostrar la cámara.

## Checklist de 10 minutos antes

1. **Batería:** los dos celulares al 100 % y la laptop enchufada.
2. **Datos:** red de la sala probada abriendo el panel publicado; datos móviles activos en los celulares como
   respaldo. Modo avión **desactivado**.
3. **Celular principal:** APK v1.2.0 instalado, sesión de `ciudadano.demo` abierta, ubicación con precisión alta.
   «Mis reportes» muestra `DEMO-002`, `005`, `012` y `017`, y la campana tiene 3 sin leer (no los abras antes).
4. **Segundo celular:** sesión de `vecino1.demo` abierta (o el emulador listo en la laptop).
5. **Panel con MFA:** ventana 1 con `unmsm.demo` y ventana 2 (otro perfil o ventana privada) con
   `moderacion.demo`, las dos ya pasadas por el segundo factor. Una pestaña más con el panel local, por si acaso.
6. **scrcpy:** `adb devices` ve el celular por USB; la ventana de proyección abierta.
7. **No molestar** en los celulares y en la laptop, **con excepción de Cívika** (el push del paso 6 debe llegar).
   Cerrar WhatsApp, el correo y las pestañas personales.
8. **Material:** la foto impresa a la mano y la foto de respaldo en la galería del celular principal.
9. **Widget** de Cívika en la pantalla de inicio del celular principal.
10. **Respaldo:** video pausado en 0:00 en otra ventana, carpeta de capturas abierta y las láminas en la lámina 1 con
    el cronómetro listo.

> **No recargues `supabase/demo.sql` el día de la exposición:** cada carga vuelve a crear los casos `DEMO-…` desde
> cero, con fechas nuevas, y borra lo que se haya hecho sobre ellos en el ensayo. Además aborta si la base tiene
> incidentes que no son `DEMO-…` (el reporte de la demo en vivo cuenta): así nunca borra reportes reales. El mapa del panel tiene un tope de 300 cargas al día (ADR-22): no
> recargues el panel de más en el ensayo.

## Plan B general

| Falla | Qué hacer |
|---|---|
| No hay internet en la sala | Video de respaldo completo; contar sobre él con la misma tabla. |
| Falla solo el celular o scrcpy | Video desde el tramo del paso que tocaba. |
| Falla solo el panel | Panel local (`pnpm dev`); si tampoco, capturas del panel (lista, detalle, Moderación, Indicadores). |
| No llega el push | La campana (paso 6). |
| Se acaba el tiempo | Cortar pasos 10, 7 y 9, en ese orden. |

Las **capturas** de respaldo (una por paso) están en la misma carpeta que el video.

## Preguntas probables

| Pregunta | Respuesta corta |
|---|---|
| ¿Por qué no hay categoría de robos? | Porque ningún actor del sistema puede resolverlo: ni UNMSM ni la Municipalidad atienden un delito, y Cívika no es un canal de emergencias. Por eso la app dice «¿Robo o peligro? Llama al 105.» (ADR-26). |
| ¿Los datos son reales? | Son de demostración: 24 casos marcados `DEMO-001` a `DEMO-024`, en todas las categorías y estados, en las 2 zonas. Las fotos sí son reales, con licencia libre de Wikimedia Commons (créditos en `supabase/demo/fotos/ATRIBUCIONES.md`), pero no son del campus. Las entidades llevan el nombre de la institución real responsable, pero Cívika no tiene convenio con ninguna y no reciben los reportes: por eso la «i» de piloto junto a su nombre (ADR-12). Los apoyos, verificaciones, denuncias, comentarios y avisos de las cuentas demo también son de demostración, y se reproducen igual con `supabase/demo.sql`. |
| ¿Qué pasa sin señal? | Inicio y el mapa muestran la última lista guardada con «Sin conexión». El reporte se guarda en Room y WorkManager lo envía solo cuando vuelve la red (ADR-6 y ADR-24). |
| ¿Cómo se evita el duplicado? | Dos capas. Antes de enviar, la app muestra los parecidos cercanos de la misma categoría para «Apoyar ese»; el radio va de 25 a 50 m según la categoría, en 30 días, medido con PostGIS. Y cada envío lleva un `cliente_id` del celular: tres reintentos son un solo reporte. |
| ¿Qué hace ML Kit y por qué no decide solo? | Mira la primera foto en el celular, sin internet, y propone una categoría si está seguro al 60 % o más. Puede equivocarse, y la categoría decide a quién le llega: por eso es un chip que el ciudadano acepta con un toque. Guardamos lo que sugirió para medir cuánto acierta (ADR-13). |
| ¿Qué cambió tras la revisión del 30-nov? | De 5 a 3 pasos; de 3 a 7 categorías; el responsable visible en las tarjetas, antes de enviar y en el seguimiento; una acción por intención (un solo «Apoyar», una campana, una entrada a Transparencia, un «Iniciar sesión»); y menos texto (ADR-26). |
| ¿Por qué Supabase y no un backend propio? | Por tiempo: da PostgreSQL, Auth, Storage y Edge Functions. Todo es PostgreSQL estándar, así que se puede migrar (ADR-1). |
| ¿Por qué la lógica en SQL? | Duplicados, ruteo y estados necesitan PostGIS y ser atómicos: una transacción y pruebas con pgTAP (ADR-2). «Lo atenderá» y la derivación usan la misma función, así que nunca se contradicen. |
| ¿Por qué Kotlin Multiplatform si solo hay app Android? | El dominio vive en `shared` sin Android y se prueba en la JVM. |
| ¿Por qué el panel no es Kotlin? | Compose para web dibuja en un `<canvas>`: sin HTML real no hay accesibilidad. El panel es React; las reglas las hace cumplir el servidor (ADR-17). |
| ¿Cómo evitan reportes falsos? | Límite anti-spam, denuncias y moderación: con 3 denuncias el caso pasa a revisión (ADR-21). |
| ¿Y la privacidad? | Se borran los metadatos de la foto, las fotos se leen con URL firmada (ADR-19) y Transparencia no muestra zonas con menos de 5 casos. Ley 29733. |
| ¿Por qué la Municipalidad de Lima atiende todos los alrededores? | Es una aproximación: la zona «Alrededores» cruza Cercado de Lima, San Miguel, Bellavista y Callao, y cada distrito tiene su municipalidad. La mejora es dividir la zona por distrito, con una regla por municipalidad; son datos, no código (ADR-12). |
| ¿Sirve fuera de la UNMSM? | Sí: las zonas son polígonos y el ruteo (categoría + zona → entidad) son datos. Agregar un distrito es insertar su zona y sus reglas (ADR-12). |
| ¿Cómo saben que funciona? | Pruebas automáticas en cada PR: dominio, app con flujos de punta a punta en Robolectric, base de datos con pgTAP, panel con Vitest y la función de push con Deno. Los números, abajo. |

> **Números para citar sin inventar** (contados en `main`, commit `b66b7e8`, el 2026-12-13): 170 pruebas `@Test` en
> `shared`, 214 en `androidApp` (con 9 archivos de flujos E2E en Robolectric), 13 archivos pgTAP, 86 casos Vitest en
> el panel, 5 pruebas Deno de `notificar`, 18 migraciones SQL, 26 ADR y 40 PR fusionados. Datos de la demo: 24 casos,
> 26 fotos, 7 categorías, 4 entidades (instituciones reales, sin convenio) y 2 zonas.
