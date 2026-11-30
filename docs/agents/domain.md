# Documentación del dominio

Cómo deben usar las skills de ingeniería la documentación del dominio de este repo al explorar el código.

## Diseño: contexto único, en `docs/arquitectura.md`

Este repo **no** usa `GLOSSARY.md` ni `docs/adr/`. Según `CLAUDE.md`, `docs/arquitectura.md` es el documento que
manda, así que el glosario y los ADR viven ahí:

| Lo que las skills llaman | Dónde está en este repo |
|---|---|
| `GLOSSARY.md` | `docs/arquitectura.md` §1, «Vocabulario del dominio» |
| `docs/adr/` | `docs/arquitectura.md` §12, «Decisiones (ADR)», numeradas `ADR-1`, `ADR-2`… |

Antes de explorar, lee la §1 y los ADR del área que vas a tocar. También sirven las §5 (estados del incidente),
§6 (modelo de datos) y §7 (permisos por rol).

**No crees `GLOSSARY.md`, `GLOSSARY-MAP.md` ni `docs/adr/`.** Cuando `/domain-modeling` resuelva un término, lo
agrega a la tabla de la §1. Cuando registre una decisión, crea el siguiente `ADR-N` en la §12 con el mismo formato
que los existentes. Si una decisión cambia, se actualiza `docs/arquitectura.md` **antes** que el código.

`docs/entregables-1-y-2.md` es histórico: sirve para consultar los RF y RNF, pero no es fuente de decisiones vigentes.

## Usa el vocabulario del glosario

Cuando nombres un concepto del dominio (en el título de un issue, una propuesta, una hipótesis o el nombre de un
test), usa el término de la §1: **Reporte** ≠ **Incidente**, **Zona** (no «distrito»), **Apoyo**, **Seguidores**,
**Entidad**, **Regla de ruteo**, **Plazo objetivo**, **Denuncia** y **Verificación**. Si el concepto que necesitas
no está, es una señal: o estás inventando lenguaje que el proyecto no usa, o hay un hueco real que conviene anotar
para `/domain-modeling`.

## Señala los conflictos con un ADR

Si lo que propones contradice un ADR vigente, dilo explícitamente en lugar de pasarlo por alto:

> _Contradice el ADR-15 (E2E con Robolectric), pero conviene reabrirlo porque…_
