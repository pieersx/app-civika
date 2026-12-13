# Diagramas de Cívika (v3, cierre del MVP)

Reflejan el sistema a diciembre de 2026: reporte en 3 pasos y 7 categorías (ADR-26), segundo factor opcional
(ADR-27), bucket `fotos` creado por migración, nombre corto de la entidad y copia sin señal (ADR-24).

**[civika-diagramas.drawio](civika-diagramas.drawio)** es la fuente editable: un libro de draw.io con **6 páginas**.
Cada página está exportada dos veces:

- `.drawio.svg`: la ve GitHub y lleva dentro el diagrama editable (se abre con draw.io).
- `.png` a 2x: para Word y PowerPoint, que no muestran bien el SVG con texto HTML.

| # | Diagrama | Qué muestra |
|---|---|---|
| 1 | [Arquitectura del sistema](01-arquitectura-sistema.drawio.svg) ([PNG](01-arquitectura-sistema.png)) | Actores (ciudadano, público sin cuenta, moderador y entidades del piloto), la app Android con sus librerías, el panel web en Vercel, Supabase por dentro (Auth con TOTP opcional, Storage con URL firmadas, RPC, triggers, `notificar`) y los servicios externos, con el protocolo de cada flecha |
| 2 | [Infraestructura y CI/CD](02-infraestructura-ci-cd.drawio.svg) ([PNG](02-infraestructura-ci-cd.png)) | Del cambio local al PR, los jobs de `ci.yml` e `historial.yml`, la fusión `--ff-only`, Vercel, el APK firmado de `release.yml` en GitHub Releases y el despliegue manual de Supabase con los scripts de la demo |
| 3 | [Capas de la app (hexagonal)](03-capas-hexagonal.drawio.svg) ([PNG](03-capas-hexagonal.png)) | Dominio de `shared`, casos de uso, puertos de `shared/data` y de `androidApp/device`, sus adaptadores (Supabase, Room, Nominatim, Android, Fake) y los adaptadores de entrada (pantallas, ViewModels, worker, widget) |
| 4 | [Flujo del reporte](04-flujo-reporte.drawio.svg) ([PNG](04-flujo-reporte.png)) | Los 3 pasos: foto y categoría con el chip de ML Kit, lugar con bloqueo fuera de la zona piloto, revisión con «Lo atenderá» y parecidos; la cola de Room y WorkManager, `crear_reporte` y la salida al detalle o a «Mis reportes» |
| 5 | [Estados del incidente](05-estados-incidente.drawio.svg) ([PNG](05-estados-incidente.png)) | Los 6 estados con su forma y color, quién hace cada transición (igual que `TransicionesEstado` y `cambiar_estado`) y la línea de tiempo del detalle |
| 6 | [Modelo de datos](06-modelo-datos.drawio.svg) ([PNG](06-modelo-datos.png)) | Las 17 tablas con sus columnas clave y claves foráneas, los tipos enumerados y las reglas que no se ven en las flechas |

Usan el estilo de color de los v2: relleno pastel y borde del mismo tono por tipo de pieza (personas, apps, código
común, Supabase, datos, servicios externos, hosting), los mismos logos a color e íconos de los v2, leyenda de colores
abajo y Helvetica. Los estados conservan su forma y su color de `docs/diseno/direccion-visual.md`.
El detalle de cada decisión está en [arquitectura.md](../arquitectura.md). Las versiones
anteriores siguen en [../diagramas-v2](../diagramas-v2/README.md) y [../diagramas](../diagramas/README.md).

## Cómo editarlos

1. Abre `civika-diagramas.drawio` con la extensión *Draw.io Integration* de VS Code o en app.diagrams.net.
2. Para refrescar una imagen: *Archivo → Exportar como → SVG* con «Incluir una copia de mi diagrama» (o *PNG* con
   zoom 200 %) y guarda con el nombre de la página.
3. No guardes un `.drawio.svg` con un editor de imágenes: borra el diagrama editable.
