# Cívika — instrucciones para Claude Code

App de reporte de incidencias urbanas (UNMSM, Desarrollo de Sistemas Móviles 2026-II). Responde en español.

## Stack
- **Kotlin Multiplatform**: `shared/` (dominio y datos) y `androidApp/` (Compose).
- **Panel web**: `webPanel/` en React + Vite + TypeScript, Tailwind, TanStack Query y supabase-js (ADR-17). No es Kotlin
  ni parte del build de Gradle.
- **Backend**: Supabase (PostgreSQL + PostGIS, Auth, Storage, Edge Functions) en `supabase/`.
- DI con **Koin** (no Hilt). Red con **supabase-kt** sobre Ktor (no Retrofit).
- Solo en Android: Room, CameraX, Google Maps (Maps Compose; ADR-22), WorkManager, FCM, ML Kit y Glance.
- Mapas: Google Maps en la app y en el panel (ADR-22); la geocodificación inversa sigue con Nominatim (ADR-3).

## Documentos que mandan
- `docs/arquitectura.md`: modelo de datos, estados, permisos y ADR. Si una decisión cambia, se actualiza aquí primero.
- `docs/diseno/direccion-visual.md`: tokens de diseño. No inventes colores ni tamaños.
- `docs/plan-desarrollo.md`: roles y sprints.
- `docs/guia-herramientas.md`: qué skill usar en cada tarea y cómo se actualizan las skills del proyecto.
- `docs/entregables-1-y-2.md` es histórico: **no** lo uses como fuente de decisiones vigentes.

## Reglas
- Antes de añadir o actualizar una dependencia, **consulta context7** y fija la versión en `gradle/libs.versions.toml`
  (Kotlin) o en `webPanel/package.json` (panel).
- Las reglas de negocio van en `shared/src/commonMain/.../domain`, sin dependencias de Android. El panel no las
  duplica como fuente de verdad: las hacen cumplir las RPC.
- Los ViewModels solo usan interfaces de repositorio; cada repositorio tiene su implementación `Fake…`.
- Tests primero. Dominio con `kotlin.test` en `commonTest`; base de datos con pgTAP.
- El esquema solo cambia con migraciones en `supabase/migrations/`. Toda función `security definer` lleva
  `set search_path = ''` y `revoke execute … from public, anon`.
- Nunca leas ni modifiques `.env`, `.env.local`, `local.properties`, `keystore.properties` ni `google-services.json`
  (las plantillas `*.example` sí se editan). La clave `service_role` jamás va en `androidApp/` ni en `webPanel/`.
- Accesibilidad: áreas táctiles de 48 dp o más, contraste AA y el estado nunca se comunica solo con color.

## Git
- Ramas `tipo/descripcion`. Nunca trabajes en `main`. Antes del PR, `git rebase origin/main`. Cada PR necesita 1
  revisión aprobada de otra persona y el CI en verde (si toca código; los PR solo de docs no lo ejecutan). El autor
  nunca aprueba su propio PR: el tech lead revisa los PRs de los demás y su propio PR lo revisa otro colaborador.
  Si no hay otro revisor disponible, el tech lead puede fusionar su PR con CI verde y `--ff-only`, dejando constancia
  en el PR; eso no cuenta como aprobación. La fusión es con `--ff-only` (ver `CONTRIBUTING.md`).
- Commits `tipo: descripción` en español, de 60 caracteres como máximo, sin atribución.
- Antes de cada commit, `/code-review` (integrado en Claude Code) con los archivos del commit como objetivo: sin
  objetivo revisa la rama entera. Si el commit solo toca tests, usa el nivel `medium` o más. En los PR que
  tocan `supabase/`, también `/security-review`.
- No asignes reviewers ni assignees sin confirmar el roster del equipo.

## Comandos
- Tests rápidos del dominio: `./gradlew :shared:jvmTest`. Todos: `./gradlew :shared:allTests`
- Versiones: `gradle/libs.versions.toml` (Kotlin, Compose Multiplatform, AGP 9 con el plugin Android-KMP, Koin)
- App: `./gradlew :androidApp:lint :androidApp:testDebugUnitTest`
- Panel (dentro de `webPanel/`): `pnpm dev`, y antes de un PR `pnpm typecheck && pnpm lint && pnpm test && pnpm build`
- Base de datos: `supabase start` y `supabase test db` (con una base sin `demo.sql`: tras `supabase db reset`)
- Variables de entorno y despliegue: `docs/despliegue.md`

## Agent skills

### Issue tracker

Los issues y las specs se gestionan en GitHub Issues de `pieersx/app-civika` con `gh`. Ver `docs/agents/issue-tracker.md`.

### Triage labels

Las 5 etiquetas canónicas por defecto (`needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`), junto con las etiquetas de área. Ver `docs/agents/triage-labels.md`.

### Domain docs

Contexto único: el glosario y los ADR están en `docs/arquitectura.md` (§1 y §12), no en `GLOSSARY.md` ni en `docs/adr/`. Ver `docs/agents/domain.md`.
