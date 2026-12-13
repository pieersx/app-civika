# Despliegue y operación — Cívika

Guía para dejar Cívika funcionando en **producción** (o en el entorno demo que se presenta) y los procedimientos
manuales (*runbooks*) del día a día. Marca cada casilla cuando esté hecha. El entorno **local** se describe en el
[README](../README.md).

> Ningún valor secreto se escribe en este archivo ni en el repo. Aquí solo va **qué** hay que generar y **dónde** se
> guarda cada cosa.

## 0. Todas las variables, de un vistazo

Hay cuatro lugares donde se configuran valores. Cada uno tiene su plantilla en el repo; copia la plantilla, rellena y
no subas la copia (todas están en `.gitignore`).

| Dónde | Plantilla | Variable | De dónde sale | ¿Secreta? |
|---|---|---|---|---|
| App Android (local) | `local.properties.example` → `local.properties` | `supabase.url` | Supabase → Project Settings → API → *Project URL* | No |
| | | `supabase.anonKey` | Supabase → Project Settings → API keys → *anon / publishable* | No (es pública por diseño) |
| App Android (mapa) | `local.properties.example` → `local.properties` | `maps.apiKey` (o la variable de entorno `GOOGLE_MAPS_API_KEY`) | Google Cloud → APIs y servicios → Credenciales, con «Maps SDK for Android» habilitado (§4) | No va al repo; sí queda dentro del APK, por eso se restringe |
| App Android (firma) | `androidApp/keystore.properties.example` → `androidApp/keystore.properties` | ruta, contraseñas y alias del keystore | Las generas tú (§4) | **Sí** |
| App Android (push) | — | `androidApp/google-services.json` | Firebase → Configuración del proyecto → tu app Android | No se sube |
| Panel web (local) | `webPanel/.env.example` → `webPanel/.env.local` | `VITE_SUPABASE_URL` | La misma *Project URL* | No |
| | | `VITE_SUPABASE_ANON_KEY` | La misma clave *anon / publishable* | No |
| | | `VITE_GOOGLE_MAPS_API_KEY`, `VITE_GOOGLE_MAP_ID` | Opcionales: clave de Maps JavaScript API restringida al dominio del panel, y el Map ID | No |
| Panel web (Vercel) | Project → Settings → Environment Variables | `VITE_SUPABASE_URL`, `VITE_SUPABASE_ANON_KEY`, `VITE_GOOGLE_MAPS_API_KEY`, `VITE_GOOGLE_MAP_ID` | Igual que arriba, en *Production* y *Preview* | No |
| Edge Function `notificar` | `supabase/functions/.env.example` → `supabase/functions/.env` | `WEBHOOK_SECRET` | Lo generas tú: `openssl rand -hex 32` | **Sí** |
| | | `FCM_SERVICE_ACCOUNT` | Firebase → Cuentas de servicio → *Generar nueva clave privada* (JSON en una línea) | **Sí** |
| Base de datos (Vault) | SQL Editor (§1) | `notificar_url` | `https://<ref>.supabase.co/functions/v1/notificar` | No |
| | | `notificar_secret` | El mismo valor que `WEBHOOK_SECRET` | **Sí** |
| GitHub Actions (secretos del repo) | Settings → Secrets and variables → Actions | `SUPABASE_URL`, `SUPABASE_ANON_KEY` | Para compilar el APK de release | No, pero van como secreto |
| | | `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD` | El keystore del §4 | **Sí** |
| | | `GOOGLE_MAPS_API_KEY` | La clave de Google Maps del §4 | Sí, como secreto |
| | | `GOOGLE_SERVICES_JSON_BASE64` | `google-services.json` en base64 (opcional) | No se sube |
| | | `SUPABASE_DEMO_URL`, `SUPABASE_DEMO_ANON_KEY` | Para la Action de keep-alive (ADR-14) | No |

La clave **`service_role`** (o *secret key*) no aparece en ninguna de estas listas a propósito: Supabase la inyecta
sola en las Edge Functions y **nunca** se copia a la app, al panel, a Vercel ni a GitHub.

Convertir un archivo a base64 para un secreto de GitHub:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("civika-release.jks")) | Set-Clipboard
```

## 1. Supabase

- [ ] Crear el proyecto en la región más cercana (São Paulo) y guardar la contraseña de la base de datos en un gestor
  de contraseñas, no en el chat del grupo.
- [ ] Aplicar el esquema: `supabase login`, `supabase link --project-ref <ref>` y `supabase db push`. Después, cargar
  el seed (categorías, entidades, zonas y reglas de ruteo) pegando `supabase/seed.sql` en el SQL Editor. En un
  proyecto que ya tenía el seed, `supabase db push` basta: la migración `categorias_y_entidad_que_atiende` suma las
  categorías nuevas, Sedapal, los nombres cortos y sus reglas de ruteo, y `entidades_reales` pone los nombres de las
  instituciones reales, crea Pluz Energía Perú y pasa a la Municipalidad Metropolitana de Lima las reglas, los
  incidentes y el personal del servicio de limpieza pública simulado (ADR-12). El seed se puede volver a pegar sin
  duplicar.
  **No** cargues `supabase/demo.sql` en producción: son incidentes de ejemplo.
- [ ] Solo en el proyecto de la demo, en este orden (desde la raíz del repo, con el proyecto enlazado):
  1. `supabase db push` (el esquema al día).
  2. `node scripts/cuentas-demo.mjs`: crea las 8 cuentas fijas (ciudadano, entidad UNMSM, moderación, los vecinos
     `vecino1.demo@civika.test` y `vecino2.demo@civika.test`, y el personal de las otras entidades:
     `municipalidad.demo@civika.test`, `pluz.demo@civika.test` y `sedapal.demo@civika.test`). Genera contraseñas aleatorias y las guarda solo en
     `.env.e2e`, que git ignora (las variables están en `.env.e2e.example`). Para probar en local:
     `node scripts/cuentas-demo.mjs --local --salida <ruta>`, que escribe en otro archivo y nunca en `.env.e2e`.
     Después, asignar los roles (el script no lo hace) con `supabase/roles-demo.sql`, idempotente y sin
     contraseñas: busca las cuentas por correo y las entidades por nombre, y deja unmsm.demo en la UNMSM,
     municipalidad.demo en la Municipalidad Metropolitana de Lima, pluz.demo en Pluz Energía Perú, sedapal.demo en
     Sedapal y moderacion.demo como moderador:

     ```powershell
     supabase db query --linked -f supabase/roles-demo.sql
     ```

     Para una cuenta suelta, el patrón es el mismo:

     ```sql
     update public.usuarios u set rol = 'entidad',
       entidad_id = (select id from public.entidades where nombre = 'Pluz Energía Perú')
     from auth.users a where a.id = u.id and a.email = 'pluz.demo@civika.test';
     ```
  3. Cargar los 24 incidentes de ejemplo (DEMO-001..024, con su historial y las filas de sus fotos):
     `supabase db query --linked -f supabase/demo.sql`. Va después de las cuentas porque las busca por correo y, si
     existen, las vincula: ciudadano.demo es autora de 4 incidentes, apoya otros 3 y tiene avisos en su bandeja; los
     vecinos apoyan, verifican y dejan 2 denuncias pendientes para moderación; unmsm.demo deja 3 comentarios (el
     detalle está en la cabecera de `demo.sql`). Sin las cuentas se carga igual, sin vincular nada. Cada carga borra
     los DEMO-… y los vuelve a crear con fechas contadas desde hoy (también borra los apoyos, comentarios,
     verificaciones, denuncias y avisos que una cuenta les haya dejado, y los vuelve a crear los del guion). No
     dispara push: desactiva los triggers de avisos mientras carga. Se niega a cargarse si la base tiene incidentes
     que no son de demostración.
  4. `node scripts/demo-fotos.mjs --remoto`: sube las 26 fotos de `supabase/demo/fotos/` al bucket `fotos`, en las
     rutas de `supabase/demo/fotos/asignacion.json` (las mismas de `demo.sql`; el script lo comprueba), y verifica
     que existen. Muestra el destino y pide escribir «si» antes de subir. Sin `--remoto` sube al Supabase local.
     Las fotos tienen licencia libre: los créditos están en `supabase/demo/fotos/ATRIBUCIONES.md` y hay que
     conservarlos si se muestran fuera de la app.

  En local, el mismo orden es `supabase db reset`, `node scripts/cuentas-demo.mjs --local --salida <ruta>`, el SQL
  de roles (`docker exec -i supabase_db_app-civika psql -U postgres -d postgres -v ON_ERROR_STOP=1 <
  supabase/roles-demo.sql`), `docker exec -i
  supabase_db_app-civika psql -U postgres -d postgres -v ON_ERROR_STOP=1 < supabase/demo.sql` y
  `node scripts/demo-fotos.mjs`.

  La entidad y la moderación pueden activar el segundo factor (TOTP) al entrar al panel o dejarlo para «Más tarde»
  (ADR-27); se recomienda activarlo.
- [ ] Comprobar en *Database → Extensions* que están activas `postgis`, `pg_cron` y `pg_net`. Las migraciones las
  activan; si alguna no estaba disponible, la migración deja un aviso y sigue: sin `pg_cron` la prioridad no se
  recalcula cada día, y sin `pg_net` no hay push.
- [ ] **Storage:** bucket `fotos` **privado**, con `file_size_limit` de 2 MB y `allowed_mime_types` `image/jpeg` e
  `image/webp`. En la nube el bucket no lo crea `config.toml`: lo crea la migración `20261213120000_bucket_fotos.sql`
  con esos límites al hacer `supabase db push`. Compruébalo en *Storage* después del primer despliegue.
- [x] **Auth → URL Configuration** (aplicado el 16-nov-2026 con `supabase config push` y verificado con
  `supabase config diff`, sección `[remotes.produccion]` de `config.toml`): *Site URL* con la URL de producción del
  panel; en *Redirect URLs*, la de producción y el patrón de vistas previas de Vercel
  (`https://*-<tu-equipo>.vercel.app/**`, aquí `*-pieersxs-projects`). **No** se añade `localhost`: para desarrollar se
  usa Supabase local.
- [ ] **Auth → URL Configuration → Redirect URLs (paso manual del tech lead):** comprobar que está
  `https://civika-panel.vercel.app/confirmado` (o `https://civika-panel.vercel.app/**`, que ya la cubre según
  `config.toml`; añádela a mano si en el panel de Supabase no aparece). Es el destino que pide la app al registrarse
  (`URL_CORREO_CONFIRMADO` en `shared/`): la página «Correo confirmado» del panel, que no abre sesión. Si falta,
  Supabase vuelve al *Site URL* (la raíz del panel): con el enlace válido (`type=signup`) el panel igual muestra
  esa página, pero con uno caducado Supabase no dice el tipo y el panel solo puede mostrar un «Enlace no válido»
  genérico. La ruta no da 404 al abrirse directo: `webPanel/vercel.json` reescribe
  todo a `index.html`.
- [x] **Auth → Providers → Email:** confirmación de correo activada (`enable_confirmations = true` en
  `[remotes.produccion.auth.email]`).
- [ ] **Auth → Attack Protection:** captcha (Turnstile o hCaptcha) en el registro. Ojo: al activarlo, la app y el
  panel tienen que enviar el token del captcha; hasta integrarlo, déjalo desactivado y apóyate en los límites de Auth.
- [x] **Auth → Sign In / Providers → Email:** longitud mínima de contraseña en **8** (como exige la app). La aplica
  `supabase config push`; sin la sección `[remotes.produccion]`, ese comando empujaría la configuración de desarrollo
  (confirmación de correo apagada y `site_url` en 127.0.0.1), así que no lo uses sin ella. Ejecuta siempre
  `supabase config diff` antes de empujar y comprueba que solo cambie lo que esperas. El bloque solo se aplica si el
  proyecto enlazado es el de su `project_id`; `config push` no toca el límite de correos por hora (`rate_limit`).
- [ ] **Auth → MFA:** TOTP activado. Sin él, moderación y entidad no pueden activar el segundo factor y entran solo
  con contraseña (ADR-27).
- [ ] **SMTP propio** (un proveedor con plan gratuito): el correo integrado de Supabase tiene límites muy bajos y
  suele caer en spam.
- [ ] **Edge Function `notificar`:** rellenar `supabase/functions/.env` y ejecutar
  `supabase secrets set --env-file supabase/functions/.env` y `supabase functions deploy notificar`.
- [ ] **Vault** (SQL Editor), para que la base de datos sepa a dónde llamar:

  ```sql
  select vault.create_secret('https://<ref>.supabase.co/functions/v1/notificar', 'notificar_url');
  select vault.create_secret('<el mismo valor que WEBHOOK_SECRET>', 'notificar_secret');
  ```

- [ ] Probar el push de punta a punta: cambiar un estado desde el panel y ver la respuesta en
  *Edge Functions → notificar → Logs* (`{"enviados": 1}`).

## 2. Firebase (notificaciones)

- [ ] Crear el proyecto de Firebase y registrar la app Android con el paquete `pe.civika.app`.
- [ ] Descargar `google-services.json` en `androidApp/` (está en `.gitignore`). Con ese archivo presente, el build
  activa Firebase Messaging; sin él, la app compila igual y solo usa la bandeja interna.
- [ ] Crear la cuenta de servicio para FCM HTTP v1 y guardar su JSON **solo** como el secreto `FCM_SERVICE_ACCOUNT`
  de la Edge Function.
- [ ] Para el APK del CI: guardar `google-services.json` en base64 como `GOOGLE_SERVICES_JSON_BASE64`.

## 3. Panel web en Vercel (ADR-18)

- [ ] *Add New → Project*, importar el repo y poner **Root Directory** `webPanel`. Vercel detecta Vite
  (`pnpm build`, salida `dist`).
- [ ] En *Settings → Environment Variables*, definir `VITE_SUPABASE_URL`, `VITE_SUPABASE_ANON_KEY`,
  `VITE_GOOGLE_MAPS_API_KEY` y `VITE_GOOGLE_MAP_ID` para *Production* y *Preview*. Un cambio de variables necesita un *Redeploy*.
- [ ] Añadir la URL final a *Site URL* y *Redirect URLs* de Supabase (§1).
- [ ] Abrir el panel publicado, iniciar sesión con una cuenta de entidad y completar el alta del segundo factor.

## 4. APK de release

- [ ] Generar el keystore **una sola vez** y guardarlo en un lugar seguro (si se pierde, no se puede actualizar la
  app instalada):

  ```powershell
  keytool -genkeypair -v -keystore civika-release.jks -alias civika -keyalg RSA -keysize 4096 -validity 10000
  ```

- [ ] Para compilar en tu máquina: copiar `androidApp/keystore.properties.example` a `androidApp/keystore.properties`
  y rellenarlo. Luego `./gradlew :androidApp:assembleRelease` (falla con un mensaje claro si faltan
  `supabase.url` o `supabase.anonKey`).
- [ ] Para compilar en GitHub: cargar los secretos de la tabla del §0 y subir una etiqueta
  (`git tag v0.2.0 && git push origin v0.2.0`). El workflow `release.yml` publica el APK firmado como GitHub Release.
- [ ] La versión sale de la etiqueta: `v0.2.0` da `versionName` 0.2.0 y `versionCode` 2000 (mayor × 1.000.000 + menor × 1.000 + parche).
  Solo se admite `vMAYOR.MENOR.PARCHE`, sin sufijos como `-rc1`; `release.yml` rechaza otras etiquetas y no publica un APK sin firmar.

### Clave de Google Maps (ADR-22)

- [ ] En Google Cloud, crear o elegir un proyecto, **activar la facturación** (el SDK de Maps para Android es gratis e
  ilimitado según la lista de precios oficial, pero Google exige una cuenta de facturación activa) y habilitar
  *Maps SDK for Android* en *APIs y servicios → Biblioteca*.
- [ ] *Credenciales → Crear credenciales → Clave de API*. Restringirla a **Aplicaciones Android**: paquete
  `pe.civika.app` y la huella SHA-1 de cada keystore que firme la app (la de debug y la de release; añade una entrada
  por huella). Y limitar la clave a la API *Maps SDK for Android*.
- [ ] Huella del keystore de release: `keytool -list -v -keystore civika-release.jks -alias civika`. La de debug:
  `keytool -list -v -keystore %USERPROFILE%\.android\debug.keystore -alias androiddebugkey -storepass android`.
- [ ] En tu máquina: `maps.apiKey=<clave>` en `local.properties`, o la variable `GOOGLE_MAPS_API_KEY`. En GitHub: el
  secreto `GOOGLE_MAPS_API_KEY` (lo usa `release.yml`). `ci.yml` compila sin clave, a propósito.
- [ ] Sin clave la app compila y arranca; las pantallas de mapa avisan «El mapa no está disponible: falta la clave de
  Google Maps». Un release sin clave imprime un aviso al compilar.
- [ ] Si el mapa sale gris con la clave puesta, casi siempre es la huella SHA-1 o el paquete mal escritos en la restricción,
  o la facturación sin activar (el `logcat` lo dice con la etiqueta `Google Android Maps SDK`).
- [ ] La clave es la de *Maps SDK for Android*: no la reutilices para otras APIs ni la pegues en el panel web.

## 5. Secretos y respaldos

- [ ] Activar *Secret scanning* y *Push protection* en GitHub (Settings → Code security).
- [ ] Si una clave se filtra: rotarla en el servicio, actualizar el secreto y avisar en el grupo.
- [ ] Respaldo semanal: `supabase db dump --data-only` y guardar el archivo **cifrado y fuera del repo** (por ejemplo,
  un `.7z` con contraseña en una carpeta privada). Contiene datos personales, y el plan gratis no tiene respaldos
  descargables.

## 6. Runbooks

### Crear una cuenta de entidad o de moderador
1. La persona se registra en la app como ciudadano y confirma su correo.
2. Pieers, en el SQL Editor del dashboard (que se ejecuta como el rol `postgres`, al que el trigger sí deja cambiar
   roles), actualiza `usuarios` con su `rol` y, si es personal de entidad, su `entidad_id`. El trigger deja un
   registro en `auditoria`.

   ```sql
   update public.usuarios set rol = 'entidad', entidad_id = <id de la entidad>
   where id = (select id from auth.users where email = '<correo>');
   -- o bien: set rol = 'moderador'
   ```

3. La persona entra al panel, activa el MFA (TOTP) cuando el panel se lo ofrece (recomendado; puede dejarlo para
   «Más tarde») y comprueba que solo ve lo de su entidad.

### Desactivar una cuenta (alguien sale de la entidad)
1. En el SQL Editor: `activo = false` para ese usuario. **No se borra** la fila.
2. Comprobar en `auditoria` que quedó registrado y que el usuario ya no puede entrar al panel.

### El ciudadano pide eliminar su cuenta
1. Lo hace él mismo desde *Perfil → Eliminar mi cuenta* (`eliminar_mi_cuenta()`).
2. Si escribe por otro canal, se verifica su identidad por el correo registrado y, en el SQL Editor, se ejecuta
   `select public.eliminar_cuenta('<id del usuario>')`. Es la variante administrativa: `eliminar_mi_cuenta()` no sirve
   aquí porque depende de `auth.uid()`, que fuera de una sesión es nulo.

### Una foto expone a un menor o un dato sensible
1. Moderación oculta la foto desde el panel (queda en `auditoria`).
2. Además se **borra el archivo** del bucket, porque una URL firmada ya entregada sigue funcionando unos minutos.

### Alguien perdió su segundo factor
1. Verificar su identidad por un canal distinto del correo.
2. En *Authentication → Users*, abrir el usuario y eliminar su factor MFA. Al volver a entrar, el panel le ofrecerá
   dar de alta uno nuevo (hasta entonces entra solo con contraseña, ADR-27).
3. Si el factor lo activó otra persona (contraseña robada, ADR-27), además se le pide restablecer la contraseña.

## 7. Plan de demo

- [ ] Restaurar el proyecto de Supabase el día anterior si estuviera pausado.
- [ ] Cargar los datos de demostración (24 incidentes con foto, en el campus y sus alrededores; pasos en §1).
- [ ] Ensayo completo en el celular real y en el panel publicado, con la red de la universidad.
- [ ] Notificación push probada en el mismo celular de la demo.
- [ ] Respaldo: video del flujo completo y capturas, por si falla la conexión.
