# supabase/

Backend de Cívika sobre Supabase: PostgreSQL + PostGIS, Auth, Storage y Edge Functions.

- `migrations/`: esquema SQL versionado (extensiones, tablas, triggers, RLS, vistas y RPC base).
- `seed.sql`: categorías, entidades, zonas del piloto (Ciudad Universitaria de la UNMSM y su entorno) y reglas de ruteo.
- `tests/`: pruebas pgTAP de esquema, seed, RLS y RPC. Se ejecutan con `supabase test db`.
- `functions/`: edge functions (por ejemplo, envío de notificaciones FCM). **Todavía no existe**: se crea en el Sprint 3.

## Entorno local

Requiere Docker y la [Supabase CLI](https://supabase.com/docs/guides/cli).

```bash
supabase start          # levanta Postgres, Auth, Storage, Studio y aplica migraciones + seed
supabase db reset       # vuelve a aplicar migraciones y seed desde cero
supabase test db        # ejecuta supabase/tests/*.sql con pgTAP
supabase stop           # detiene los contenedores
```

La API local queda en `http://127.0.0.1:54321` y Studio en `http://127.0.0.1:54323`. Las claves locales salen de
`supabase status`; no se copian al repo.

El bucket privado `fotos` se declara en `config.toml` y se crea al levantar el entorno. Los paths deben empezar por
el uid del usuario (`fotos/{uid}/...`) y `crear_reporte` valida que el objeto exista y que su `owner` sea el usuario
autenticado. La API no expone `storage_path` a `authenticated`: las rutas visibles las devuelve la RPC `fotos_incidente` y el
cliente pide la URL firmada con su propio JWT (política `fotos_lectura_visible`, ADR-19).

## Migraciones

Las migraciones son la única fuente del esquema. Para cambiar el modelo:

```bash
supabase migration new nombre_del_cambio
# editar el archivo generado en supabase/migrations/
supabase db reset
supabase test db
```

No se edita el esquema desde Studio ni se suben cambios manuales a producción. El orden actual es:

1. `esquema_base`: enums, tablas, índices, triggers, prioridad y funciones internas.
2. `rls_y_permisos`: RLS, `GRANT` explícitos, helpers de visibilidad y vista `reportes_entidad`.
3. `rpc_base`: `buscar_duplicados`, `crear_reporte`, `cambiar_estado` y lecturas públicas.
4. `privacidad_fotos_historial`: oculta `storage_path` y `autor_id` de `authenticated` y valida el dueño de cada foto.
5. `mfa_restrictivo`: política restrictiva que exige `aal2` (segundo factor) a moderación y entidad.
6. `storage_subida_fotos`: política de `insert` en `storage.objects`: el ciudadano activo sube solo al bucket `fotos`, en su carpeta `{uid}/` y a un solo nivel. No se puede sobrescribir (nada de `upsert`): la app debe subir cada foto con un nombre nuevo. El tamaño (2 MiB) y los tipos (JPEG y WebP) los limita `config.toml`, no la política: hay que replicarlos en Supabase Cloud.

7. `tope_reportes_originales`: el tope de 10 reportes por hora de `crear_reporte` cuenta solo los originales.
8. `apoyos_y_fotos`: `apoyar_incidente`, la política de lectura de `storage.objects` (`private.puede_ver_foto`) y `fotos_incidente`.
9. `ciudadano`: `detalle_incidente`, `mis_incidentes`, `denunciar_incidente`, `verificar_resolucion` (con reapertura a los 3 «sigue igual»), bandeja de notificaciones por trigger y `mis_notificaciones`, `registrar_dispositivo`, consentimiento al registrarse, `eliminar_mi_cuenta` / `eliminar_cuenta`, `resumen_publico` y el recálculo diario de prioridad con `pg_cron`.
10. `panel`: RPC del panel web, todas con rol y `aal2` comprobados dentro: `listar_incidentes_panel`, `historial_panel`, `comentarios_panel`, `comentar_incidente`, `fotos_incidente_panel`, `listar_denuncias`, `resolver_denuncia`, `ocultar_foto`, `marcar_duplicado` e `indicadores_panel`.
11. `push_notificaciones`: trigger que llama a la Edge Function `notificar` con `pg_net`; la URL y el secreto están en Vault (ver `docs/despliegue.md`).
12. `cerrar_verificaciones`: solo `verificar_resolucion` escribe en `verificaciones`.
13. `duplicado_avisa_al_autor`: `marcar_duplicado` avisa al autor antes de mover reportes y apoyos.
14. `sugerencia_en_crear_reporte`: `crear_reporte` gana `p_categoria_sugerida` y `p_confianza` (opcionales, al final) y guarda la Sugerencia de categoría (ADR-13).

**RPC que llaman la app y el panel:**

| Quién | Funciones |
|---|---|
| Cualquiera (también sin sesión) | `listar_incidentes_publicos`, `detalle_incidente`, `historial_publico`, `comentarios_publicos`, `fotos_incidente`, `resumen_publico`, `indicadores_publicos` |
| Ciudadano | `buscar_duplicados`, `crear_reporte`, `apoyar_incidente`, `mis_incidentes`, `denunciar_incidente`, `verificar_resolucion`, `mis_notificaciones`, `registrar_dispositivo`, `eliminar_mi_cuenta` |
| Entidad y moderación (con MFA) | `listar_incidentes_panel`, `historial_panel`, `comentarios_panel`, `fotos_incidente_panel`, `indicadores_panel`, `cambiar_estado` |
| Solo entidad | `comentar_incidente` |
| Solo moderación | `listar_denuncias`, `resolver_denuncia`, `ocultar_foto`, `marcar_duplicado` |
| Solo `service_role` | `eliminar_cuenta` |

Compatibilidad con APK viejos: los parámetros nuevos de una RPC van al final con `default` y la firma anterior se
borra; un cambio incompatible crea una RPC con sufijo (`_v2`). Ver `docs/arquitectura.md` §11.

## Edge Functions

`functions/notificar` envía el push por FCM HTTP v1 cuando se inserta una fila en `notificaciones`. Se autentica con
un secreto compartido (`x-webhook-secret`), no con el JWT de un usuario. Sus secretos están descritos en
`functions/.env.example`. Para probarla en local: `supabase functions serve --env-file supabase/functions/.env`.

Las tablas nuevas **no** se exponen automáticamente a la Data API. Cada tabla necesita `GRANT` explícito; las
escrituras con reglas de negocio pasan por RPC `security definer`, no por `UPDATE` directo.

## Pruebas

`supabase test db` levanta las pruebas de `supabase/tests/` contra Postgres local. Cubren:

- seed y bucket de Storage;
- `crear_reporte` (ruteo, idempotencia, ubicación simulada, fuera de zona y fotos), y la Sugerencia de categoría con y
  sin los parámetros nuevos (`09_sugerencia_categoria.sql`);
- `buscar_duplicados` (metros, radio y categoría);
- `cambiar_estado` (rol, entidad, versión, transiciones, MFA y auditoría);
- RLS de entidades A/B y lectura pública sin datos personales;
- privacidad de fotos e historial: columnas ocultas, dueño del objeto y versiones archivadas;
- subida de fotos a Storage: solo en la carpeta propia, no anónimos ni cuentas desactivadas.
- apoyos: idempotencia, fotos, roles y el tope anti-spam (`04_apoyar.sql`);
- lectura de fotos, detalle, denuncias, verificación, notificaciones, eliminación de cuenta y RPC del panel con entidades A/B y MFA (`05_ciudadano_y_panel.sql`).

La CI ejecuta el mismo comando en el job `Base de datos (pgTAP)`.

## Datos de demo

`demo.sql` carga 8 incidentes de ejemplo del piloto (`DEMO-001` a `DEMO-008`, con las 3 categorías y los 6 estados), 6
usuarios demo (sin cuenta de acceso: se insertan en `public.usuarios`, no en `auth.users`), 20 apoyos reales y 3
reportes con descripción. Sirve para ver la lista real en la app y en el panel. **No trae fotos ni historial de
estados** (el detalle del incidente es del Sprint 3). No es parte del seed: hay que cargarlo a mano y **nunca en
producción**.

```bash
# Git Bash (requiere `supabase start`)
docker exec -i supabase_db_app-civika psql -U postgres -v ON_ERROR_STOP=1 < supabase/demo.sql
```

```powershell
# PowerShell: no admite `<`, se envía el archivo por una tubería
Get-Content supabase/demo.sql | docker exec -i supabase_db_app-civika psql -U postgres -v ON_ERROR_STOP=1
```

El nombre del contenedor es `supabase_db_` más el `project_id` de `supabase/config.toml` (hoy `app-civika`); si
cambia, cambia también el comando.

- Se puede volver a ejecutar sin duplicar filas. `supabase db reset` lo borra: vuelve a cargarlo después.
- **Se niega a cargarse** si la base ya tiene incidentes que no son `DEMO-%`: protege una base con datos reales.
- **Las pruebas pgTAP asumen una base sin incidentes** (cuentan filas absolutas). Con el demo cargado fallan varias
  de `01_base.sql` y `02_mfa.sql`. Antes de `supabase test db`, ejecuta `supabase db reset`. El CI no se ve afectado:
  arranca con una base limpia.
- `apoyos_count` y `prioridad` los calculan los triggers desde `public.apoyos`; por eso el demo inserta apoyos reales y
  no escribe esos campos. La RPC `listar_incidentes_publicos` devuelve 7 filas: el rechazado nunca aparece.
- Para el proyecto demo de Supabase Cloud, el mismo archivo se ejecuta con `psql` y la cadena de conexión del proyecto
  (no se guarda en el repo). Las instrucciones para borrar el demo están al inicio de `demo.sql`.

## Entorno demo

El proyecto demo de Supabase se mantiene activo con `.github/workflows/keep-alive.yml` (ADR-14). El workflow hace una
consulta semanal de solo lectura a `categorias` con la clave `anon`. Configura estos secretos en GitHub:

- `SUPABASE_DEMO_URL`: URL del proyecto demo.
- `SUPABASE_DEMO_ANON_KEY`: clave anon del proyecto demo.

Las claves de servicio, la contraseña de la base y los secretos de Auth **no** van en el repo ni en el chat del grupo.
La puesta en marcha del proyecto real está en [docs/despliegue.md](../docs/despliegue.md).
