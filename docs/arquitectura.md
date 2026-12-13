# Arquitectura de Cívika (MVP)

Este documento es la referencia técnica del equipo. Desarrolla el diseño de la sección 3.1.2 de los
[entregables](entregables-1-y-2.md#312-diseño-del-sistema): cómo encajan las piezas, qué datos hay, qué estados puede
tener un incidente, quién puede hacer qué y por qué se decidió cada cosa. Cuando una decisión cambie, se actualiza aquí
**antes** de cambiar el código.

> **Diagramas con íconos:** en [diagramas/](diagramas/README.md) están la arquitectura del sistema, el flujo de CI/CD,
> la arquitectura hexagonal, las clases del dominio y el flujo de un reporte por actor. Se editan con draw.io.

## 1. Vocabulario del dominio

| Término | Qué es |
|---|---|
| **Reporte** | Lo que envía **un** ciudadano: fotos, ubicación, categoría y descripción. Un apoyo con foto también genera un reporte, de tipo `apoyo` |
| **Incidente** | El problema real en la calle. Agrupa uno o varios reportes del mismo problema |
| **Apoyo** | Un ciudadano dice «yo también lo vi». Hay uno como máximo por usuario e incidente |
| **Seguidores** | Los autores de los reportes de un incidente y los usuarios que lo apoyaron. Son quienes reciben las notificaciones (RF-11) |
| **Entidad** | Organización responsable de atender: municipalidad, empresa prestadora, etc. En el piloto son las instituciones reales responsables, pero ninguna recibe todavía los reportes de Cívika (ADR-12) |
| **Zona** | Área con polígono donde funciona Cívika: el campus de la UNMSM o un distrito. Reemplaza a «distrito» porque el piloto no es un distrito completo |
| **Regla de ruteo** | La regla (categoría + zona) → entidad que decide a quién le toca un incidente |
| **Plazo objetivo** | Días en que debería resolverse un incidente según su categoría (SLA). Sirve para la prioridad y los indicadores |
| **Denuncia** | Aviso de un ciudadano de que un reporte es falso, ofensivo o repetido (RF-16) |
| **Verificación** | La respuesta de un seguidor a «¿sigue arreglado?» después de que un incidente se marca como resuelto |
| **Sugerencia de categoría** | La categoría que propone el clasificador del celular a partir de la primera foto del reporte, con su confianza. Es solo una propuesta: el ciudadano la acepta con un toque o elige otra, y nunca se selecciona sola (ADR-13) |
| **Indicador público** | Cifra agregada por Zona, visible sin cuenta: incidentes recibidos y resueltos, tiempo promedio de atención y % dentro del plazo objetivo de los últimos 90 días. Es la misma cifra que ve moderación en el panel; con menos de 5 incidentes la Zona muestra «Aún no hay datos suficientes» (RF-14, ADR-23) |

La diferencia entre **reporte** e **incidente** es la base de la detección de duplicados. Si 30 vecinos ven el
mismo bache, hay 1 incidente con 30 apoyos (o con varios reportes), no 30 incidentes.

## 2. Contexto

```mermaid
flowchart LR
  ciudadano([Ciudadano]) -->|reporta, apoya, consulta| app[App Android<br/>Kotlin + Compose]
  personal([Personal de la entidad]) -->|cambia estados, comenta| panel[Panel web<br/>React + TypeScript]
  moderador([Moderador]) -->|revisa denuncias| panel
  app -->|HTTPS / JSON| supa[(Supabase)]
  panel -->|HTTPS / JSON| supa
  supa -->|push| fcm[Firebase Cloud Messaging]
  fcm --> app
  app -->|mapa| tiles[Google Maps<br/>SDK para Android]
  app -->|dirección aproximada| nomi[Nominatim]
  datos[Datos abiertos y OSM:<br/>polígonos de las zonas] -. carga inicial .-> supa
```

## 3. Contenedores

La app Android es **Kotlin Multiplatform**: un módulo `shared` con el dominio y el acceso a datos, y `androidApp` con
la interfaz. El panel web es una aplicación **React + TypeScript** aparte (ADR-17) que habla con el mismo Supabase; las
reglas que comparte con la app (transiciones de estado, prioridad) las hace cumplir el servidor en SQL.

```mermaid
flowchart TB
  subgraph shared[shared: Kotlin común]
    dom[domain: estados, prioridad, validaciones]
    repo[Repositorios]
    skt[supabase-kt sobre Ktor]
    repo --> dom
    repo --> skt
  end
  subgraph android[androidApp]
    ui[UI Compose + ViewModels] --> repo
    room[(Room: caché y cola)]
    wm[WorkManager: sincronización]
    dev[CameraX, Google Maps, FCM, ML Kit]
    cola[ReporteRepository con cola local] -->|implementa| repo
    ui --> dev
    ui --> cola
    cola --> room
    wm --> room
  end
  subgraph web[webPanel: React + TypeScript]
    uiw[Vistas + TanStack Query] --> sjs[supabase-js]
  end
  subgraph supabase[Supabase]
    auth[Auth]
    rest[PostgREST]
    rpc[Funciones RPC en SQL<br/>duplicados, ruteo, prioridad, estados]
    db[(PostgreSQL + PostGIS)]
    sto[Storage: fotos]
    hook[Trigger + pg_net]
    ef[Edge Function: notificar]
  end
  skt --> auth & rest & sto
  sjs --> auth & rest & sto
  rest --> rpc --> db
  db --> hook --> ef -->|FCM HTTP v1| fcm[FCM]
```

## 4. Flujo principal: crear un reporte

```mermaid
sequenceDiagram
  actor C as Ciudadano
  participant A as App
  participant S as Storage
  participant R as RPC (PostgreSQL)
  C->>A: Foto, ubicación y categoría
  A->>A: Comprime (2 MB máx.) y borra el EXIF
  A->>A: ML Kit sugiere la categoría y el ciudadano la confirma
  A->>R: buscar_duplicados(lat, lon, categoria)
  R-->>A: Incidentes abiertos dentro del radio y la ventana de la categoría
  alt Es el mismo problema
    C->>A: «Sí, es el mismo»
    A->>S: Sube las fotos a fotos/{uid}/
    A->>R: apoyar_incidente(cliente_id, incidente_id, fotos)
    R->>R: Crea el apoyo y un reporte de tipo apoyo con sus fotos
  else Es otro problema
    A->>S: Sube las fotos a fotos/{uid}/
    A->>R: crear_reporte(cliente_id, lat, lon, categoria, descripcion, fotos, sugerencia, confianza)
    R->>R: Zona con ST_Covers. Si cae fuera de la zona piloto, error claro
    R->>R: Entidad con reglas_ruteo. Con regla pasa a Derivado, sin regla a En revisión
    R->>R: Inserta incidente, reporte, fotos e historial
    R-->>A: Código CVK-000131
  end
  Note over A,R: Sin conexión: el reporte espera en Room y WorkManager lo reintenta.<br/>El par (usuario, cliente_id) evita duplicarlo al reintentar.
```

**Distancias en metros:** los puntos se guardan como `geography(Point, 4326)`. Con `geometry` en 4326,
`ST_DWithin(a, b, 50)` mediría 50 **grados**, no metros. Con `geography`, el 50 sí son metros y el índice GiST
funciona igual.

**Idempotencia de la sincronización:** cada reporte lleva un `cliente_id` (UUID) que se genera en el celular. La
restricción única es (`usuario_id`, `cliente_id`), así que un usuario no puede chocar con el UUID de otro. La RPC hace
`INSERT … ON CONFLICT (usuario_id, cliente_id) DO NOTHING` y, si no insertó nada, devuelve el reporte que ya existía.
Al no haber un «comprueba y después inserta», tampoco hay condición de carrera entre dos reintentos simultáneos. Si
WorkManager reintenta tres veces, se crea **un solo** reporte.

**Validaciones de la RPC:** cada ruta de foto debe empezar por `{auth.uid()}/`, existir en el bucket y pertenecer al
usuario autenticado (`owner_id`/`owner`); las rutas internas no se exponen a la entidad. Además, la categoría debe
estar activa y el usuario no debe superar el límite anti-spam (sección 11).

## 5. Estados del incidente

```mermaid
stateDiagram-v2
  state "Reportado" as Reportado
  state "En revisión" as EnRevision
  state "Derivado" as Derivado
  state "En atención" as EnAtencion
  state "Resuelto" as Resuelto
  state "Rechazado" as Rechazado
  [*] --> Reportado
  Reportado --> Derivado: hay regla de ruteo
  Reportado --> EnRevision: sin regla de ruteo
  Derivado --> EnRevision: denuncia o «no me corresponde»
  EnAtencion --> EnRevision: denuncia
  EnRevision --> Derivado: moderador asigna o restaura
  EnRevision --> Rechazado: falso, ofensivo o duplicado
  Derivado --> EnAtencion: la entidad empieza
  EnAtencion --> Resuelto: la entidad termina
  Resuelto --> EnAtencion: 3 o más «sigue igual»
  Rechazado --> [*]
```

La entidad se asigna **automáticamente** al crear el incidente (RF-06). La moderación no frena el flujo normal:
solo interviene cuando no hay regla de ruteo, cuando alguien denuncia un reporte (RF-16, en cualquier estado no
final) o cuando la entidad dice que no le corresponde.

| Transición | Quién la hace | Efecto |
|---|---|---|
| Reportado → Derivado | Sistema, dentro de `crear_reporte` | Notifica al autor |
| Reportado → En revisión | Sistema (no hay regla de ruteo) | Aparece en la cola de moderación |
| Derivado o En atención → En revisión | Sistema (con 3 denuncias pendientes de vecinos distintos, ADR-21) o la entidad | Aparece en la cola de moderación. Si lo mueve el Sistema, conserva la entidad para poder restaurarlo |
| En revisión → Derivado | Moderador | Notifica a los seguidores |
| En revisión → Rechazado | Moderador | Notifica al autor con el motivo. Si es duplicado, se llena `duplicado_de` y sus reportes pasan al incidente original |
| Derivado → En atención | Personal de la entidad asignada | Notifica a los seguidores |
| En atención → Resuelto | Personal de la entidad asignada | Pregunta «¿sigue arreglado?» a los seguidores |
| Resuelto → En atención | Sistema (3 o más verificaciones «sigue igual») | Notifica a la entidad |

Cada transición se guarda en `historial_estados`, con su fecha. Solo se puede cambiar de estado con la RPC
`cambiar_estado`, que valida esta tabla. Nadie actualiza la columna `status` directamente.

## 6. Modelo de datos

```mermaid
erDiagram
  usuarios ||--o{ reportes : envia
  usuarios ||--o{ apoyos : da
  usuarios ||--o{ denuncias : hace
  usuarios ||--o{ verificaciones : responde
  usuarios }o--o| entidades : "trabaja en"
  usuarios ||--o{ dispositivos : registra
  usuarios ||--o{ notificaciones : recibe
  zonas ||--o{ incidentes : contiene
  zonas ||--o{ reglas_ruteo : aplica
  categorias ||--o{ reglas_ruteo : aplica
  entidades ||--o{ reglas_ruteo : recibe
  categorias ||--o{ incidentes : clasifica
  entidades ||--o{ incidentes : atiende
  incidentes ||--|{ reportes : agrupa
  incidentes |o--o{ incidentes : "duplicado de"
  reportes ||--o{ fotos : tiene
  reportes ||--o{ denuncias : recibe
  incidentes ||--o{ apoyos : recibe
  incidentes ||--o{ historial_estados : registra
  incidentes ||--o{ verificaciones : recibe

  usuarios {
    uuid id PK "= auth.users.id"
    text nombre
    int zona_id FK "zona habitual, opcional"
    rol rol "ciudadano | moderador | entidad"
    int entidad_id FK "solo personal de entidad"
    boolean activo "false = desactivado, no se borra"
  }
  zonas {
    int id PK
    text nombre
    tipo_zona tipo "campus | distrito"
    text ubigeo "solo si es distrito"
    geometry geom "MultiPolygon, 4326"
  }
  categorias {
    int id PK
    text service_code UK "Open311"
    text nombre
    int peso_prioridad
    int radio_duplicado_m "vial 50, residuos 30, accesibilidad 25"
    int ventana_dias "30"
    int plazo_objetivo_dias "SLA"
    boolean activa
  }
  entidades {
    int id PK
    text nombre
    text tipo
  }
  reglas_ruteo {
    int categoria_id FK
    int zona_id FK
    int entidad_id FK
  }
  incidentes {
    uuid id PK
    text codigo UK "CVK-000124"
    int categoria_id FK
    int zona_id FK
    int entidad_id FK "nulo si no hay regla"
    uuid duplicado_de FK
    geography geom "Point, 4326"
    text direccion
    estado status
    int prioridad
    int apoyos_count
    int version "concurrencia optimista"
    timestamptz creado_en
  }
  reportes {
    uuid id PK
    uuid usuario_id FK
    uuid cliente_id "UK con usuario_id"
    uuid incidente_id FK
    tipo_reporte tipo "original | apoyo"
    text descripcion
    geography geom "Point, 4326"
    int categoria_sugerida FK "ML Kit, opcional"
    real confianza "0 a 1"
    boolean ubicacion_simulada "Android detectó GPS falso"
    timestamptz creado_en
  }
  fotos {
    uuid id PK
    uuid reporte_id FK
    text storage_path
    boolean oculta
  }
  apoyos {
    uuid usuario_id PK
    uuid incidente_id PK
    timestamptz creado_en
  }
  historial_estados {
    bigint id PK
    uuid incidente_id FK
    estado anterior
    estado nuevo
    text comentario
    uuid autor_id FK
    timestamptz creado_en
  }
  denuncias {
    uuid id PK
    uuid reporte_id FK
    uuid usuario_id FK
    text motivo
    text resolucion
    timestamptz creado_en
  }
  verificaciones {
    uuid usuario_id PK
    uuid incidente_id PK
    boolean sigue_resuelto
    timestamptz creado_en
  }
  notificaciones {
    uuid id PK
    uuid usuario_id FK
    uuid incidente_id FK
    text tipo
    boolean leida
    timestamptz creado_en
  }
  dispositivos {
    text fcm_token PK
    uuid usuario_id FK
  }
```

Restricciones que no se ven en el diagrama:
- `reportes` es única por (`usuario_id`, `cliente_id`) y `reglas_ruteo` por (`categoria_id`, `zona_id`).
- Hay índices GiST sobre `incidentes.geom`, `reportes.geom` y `zonas.geom`.
- **Zonas del piloto (seed):** «Ciudad Universitaria UNMSM» (`campus`) y «Alrededores de la Ciudad Universitaria»
  (`distrito`), con polígonos dibujados sobre OSM. Las zonas no se superponen. Para escalar a otro distrito basta
  con insertar su zona y sus reglas (RNF-08).
- `apoyos_count` lo mantiene un trigger. La app nunca lo escribe.
- El Entregable 2 nombraba una tabla `notificaciones`. Se mantiene como la bandeja de cada usuario (la pantalla de
  notificaciones), y los tokens de FCM se separan en `dispositivos`.
- Al marcar un incidente como resuelto se borran sus `verificaciones` anteriores, para que cada resolución se vote de cero.
- **Concurrencia:** `cambiar_estado(incidente_id, nuevo_estado, version_esperada)` solo aplica el cambio si
  `incidentes.version` coincide. Si dos personas de la entidad cambian el mismo incidente a la vez, la segunda recibe
  «el incidente cambió, recarga» en lugar de pisar el cambio de la primera. La `version` la incrementa un trigger en
  **cada** cambio de `status`, también en los del Sistema (ruteo y reapertura).
- **Ubicación simulada:** si Android detecta GPS falso (`Location.isMock` en API 31+, `isFromMockProvider` antes), el
  reporte se acepta, pero se marca `ubicacion_simulada = true` y va a En revisión en vez de derivarse solo. Es una
  mitigación **parcial**: un teléfono con root puede ocultar la simulación.

**Tablas de soporte** (permisos, trazabilidad y privacidad):

```mermaid
erDiagram
  usuarios ||--o{ auditoria : "actor de"
  usuarios ||--o{ comentarios : escribe
  incidentes ||--o{ comentarios : tiene
  usuarios ||--o{ consentimientos : acepta

  auditoria {
    bigint id PK
    uuid actor_id FK "nulo si fue service_role"
    text accion "rol_cambiado, cuenta_desactivada, foto_oculta, reporte_rechazado..."
    text objeto "tabla e id afectados"
    jsonb antes
    jsonb despues
    timestamptz creado_en
  }
  comentarios {
    uuid id PK
    uuid incidente_id FK
    uuid autor_id FK
    visibilidad visibilidad "publico | interno"
    text texto
    timestamptz creado_en
  }
  consentimientos {
    uuid usuario_id PK, FK
    text version_politica PK "p. ej. 2026-10"
    timestamptz aceptado_en
  }
```

- `auditoria` es **solo de inserción**: ninguna política permite `update` ni `delete`, y la llenan triggers sobre
  `usuarios` (rol, entidad, activo), `fotos` (oculta) y las transiciones a Rechazado. Solo el moderador la lee.
- `comentarios` reemplaza el texto libre de `historial_estados.comentario`. Los `publico` los ve el ciudadano; los
  `interno` solo la entidad y la moderación.
- `consentimientos` guarda qué versión de la política aceptó cada usuario. Si la política cambia, la app vuelve a
  pedir la aceptación.

**Prioridad (versión inicial, RF-09):** `prioridad = peso_prioridad × 10 + min(apoyos, 50) + días_abierto × 2`,
más **+20 si se superó** `plazo_objetivo_dias`. La fórmula vive en `shared/domain` (la usan la app y el panel para
ordenar) y en SQL, para que el servidor no dependa de lo que calcule el cliente. Las pruebas de ambos lados usan los
mismos casos.
Se recalcula con un trigger cada vez que hay un apoyo, y una vez al día con `pg_cron`. Los pesos están en
`categorias`, así que se pueden ajustar sin tocar código (RNF-08).

**Qué usa la app para ordenar (Sprint 2):** la lista ordena con la fórmula de `shared/domain` y **ignora** el campo
`prioridad` que devuelve `listar_incidentes_publicos`. El valor guardado solo decide cuáles 200 filas devuelve la RPC
(las de mayor prioridad); mientras no exista el recálculo diario con `pg_cron`, ese valor puede estar
desactualizado. Los días abiertos son **días de calendario en America/Lima** (UTC−5, sin horario de verano), igual
que en SQL, y nunca son negativos.

**Tiempo promedio de atención (RF-14):** va desde la creación del incidente (`incidentes.creado_en`) hasta su
última entrada «Resuelto» en `historial_estados`, en días de calendario de America/Lima, y solo cuenta los incidentes
que siguen resueltos. Con ese mismo dato se calcula el **porcentaje atendido dentro del plazo**: los incidentes
resueltos en `plazo_objetivo_dias` o menos, divididos entre los resueltos. Es el indicador que más le sirve a una
entidad (B2G). El cálculo vive en una sola función, `private.incidentes_indicadores`, que usan el panel
(`indicadores_panel`) y la pantalla pública Transparencia (`indicadores_publicos`, ADR-23).

## 7. Permisos por rol

El modelo es **rol + entidad**, no permisos individuales por usuario: es más fácil de razonar, de probar y de auditar.

### 7.1 Qué puede hacer cada rol

| Rol | Puede | No puede |
|---|---|---|
| **Anónimo** | Ver incidentes e indicadores públicos | Ver quién reportó, escribir, cambiar estados |
| **Ciudadano** | Reportar, apoyar, verificar, denunciar, ver sus reportes, editar su perfil, eliminar su cuenta | Cambiar estados, ver datos de otros, moderar |
| **Personal de entidad** | Ver los incidentes **de su entidad**, cambiar los estados que le permite §5, comentar, ver los indicadores de su entidad | Ver o tocar otra entidad, moderar, cambiar roles |
| **Moderador** | Revisar denuncias, ocultar fotos, rechazar, marcar duplicados, devolver a Derivado, leer la auditoría | Cambiar estados operativos de la entidad (En atención, Resuelto), gestionar entidades o roles |
| **Sistema** | RPC y triggers (ruteo, prioridad, reapertura) | Ser usado por una persona |
| **Admin del sistema** (fuera de la app) | Crear entidades, zonas y categorías, asignar roles | Existir como pantalla: se hace con el dashboard de Supabase o SQL con `service_role` |

Por eso el enum `Rol` de `shared/domain` tiene CIUDADANO, MODERADOR, ENTIDAD y SISTEMA, pero no ADMIN: el admin
nunca usa la app.

### 7.2 Decisiones de cuentas (MVP)

1. **Una entidad por usuario** (`usuarios.entidad_id`). Si en el futuro alguien trabaja para dos entidades, se crea
   la tabla `usuarios_entidades`.
2. **Un rol por usuario.** La misma persona no puede ser moderadora y personal de entidad a la vez; si hiciera falta,
   tendría dos cuentas.
3. **Las cuentas de entidad y de moderador se crean a mano**, con el runbook de [despliegue.md](despliegue.md). El
   autorregistro siempre crea ciudadanos.
4. **Los roles solo se cambian con `service_role`** (dashboard o SQL), nunca desde la app, y cada cambio queda en
   `auditoria`.
5. **Quien sale de una entidad se desactiva** (`activo = false`). No se borra, porque su historial de cambios debe
   seguir existiendo. Un usuario inactivo no pasa ninguna política.
6. **El ciudadano puede eliminar su cuenta** (Ley 29733) con la RPC `eliminar_mi_cuenta()` (`security definer`):
   - Anonimiza su fila de `usuarios` (nombre y correo fuera, `activo = false`) y después borra su usuario de
     `auth.users`.
   - La fila de `usuarios` queda como **lápida anónima**: por eso `usuarios.id` **no** tiene una clave foránea con
     `on delete cascade` hacia `auth.users`. Si la tuviera, al borrar la cuenta se borrarían en cascada sus reportes y
     apoyos, que deben conservarse porque forman parte de incidentes públicos y de los indicadores.
   - Las fotos de sus reportes se conservan, porque no lo identifican (no tienen EXIF ni autor visible). Si pide
     borrarlas, moderación las oculta y las elimina del bucket.
   - Para las solicitudes por otro canal existe `eliminar_cuenta(usuario_id)`, ejecutable solo por `service_role` o
     `postgres` (el runbook de [despliegue.md](despliegue.md)), porque `auth.uid()` no sirve fuera de una sesión.

**MFA:** los moderadores y el personal de entidad pueden activar el doble factor (TOTP), y se les recomienda.
Es **opcional hasta activarlo** (ADR-27): quien tiene un factor verificado solo entra con `aal2`; quien no tiene
ninguno entra con `aal1`. `private.mfa_satisfecho()` devuelve si la sesión cumple esa regla y se exige de dos formas:
- Una política **restrictiva** en las tablas que usan, con la condición
  `private.rol_actual() = 'ciudadano' or private.mfa_satisfecho()`, para que no deje fuera a los ciudadanos.
- Una comprobación de `private.mfa_satisfecho()` **dentro** de `cambiar_estado` y de las RPC del panel y de
  moderación (`private.exigir_panel`), porque una función `security definer` no pasa por el RLS.

Las políticas nacieron en `20261022180000_mfa_restrictivo.sql`; la regla vigente está en
`20261213130000_mfa_opcional.sql` y se prueba en `supabase/tests/02_mfa.sql`.
`supabase/config.toml` activa TOTP solo en el entorno **local**: en Supabase Cloud el MFA se activa en el panel del
proyecto (Authentication). El plan gratuito incluye el MFA básico (TOTP); solo el MFA por teléfono es de pago y no
se usa (según <https://supabase.com/pricing>, comprobado el 2026-10-22). Sin TOTP activo en el proyecto, moderación
y entidad no pueden activar el segundo factor y entran solo con contraseña.

### 7.3 Cómo se aplica

RLS decide **qué filas** ve cada uno, pero no puede ocultar columnas. Además, en PostgreSQL una vista **se salta el
RLS** de sus tablas, salvo que se cree con `security_invoker = true`. Por eso:

1. **Lectura pública con RPC, no con vistas.** `listar_incidentes_publicos(zona, filtros)` e
   `historial_publico(incidente)` son `security definer`, devuelven solo columnas seguras (sin `usuario_id` ni
   `autor_id`), filtran lo rechazado y lo oculto y se pueden ejecutar como `anon`. Una vista con
   `security_invoker = true` no sirve aquí: el anónimo no tiene política sobre `incidentes` y el mapa saldría vacío.
2. **Vistas internas con `security_invoker = true`.** Por ejemplo, `reportes_entidad` (sin `usuario_id`), que
   respeta el RLS por `entidad_id`.
3. **RPC** para todas las escrituras con reglas de negocio.
4. **Un trigger** en `usuarios` impide cambiar `rol`, `entidad_id` y `activo` salvo que lo haga `service_role` o el
   rol `postgres` (el que usa el SQL Editor del dashboard). Así nadie se da a sí mismo el rol de moderador desde la app.

L = leer, E = escribir, «RPC» = solo a través de una función que valida las reglas.

| Recurso | Anónimo | Ciudadano | Personal de entidad | Moderador |
|---|---|---|---|---|
| Incidentes públicos (RPC) | L | L | L | L |
| Historial público (RPC) | L | L | L | L |
| Indicadores públicos por Zona (RPC `indicadores_publicos`, ADR-23) | L | L | L | L |
| `incidentes` (tabla) | — | E vía RPC | L los de su entidad; cambia estado vía RPC | L; cambia estado vía RPC |
| `reportes` | — | L los propios; E vía RPC | L vía `reportes_entidad` | L |
| `fotos` (URL firmada con el JWT propio, ADR-19) | L si no está oculta ni el incidente rechazado | Igual, más las propias; E en su carpeta `{uid}/` | L las no ocultas de su entidad | L todas; puede ocultarlas (`ocultar_foto`) |
| `apoyos` | — | E vía RPC y borrar el propio | — | L |
| `denuncias` | — | E | — | L y E |
| `verificaciones` | — | E la propia (si sigue el incidente) | — | L |
| `notificaciones` | — | L y marcar como leída las propias | — | — |
| `usuarios` | — | L y E la propia fila (`nombre`, `zona_id`); eliminar vía RPC | L la propia | L |
| `comentarios` | `publico` vía la RPC `comentarios_publicos(incidente)` | L los `publico` | L y E en su entidad (`publico` o `interno`) | L |
| `auditoria` | — | — | — | L |
| `consentimientos` | — | L y E los propios | L y E los propios | L y E los propios |
| `categorias`, `zonas`, `entidades` | L | L | L | L |

Las políticas del personal de entidad comparan siempre `incidentes.entidad_id = (select entidad_id from usuarios
where id = auth.uid())`. Las pruebas pgTAP crean dos entidades (A y B) y comprueban que el personal de A **no** ve ni
cambia nada de B.

**Reglas para las funciones `security definer`** (las que se ejecutan con permisos de su dueño):
- Todas declaran `set search_path = ''` y usan nombres completos (`public.incidentes`). Así nadie puede colarles una
  tabla falsa por el `search_path`.
- Después de crearlas se hace `revoke execute … from public, anon` y se da `grant execute` solo a `authenticated`, o
  también a `anon` en las de lectura pública. Por defecto, PostgreSQL deja ejecutar cualquier función a todo el mundo.
- `private.rol_actual()` también es `security definer` y `stable`: lee `usuarios.rol` sin pasar por RLS, lo que evita la
  recursión infinita de una política de `usuarios` que se consulta a sí misma.
- El rol **siempre** sale de la tabla `usuarios`, nunca de `user_metadata` del token, porque ese campo lo puede editar
  el propio usuario.

## 8. Estructura de módulos (Kotlin Multiplatform)

Un proyecto Gradle en la raíz del repo con dos módulos (`shared` y `androidApp`, ADR-9) y, aparte, el panel web como
proyecto de Node en `webPanel/` (ADR-17):

```
app-civika/
├─ settings.gradle.kts, build.gradle.kts, gradle/libs.versions.toml
├─ shared/                       Kotlin común: lo que no depende de la pantalla
│  └─ src/
│     ├─ commonMain/pe/civika/shared/
│     │  ├─ domain/              Incidente, Estado, Categoria, TransicionesEstado, Prioridad, Validaciones
│     │  ├─ data/                IncidenteRepository (interfaz), implementación con supabase-kt, Fake…
│     │  └─ di/                  módulos de Koin compartidos
│     ├─ commonTest/             kotlin.test: estados, prioridad, validaciones, repos fake (corre en JVM)
│     └─ androidMain/            motor Ktor OkHttp y lo específico de Android
├─ androidApp/                   App del ciudadano
│  └─ src/main/kotlin/pe/civika/app/
│     ├─ ui/theme/  ui/components/   tokens de docs/diseno y SenalEstado, BotonPrincipal…
│     ├─ feature/auth/ home/ mapa/ reporte/ incidente/ perfil/ notificaciones/
│     │     (cada una con Screen.kt, ViewModel.kt y UiState.kt)
│     ├─ local/                  Room: cola de reportes pendientes y caché
│     ├─ sync/                   ReporteSyncWorker (WorkManager)
│     ├─ device/                 CameraX, ubicación, Google Maps, FCM, ML Kit
│     └─ di/                     módulos de Koin de Android
├─ webPanel/                     Panel de la entidad y la moderación (React + Vite + TypeScript)
│  └─ src/                       sesión con MFA, incidentes, moderación e indicadores
└─ supabase/                     migraciones SQL, seed, pruebas pgTAP y edge functions (`functions/notificar`)
```

Reglas:
- **Lo que es regla de negocio va en `shared/domain`**, sin dependencias de Android ni del navegador. Por ejemplo:
  qué transición de estado está permitida, la fórmula de prioridad o la validación de una descripción.
- Los ViewModels viven en cada app, porque las pantallas son distintas, y solo hablan con las interfaces de `shared/data`.
- Cada repositorio tiene una implementación `Fake…` en `shared`, para avanzar sin backend y para los tests.
- Room, CameraX, Google Maps, WorkManager, FCM y ML Kit son solo de Android y no entran en `shared`.
- El tema visual del panel reutiliza los mismos tokens de `docs/diseno/direccion-visual.md`, como variables CSS.
- El panel no importa `shared`: lo que debe coincidir entre la app y el panel (transiciones, prioridad, permisos) lo
  decide el servidor en las RPC, y el panel solo lo refleja en la interfaz.

## 9. Entornos

| Entorno | Para qué | Cómo |
|---|---|---|
| **Local** | Desarrollo diario | `supabase start` (requiere Docker). El emulador de Android llega a la máquina en `http://10.0.2.2:54321` |
| **Demo** | Presentaciones y pruebas con usuarios | Un proyecto de Supabase en la nube, que solo Pieers despliega con `supabase db push` |

- Las migraciones de `supabase/migrations/` son la única forma de cambiar el esquema. Nadie lo edita a mano en el dashboard.
- `supabase/seed.sql` carga las categorías (con radios y plazos), las entidades del piloto (ADR-12) y los polígonos de
  las dos zonas del piloto.
- **Keep-alive:** el plan gratis de Supabase pausa el proyecto tras 7 días sin actividad. Una GitHub Action semanal
  hace una consulta liviana al entorno demo, y antes de cada presentación se comprueba que esté activo (ADR-14).
- La URL y la clave `anon` de Supabase no se suben al repo. Android las lee de `local.properties` (o de las variables
  de entorno `SUPABASE_URL` y `SUPABASE_ANON_KEY` en el CI) y las recibe por `BuildConfig`; sin ellas arranca en modo
  demostración con los repositorios fake. El panel las lee de `webPanel/.env.local` (`VITE_SUPABASE_URL` y
  `VITE_SUPABASE_ANON_KEY`) o de las variables del proyecto en Vercel. Las plantillas son `local.properties.example`,
  `webPanel/.env.example` y `supabase/functions/.env.example`; la lista completa está en
  [despliegue.md](despliegue.md).

## 10. Estrategia de pruebas

| Nivel | Herramienta | Qué se prueba |
|---|---|---|
| Dominio | `kotlin.test` + kotlinx-coroutines-test en `shared/commonTest` (corre en JVM y Wasm) | Reglas puras: estados permitidos, prioridad, plazo vencido y formato del código |
| ViewModel | Turbine + repositorios fake | Que cada acción produzca el `UiState` correcto |
| Datos locales | Room en memoria | DAOs, la cola de reportes pendientes y que cada migración de Room conserve la cola |
| E2E Android | Compose UI Test sobre Robolectric (`androidApp/src/test/.../e2e`), sin emulador | La app completa en modo demostración con la navegación real. Hoy: iniciar sesión, reportar y ver el reporte en «Mis reportes» y su detalle; el reporte sin señal que se envía al volver la red; el detalle sin cuenta; Home y el mapa sin señal con la copia guardada. Cada función nueva agrega el suyo |
| Base de datos | pgTAP (`supabase test db`) | `buscar_duplicados` (en metros), `crear_reporte` (idempotencia, fuera de zona y sin regla), `cambiar_estado` (roles y `version`), RLS con entidades A y B, el trigger que protege `rol` y la RPC pública sin columnas sensibles |
| Panel (lógica) | Vitest + Testing Library en `webPanel` | Filtros, plazos en America/Lima, transiciones por rol y mensajes de error |
| E2E panel | Playwright sobre el panel, con selectores por rol y texto (es HTML normal) | Login con MFA, cambio de estado, comentarios y moderación |
| Rendimiento | Chrome DevTools (Lighthouse) | Peso del bundle y tiempo hasta la primera pantalla |

El CI (GitHub Actions) ejecuta en cada PR los tests de `shared` (`allTests`), el lint y los tests de `androidApp`,
`supabase test db`, el test de Deno de la Edge Function `notificar` y, en `webPanel`, `typecheck`, `lint`, `test` y
`build`. Los E2E de Android corren con las pruebas unitarias de la app, en cada PR que toca código (ADR-15).

### Cómo escribir un E2E de Android

Los E2E viven en `androidApp/src/test/kotlin/pe/civika/app/e2e/` y corren con
`./gradlew :androidApp:testDebugUnitTest` (uno solo: `--tests 'pe.civika.app.e2e.ReportarE2ETest'`).

- **`PruebaE2E`**: la clase base. Pone Robolectric con la `Application` de prueba y una pantalla de celular común,
  abre la app con `arrancarApp()` y la cierra al terminar (también detiene Koin). Trae los gestos de una persona:
  `tocar(texto o descripción)`, `escribir(etiqueta, valor)`, `esperarTexto(texto)` y `esperar(matcher)`, y pasos que
  se repiten: `iniciarSesionDesdeBienvenida()`, `abrirReporte()`, `completarReporte(categoría, descripción)` y
  `elegirFotoDeGaleria()`.
- **`MundoDemo`** (`mundo` en la prueba): lo que el test controla. Los mismos `Fake…` del modo demostración sobre
  un `DatosDemo` (sin la pausa de 350 ms), una **red simulada** (`mundo.red.cortar()` / `restablecer()`: sin red los
  repositorios lanzan `ErrorCivika.SinConexion`, como los reales), el GPS (`mundo.ubicacion`), las fotos, los ajustes,
  la base de Room en memoria y la cola, que corre el `ReporteSyncWorker` real cuando hay red. `mundo.iniciarSesion()`
  arranca con la sesión ya iniciada.
- **`CivikaAppPrueba`**: la misma `CivikaApplication`, siempre en modo demostración, con el módulo de Koin del mundo al
  final para reemplazar lo que toca la red o el dispositivo. Si una función nueva agrega un contrato del dispositivo
  (por ejemplo, el clasificador de ML Kit), su `Fake…` se registra en `MundoDemo.modulo()`. La copia sin conexión
  (`mundo.cache`) es la de Room sobre la base en memoria: el test puede dejar guardada una lista «de hace X min».
  Si un repositorio gana una operación, el decorador de `RedSimulada.kt` deja de compilar hasta que se decide si
  necesita red.

Reglas:
- Se busca lo que ve una persona: textos de `strings.xml` (con `texto(R.string.…)`) o las descripciones de TalkBack.
  Un `testTag` solo si no hay otra forma.
- Nada de `Thread.sleep`: se espera a que aparezca algo con `esperarTexto` o `esperar`.
- Lo que Robolectric no puede hacer (la cámara, el mapa de Google, el push y el selector de fotos real) se sustituye
  en el borde, nunca en la lógica: el selector se responde con `elegirFotoDeGaleria()` y la ubicación sale del centro
  del mapa o de `mundo.ubicacion`.

Ejemplo mínimo (es `ExplorarE2ETest`, que corre en el CI):

```kotlin
class ExplorarE2ETest : PruebaE2E() {
    @Test
    fun sinCuentaSeAbreElDetalleDeUnIncidenteDesdeInicio() {
        arrancarApp()
        tocar(texto(R.string.explorar_sin_cuenta))
        tocar("Bache profundo en la pista")
        esperarTexto(texto(R.string.linea_derivado_a, RuteoDemo.MUNICIPALIDAD.nombreCorto))
    }
}
```

**Los permisos se prueban en la base de datos, no en la interfaz.** Esconder un botón no es seguridad: lo que impide
que el personal de la entidad A cambie un incidente de B es el RLS, y eso lo prueba pgTAP.

## 11. Seguridad y privacidad

- **Anti-spam:** `crear_reporte` acepta como máximo 10 reportes por usuario por hora y responde con un error claro si
  se supera.
- **Fotos:** en el celular se comprimen y se vuelven a codificar, lo que **borra el EXIF** (incluido el GPS de la
  cámara, que podría delatar el domicilio). El servidor no confía en eso: el bucket tiene `file_size_limit` de 2 MB y
  `allowed_mime_types` solo `image/jpeg` e `image/webp`.
- **Storage:** el bucket `fotos` es privado. La RPC `fotos_incidente` devuelve las rutas visibles y el cliente pide
  las URLs firmadas (10 minutos) con su propio JWT; una política de `select` en `storage.objects` decide qué puede
  firmar cada uno (ADR-19) y deja fuera las fotos con `oculta = true`. Una URL ya entregada puede seguir funcionando
  hasta 10 minutos después de ocultar la foto; para una foto grave, el moderador la borra del bucket. La ruta contiene
  el `uid` del autor (un identificador sin nombre ni correo): es la limitación aceptada de esta opción.
- **Claves:** la app y el panel solo usan la clave `anon`. La `service_role` vive solo en los secretos de las Edge
  Functions.
- **Datos personales (RNF-05):** el mapa público nunca muestra quién reportó. Se pide consentimiento al registrarse,
  y ese texto avisa que la ubicación se envía a Nominatim (OpenStreetMap) para obtener la dirección. Se guarda solo
  lo necesario: nombre, correo y zona habitual (opcional).
- **No es un canal de emergencias:** la app lo recuerda en la bienvenida y en el flujo de reporte.
- **Registro:** captcha en el formulario (Supabase admite Turnstile y hCaptcha) y **correo verificado** para poder
  reportar. Los límites de Auth de Supabase frenan los intentos masivos de inicio de sesión.
- **Ubicación pública redondeada:** las RPC públicas devuelven coordenadas redondeadas (unos 10 m), suficiente para el
  mapa y sin precisión de domicilio. La ubicación exacta solo la ven la entidad y la moderación.
- **Indicadores sin conteos pequeños:** si una zona y categoría tiene menos de 5 incidentes en el periodo, el
  indicador se muestra como «menos de 5», para que no se pueda inferir quién reportó.
- **Fechas:** se guardan en UTC (`timestamptz`) y los cálculos de «días abierto», plazos e indicadores se hacen en
  `America/Lima`. Si no, un reporte de las 9 p. m. cuenta como del día siguiente.
- **Compatibilidad de versiones:** un APK viejo instalado en un celular debe seguir funcionando cuando el esquema
  cambia. Para agregar datos a una RPC que usa la app, los parámetros nuevos van **al final y con `default`**, y se
  borra la firma anterior en vez de sobrecargarla (con dos firmas, PostgREST no sabe cuál usar: error PGRST203); así
  lo hizo `crear_reporte` con la Sugerencia de categoría (ADR-13). Si un cambio rompe el contrato (quitar o cambiar
  el tipo de un parámetro o de la respuesta), se crea una RPC con sufijo (`crear_reporte_v2`) y la anterior se retira
  solo cuando nadie la usa.
- **Permisos de Android:** cámara y ubicación se piden en el momento de usarlas, no al abrir la app. Las
  notificaciones (Android 13+) se piden después del primer reporte, explicando para qué sirven. Las fotos de la
  galería se eligen con el **Photo Picker**, que no necesita permiso de almacenamiento.

## 12. Decisiones (ADR)

Cada decisión registra el contexto, lo que se decidió y lo que implica. Si se cambia una, se añade una nueva que la
reemplace; no se borra la anterior.

### ADR-1. Supabase como backend
- **Contexto:** hay 8 semanas y 5 personas; un backend propio (Spring Boot) consumiría el tiempo en infraestructura.
- **Decisión:** usar Supabase (Postgres, Auth, Storage y Edge Functions), como ya dice el Entregable 2.
- **Consecuencias:** la lógica de negocio vive en SQL y en RLS, que tienen que revisarse con el mismo cuidado que el
  código. Migrar después es posible porque, en el fondo, todo es PostgreSQL estándar.

### ADR-2. Lógica geoespacial en funciones RPC de SQL
- **Contexto:** los duplicados, el ruteo y la prioridad necesitan PostGIS y deben ser atómicos.
- **Decisión:** programarlos como funciones de PostgreSQL. Las Edge Functions quedan solo para integraciones externas (FCM).
- **Consecuencias:** una sola transacción y menos viajes por red. Las funciones se prueban con pgTAP y siguen las
  reglas de `security definer` de la sección 7.

### ADR-3. Mapa con MapLibre y teselas de OpenFreeMap
- **Estado:** el mapa de la app Android y el del panel web fueron **reemplazados por el ADR-22** (Google Maps). Sigue
  vigente la parte de Nominatim.
- **Contexto:** la política de uso de `tile.openstreetmap.org` no permite que lo use una app con tráfico real, y
  Google Maps exige una API key de pago.
- **Decisión:** MapLibre Native para Android, con teselas vectoriales de OpenFreeMap (gratis y sin API key). Para la
  geocodificación inversa se usa la instancia pública de Nominatim, solo una vez por reporte confirmado, con un
  User-Agent propio (`Civika/0.1 (contacto del proyecto)`), un máximo de 1 consulta por segundo y caché en Room.
- **Consecuencias:** hay que mostrar la atribución «OpenFreeMap © OpenMapTiles Data from OpenStreetMap». La instancia
  pública de Nominatim no está pensada para mucho tráfico: si la app crece, se pasa a una instancia propia o a un
  proveedor de pago. Si OpenFreeMap fallara, se cambia la URL del estilo a otro proveedor, como MapTiler, que sí pide
  API key, sin tocar el resto del código.

### ADR-4. Un solo módulo `:app` con paquetes por funcionalidad
- **Estado:** reemplazado por el ADR-9.
- **Contexto:** separar en varios módulos mejora el tiempo de compilación en equipos grandes, pero añade
  configuración de Gradle.
- **Decisión:** usar un solo módulo con la estructura de la sección 8.
- **Consecuencias:** se empieza más rápido. Hay que mantener la disciplina de que los ViewModels solo usen interfaces.

### ADR-5. supabase-kt como cliente y Retrofit para APIs externas
- **Estado:** actualizado por el ADR-11.
- **Contexto:** supabase-kt ya resuelve la autenticación, la renovación del token, Storage y las llamadas RPC.
- **Decisión:** usar supabase-kt para todo lo de Supabase, y Retrofit para APIs externas como Nominatim, tal como
  prevé el Entregable 2.
- **Consecuencias:** se valida en el Sprint 1 revisando con context7 la versión vigente de supabase-kt y su
  compatibilidad con Ktor y Android.

### ADR-6. Envío sin conexión con cola local e idempotencia
- **Contexto:** RF-15 y RNF-11 piden que un reporte no se pierda si no hay señal.
- **Decisión:** primero se guarda en Room y después lo envía WorkManager, con un `cliente_id` generado en el celular
  y único por usuario.
- **Consecuencias:** se tolera que WorkManager reintente sin crear duplicados, y la UI muestra el estado «Pendiente de
  envío».

### ADR-7. Notificaciones mediante Database Webhook, Edge Function y FCM
- **Estado:** actualizado por el ADR-20 (quién escribe la bandeja y cómo se llama a la función).
- **Contexto:** cada cambio de estado debe avisar a los seguidores del incidente (RF-11).
- **Decisión:** un webhook sobre el `INSERT` en `historial_estados` llama a la Edge Function `notificar`, que guarda
  la notificación en `notificaciones`, busca los tokens de los seguidores en `dispositivos` y envía con FCM HTTP v1.
- **Consecuencias:** las credenciales de Firebase viven solo en los secretos de la Edge Function. Si FCM falla, el
  cambio de estado ya quedó guardado igual, porque la notificación no bloquea la transacción.

### ADR-8. Ruteo automático y moderación por excepción
- **Contexto:** RF-06 pide asignar la entidad automáticamente. Si todo reporte esperara a un moderador, el flujo se
  frenaría.
- **Decisión:** `crear_reporte` deriva el incidente en el acto cuando hay regla de ruteo. La moderación revisa solo lo
  que no tiene regla, lo denunciado y lo que la entidad rechaza.
- **Consecuencias:** un reporte falso puede quedar visible hasta que alguien lo denuncie. Lo mitigan el límite
  anti-spam, las denuncias y la posibilidad de ocultar fotos.

### ADR-9. Kotlin Multiplatform: `shared`, `androidApp` y `webPanel`
- **Estado:** vigente para `shared` y `androidApp`; la parte del panel (Compose Web sobre Wasm) la reemplaza el ADR-17.
- **Contexto:** el enunciado del curso exige un proyecto en «Kotlin, sus librerías y marcos de trabajo», y el panel
  estaba planeado en TypeScript. Además, las reglas de negocio (estados, prioridad, validaciones) se iban a escribir
  dos veces.
- **Decisión:** un proyecto KMP con un módulo `shared` (dominio y datos) que usan la app Android y un panel web en
  Compose Multiplatform sobre Kotlin/Wasm. Reemplaza al ADR-4 y a la idea de un panel en Vite + TypeScript.
- **Consecuencias:** todo el cliente es Kotlin y las reglas se prueban una sola vez. Riesgo: Compose para web está en
  **Beta** (verificado con context7, octubre de 2026). Se acepta porque el panel es interno, sencillo y no necesita
  SEO. Si un componente falla, como un `TextField`, se simplifica esa pantalla.

### ADR-10. Koin para la inyección de dependencias
- **Contexto:** Hilt genera código específico de Android y no funciona en Wasm.
- **Decisión:** usar Koin, que es multiplataforma y se integra con Compose y los ViewModels.
- **Consecuencias:** las dependencias se resuelven al ejecutar y no al compilar, así que un módulo mal declarado falla
  al abrir la app. Se mitiga con `verify()` de koin-test, que usa reflexión y solo existe en JVM y Android: se ejecuta
  en las pruebas de `androidApp` y en `shared/androidUnitTest`. En el panel (Wasm) se cubre con una prueba que
  arranca Koin y resuelve cada ViewModel.

### ADR-11. supabase-kt como cliente único en `shared`
- **Contexto:** con KMP, el cliente HTTP debe funcionar en Android y en Wasm. Según context7, supabase-kt soporta ambos.
- **Decisión:** supabase-kt sobre Ktor (OkHttp en Android, Js en web) para Auth, PostgREST, Storage y RPC. Nominatim
  se consulta con el mismo cliente Ktor. Retrofit ya no hace falta.
- **Consecuencias:** un solo stack de red, que se configura una vez en `shared`. Las versiones de supabase-kt, Ktor y
  Kotlin deben ser compatibles entre sí; se fijan en `libs.versions.toml` después de revisarlas con context7.

### ADR-12. Zona piloto: Ciudad Universitaria de la UNMSM
- **Contexto:** el entregable decía «una zona piloto de Lima» sin concretar, y para las pruebas de usabilidad hacen
  falta usuarios reales cerca.
- **Decisión:** el piloto es el campus de la Ciudad Universitaria y sus alrededores, modelados como dos `zonas`. La
  tabla `distritos` se generaliza a `zonas` (campus o distrito). Las entidades llevan los **nombres de las
  instituciones reales responsables**, investigados con fuentes oficiales (actualizado el 13-dic; antes eran
  entidades «simuladas»):
  - Campus, las 7 categorías: **Universidad Nacional Mayor de San Marcos** (corto «UNMSM»).
  - Alrededores, pistas y veredas, residuos, accesibilidad, parques y señalización: **Municipalidad Metropolitana de
    Lima** («Municipalidad de Lima»). El «Servicio de limpieza pública (simulado)» desaparece: sus reglas y sus
    incidentes pasan a la municipalidad.
  - Alrededores, alumbrado público: **Pluz Energía Perú** («Pluz Energía»), la distribuidora eléctrica de la zona.
  - Alrededores, agua y desagüe: **Servicio de Agua Potable y Alcantarillado de Lima (Sedapal)** («Sedapal»).

  Cívika **no tiene convenio** con ninguna y ninguna recibe los reportes: no hay integración real. Por eso, donde la
  app muestra la entidad que atiende (paso 3 del reporte y detalle del problema), un ícono «i» abre el aviso «Piloto
  académico: esta entidad aún no recibe los reportes de Cívika.». El panel no lleva el aviso: lo usa el personal.
- **Consecuencias:** los estudiantes pueden probar con problemas reales del campus y ven a quién le correspondería
  atenderlos, sin que la app prometa una atención que no existe. La Zona «Alrededores» cruza Cercado de Lima, San
  Miguel, Bellavista y Callao, así que la entidad municipal es **aproximada**: la Municipalidad Metropolitana de Lima
  no atiende todo ese territorio (Callao y Bellavista son de otra provincia, y cada distrito tiene su municipalidad).
  Mejora futura: dividir la Zona por distrito, con una regla de ruteo por municipalidad distrital. Para escalar a un
  distrito basta con insertar su zona y sus reglas de ruteo (RNF-08). Los nombres se cambian por migración
  idempotente que busca las entidades por nombre, así que llega igual a local y a producción.

### ADR-13. Sugerencia de categoría con ML Kit en el celular
- **Contexto:** el enunciado pide un proyecto disruptivo, y el RNF-01 pide reportar en menos de un minuto.
- **Decisión:** al tomar la foto, ML Kit Image Labeling (gratis, sin conexión y sin API key) propone una categoría y el
  ciudadano la confirma o la cambia. Se guardan `categoria_sugerida` y `confianza` para medir cuánto acierta. Es un
  extra del Sprint 4.
- **Cómo:** se usa el **modelo base** de Image Labeling **empaquetado en la app** (`com.google.mlkit:image-labeling`),
  no la variante de Google Play Services, que descarga el modelo la primera vez y fallaría sin señal. La app lo envuelve
  en el contrato `ClasificadorImagen` (`device/`), que recibe la foto ya guardada y devuelve etiquetas con su
  confianza; las pruebas usan un `FakeClasificadorImagen`. La función pura `sugerirCategoria` de
  `shared/domain/SugerenciaCategoria.kt` traduce esas etiquetas a un `service_code` del seed (`vial`, `residuos`,
  `accesibilidad`) con la tabla `ETIQUETAS_POR_CATEGORIA` y devuelve la categoría con mayor confianza solo si llega a
  0,6. Si ninguna etiqueta encaja, la mejor no llega a 0,6 o dos categorías empatan arriba, no hay sugerencia. El
  ViewModel del reporte traduce ese `service_code` al id con las categorías activas que ya cargó (`categoria_sugerida`
  guarda el id), así que una categoría desactivada nunca se sugiere.
- **Interfaz:** la sugerencia se calcula con la primera foto del reporte y aparece como un chip con su porcentaje en
  el paso de categoría. Tocarlo la selecciona; si no lo toca, no cambia nada.
- **Registro:** `crear_reporte` recibe dos parámetros opcionales al final, `p_categoria_sugerida` (id) y
  `p_confianza` (0 a 1), y los guarda en `reportes.categoria_sugerida` y `reportes.confianza`. Se guarda la categoría
  **sugerida**, aunque el ciudadano elija otra; la elegida es la del incidente. La sugerencia viaja en `ReporteNuevo` y
  en la cola de Room como `SugerenciaRegistrada` (id y confianza juntos, con la confianza de 0 a 1; en Room siguen
  siendo dos columnas), así que un reporte hecho sin señal también la registra. Un apoyo («es el mismo problema») no la
  lleva, y si el ciudadano envía antes de que termine la clasificación, el reporte sale sin ella. Es un extra: si llega incompleta o
  inválida (sin confianza, categoría inexistente o desactivada, o confianza fuera de 0 a 1) se guardan las dos
  columnas nulas y el reporte se crea igual. Sin sugerencia (chip oculto o APK viejo), ambas quedan nulas. Los
  reportes anteriores a la migración `sugerencia_en_crear_reporte` tienen en `categoria_sugerida` la categoría
  elegida y `confianza` nula; no se borraron porque, si `marcar_duplicado` movió el reporte, es el único rastro de lo
  que eligió el autor.
- **Medición del acierto:** se corre en el SQL Editor del proyecto (como `postgres`) y cuenta solo los reportes con
  sugerencia (los que tienen `confianza`). Si `pct_acierto` queda por debajo de 60 con una muestra razonable, se apaga
  la función con el flag (ver Consecuencias).

  ```sql
  select
      count(*) as con_sugerencia,
      count(*) filter (where r.categoria_sugerida = i.categoria_id) as aciertos,
      round(100.0 * count(*) filter (where r.categoria_sugerida = i.categoria_id) / nullif(count(*), 0), 1)
          as pct_acierto
  from public.reportes r
  join public.incidentes i on i.id = r.incidente_id   -- la categoría elegida es la del incidente
  where r.categoria_sugerida is not null
    and r.confianza is not null;
  ```

  Para ver en qué categoría falla, se agrupa por `r.categoria_sugerida`. Los reportes en los que no salió chip no
  cuentan: el acierto mide las sugerencias que sí se mostraron. No se filtra por `tipo`: si moderación marca el
  incidente como duplicado, `marcar_duplicado` pasa su reporte al original como `apoyo`, y desde entonces se compara
  con la categoría del original (casi siempre la misma, porque es el mismo problema).
- **Consecuencias:** el modelo base reconoce etiquetas genéricas en inglés (por ejemplo, `Road`, `Junk` o `Stairs`),
  no «bache» ni «rampa»: la tabla solo usa etiquetas que existen en su mapa y se afina con las fotos del ensayo. El
  modelo empaquetado suma unos MB al APK. Si en las pruebas acierta menos del 60 %, la sugerencia se apaga con un
  flag de compilación: `civika.sugerenciaCategoria=false` en `gradle.properties` (o `-Pcivika.sugerenciaCategoria=false`
  al compilar; por defecto, `true`). Llega a `BuildConfig.SUGERENCIA_CATEGORIA` y, por Koin, a `FlagsApp`, que recibe
  `ReporteViewModel`: apagado, no clasifica la foto, no muestra el chip (tampoco el de un borrador guardado) y el
  reporte sale sin sugerencia (columnas nulas). Se apaga en el siguiente APK (el release toma `gradle.properties`), no
  en los ya instalados; ML Kit sigue empaquetado. No se envía ninguna foto a un servicio externo: la clasificación ocurre en el
  celular, con o sin señal.

### ADR-14. Mantener activo el entorno demo de Supabase
- **Contexto:** el plan gratis de Supabase **no vence**: es permanente, pero pausa el proyecto tras 7 días sin
  actividad, lo que rompería la demo y la RNF-03. Un proyecto pausado se **restaura gratis** desde el dashboard
  (Project → Restore) dentro de los 90 días siguientes a la pausa. Conserva sus datos y la restauración tarda unos
  minutos, así que no se deja para el último momento.
- **Descartado:** abrir varias cuentas para turnarlas. No hace falta, reparte los datos entre proyectos distintos y
  abrir cuentas para esquivar límites suele estar prohibido en los términos de servicio.
- **Decisión:** una GitHub Action semanal (`schedule`) hace una consulta liviana de solo lectura con la clave `anon`
  guardada como secreto del repo. Antes de cada presentación se comprueba a mano que el proyecto esté activo.
- **Consecuencias:** hay un secreto más que mantener en GitHub (la clave `anon` es pública por diseño, pero así no
  queda escrita en el workflow). Ojo: en los repos públicos, GitHub desactiva los workflows con `schedule` tras 60
  días sin commits, así que antes de cada presentación hay que confirmar que la Action siga activa. Si el proyecto
  crece, conviene pasar a un plan de pago y quitar esta Action.

### ADR-15. Estrategia E2E: Compose UI Test en Android y capturas en el panel
- **Estado:** vigente para Android, revisado el 2026-11-29 (Robolectric en vez de emulador). La parte del panel deja
  de aplicar con el ADR-17: al ser HTML normal, Playwright
  usa selectores por rol y texto, y Lighthouse sí puede auditar la accesibilidad.
- **Contexto:** Compose Multiplatform para web **dibuja todo en un `<canvas>`**: los botones y textos no existen
  como elementos HTML. Playwright no puede buscar «el botón Guardar» por su texto, y el audit de accesibilidad de
  Lighthouse no ve el contenido. En Android, Compose sí expone un árbol de semántica que las pruebas pueden leer.
- **Decisión:**
  - **Android:** E2E con Compose UI Test sobre **Robolectric**, en la JVM y sin emulador. Arrancan la app completa
    (`MainActivity` con la navegación real) en modo demostración, con los repositorios fake y la cola en Room en
    memoria, y buscan por la semántica (textos y descripciones) o por `testTag`. Corren con las pruebas unitarias de
    la app (`:androidApp:testDebugUnitTest`) en **cada** PR que toca código. *Cambio del 2026-11-29:* antes se usaba un emulador en
    el CI (`reactivecircus/android-emulator-runner`), solo en `main` o con la etiqueta `e2e`. Se reemplazó por
    tres motivos: **velocidad** (segundos en vez de varios minutos de arranque del emulador), **estabilidad** (el
    emulador en los runners de GitHub falla de forma intermitente por KVM, tiempos de arranque y animaciones) y
    **minutos de CI** (los E2E pueden correr en todos los PR sin gastar la cuota). Lo que Robolectric no cubre (la
    cámara real, el mapa de Google, el push y el rendimiento) se revisa en el ensayo en un celular físico.
  - **Panel:** Playwright sobre el build de producción, con **capturas comparadas** (`toHaveScreenshot`) y acciones
    por coordenadas en pantallas de tamaño fijo (1920x1080 y 390x844). Si la capa de accesibilidad de Compose Web
    resulta usable, se migran las pruebas a selectores por rol.
  - **Accesibilidad:** en Android con TalkBack y Accessibility Scanner; en el panel, revisión manual con teclado y
    contraste de los tokens.
  - **Chrome DevTools:** solo para rendimiento del panel (tamaño del Wasm, carga).
- **Consecuencias:** las pruebas del panel con capturas son más frágiles: un cambio de diseño obliga a regenerar las
  capturas de referencia. Por eso el panel tiene pocos E2E (los flujos principales) y la lógica se prueba en
  `shared` y en pgTAP.

### ADR-16. Panel publicado en Vercel con build en GitHub Actions
- **Estado:** reemplazado por el ADR-18.
- **Contexto:** el panel compilado es un sitio estático (HTML, JS y `.wasm`), pero Vercel no trae JDK y no puede
  compilar Kotlin.
- **Decisión:** GitHub Actions compila `:webPanel:wasmJsBrowserDistribution` y lo sube con `vercel deploy --prebuilt`
  usando un token guardado como secreto del repo. `main` va a producción y los PR a una vista previa.
- **Consecuencias:** las URLs de producción y de vista previa deben estar en las *Redirect URLs* de Supabase Auth, o
  el inicio de sesión fallará solo en el panel publicado. El plan Hobby de Vercel es para uso no comercial: sirve para
  el curso, pero un piloto con una municipalidad necesitaría un plan de pago u otro hosting.

### ADR-17. Panel web en React + TypeScript
- **Contexto:** Compose Multiplatform para web sigue en Beta y dibuja todo en un `<canvas>`: sin HTML real no hay
  lectores de pantalla, ni selección de texto, ni búsqueda del navegador, ni pruebas por selectores (ADR-15), y el
  `.wasm` pesa varios MB para un panel de tablas y formularios. El panel lo usa personal de una entidad en un
  navegador de escritorio: necesita tablas densas, teclado y accesibilidad de serie.
- **Decisión:** el panel es una SPA en React + Vite + TypeScript, con Tailwind CSS (tokens de
  `direccion-visual.md` como variables), TanStack Query, `supabase-js` y MapLibre GL JS (el mapa pasó a Google Maps con el ADR-22). Reemplaza la parte del panel
  del ADR-9. `shared` deja de compilar a Wasm.
- **Consecuencias:** el repo ya no es 100 % Kotlin: la app Android (el entregable del curso) sí lo es, y el panel es
  una herramienta de apoyo en la tecnología habitual de la web. **Si el docente exige que todo sea Kotlin, hay que
  consultarlo antes de la entrega.** Las reglas no se duplican en TypeScript como fuente de verdad: las RPC validan
  transiciones, roles y versión, y el panel solo decide qué botones mostrar. El trabajo previo en Compose Web
  (PR #38) queda como referencia de pantallas y flujos.

### ADR-18. Panel desplegado en Vercel con su build nativo
- **Contexto:** con el ADR-17 el panel es un proyecto de Node que Vercel sabe compilar.
- **Decisión:** el proyecto de Vercel se conecta al repo con *Root Directory* `webPanel`; Vercel compila
  (`pnpm build`) y publica `dist` en cada push: `main` a producción y cada PR a una vista previa. Las variables
  `VITE_SUPABASE_URL` y `VITE_SUPABASE_ANON_KEY` se definen en el proyecto de Vercel. Reemplaza al ADR-16.
- **Consecuencias:** ya no hacen falta `VERCEL_TOKEN` ni un workflow de despliegue. Las URLs de producción y de
  vista previa siguen teniendo que estar en las *Redirect URLs* de Supabase Auth. Sigue valiendo la nota del plan
  Hobby (uso no comercial).

### ADR-19. Lectura de fotos con política de `select` y URL firmada por el cliente
- **Contexto:** PostgreSQL no puede firmar URLs de Storage, así que la RPC `urls_fotos` que preveía el §11 no es
  posible tal cual (issue #32).
- **Decisión:** la opción B del issue. `private.puede_ver_foto(ruta)` decide quién lee cada objeto del bucket (el
  autor, cualquiera si la foto no está oculta y el incidente no fue rechazado, y moderación con MFA); una política
  de `select` en `storage.objects` la aplica; `fotos_incidente` y `fotos_incidente_panel` devuelven las rutas, y el
  cliente pide `createSignedUrls` con su propio JWT.
- **Consecuencias:** no se usa `service_role` y todo se prueba con pgTAP. La ruta incluye el `uid` del autor, un
  identificador opaco: quien inspeccione la red podría saber que dos fotos son de la misma persona, pero no quién es.
  Si eso deja de ser aceptable, las fotos pasan a servirse por una Edge Function.

### ADR-20. La base de datos escribe la bandeja y llama a `notificar`
- **Contexto:** en el ADR-7 la Edge Function guardaba la notificación. Si FCM o la función fallaban, el ciudadano se
  quedaba sin aviso también dentro de la app.
- **Decisión:** dos triggers (sobre `historial_estados` y sobre los comentarios públicos) insertan en
  `notificaciones` a cada seguidor activo, excepto a quien hizo el cambio. Otro trigger sobre `notificaciones` llama
  a la Edge Function con `pg_net`; la URL y el secreto compartido se leen de Vault, y la función solo envía el push.
- **Consecuencias:** la bandeja funciona sin Firebase. El push sigue sin bloquear la transacción. Hay dos secretos
  de Vault por entorno (`notificar_url` y `notificar_secret`); sin ellos no se envía nada y no falla nada.

### ADR-21. Tres denuncias para enviar un incidente a revisión
- **Contexto:** el §5 decía que una denuncia bastaba para pasar un incidente a En revisión. Así, una sola persona
  podía sacar del flujo de la entidad cualquier incidente.
- **Decisión:** hay una denuncia por persona e incidente, y el Sistema lo envía a En revisión cuando acumula 3
  denuncias pendientes (el mismo umbral que la reapertura por «sigue igual»). Moderación ve todas las denuncias
  desde la primera y puede actuar antes.
- **Consecuencias:** un reporte ofensivo con menos de 3 denuncias sigue visible hasta que moderación lo revise; lo
  mitiga que la cola de denuncias no espera al umbral.

### ADR-22. Mapas con Google Maps (app Android y panel web)
- **Estado:** reemplaza al ADR-3 en la app Android y en el panel web.
- **Contexto:** decisión del dueño del proyecto: la app usa Google Maps en vez de MapLibre con teselas de OpenFreeMap.
- **Decisión:** `maps-compose` y `maps-compose-utils` (agrupación con `Clustering`) sobre `play-services-maps`. Los
  marcadores siguen siendo señal de forma + color + ícono por familia de estado, dibujados como `BitmapDescriptor` con
  caché. El tema oscuro usa un estilo JSON (`res/raw/mapa_oscuro.json`). La clave llega por `maps.apiKey`
  (`local.properties`) o `GOOGLE_MAPS_API_KEY` y se inyecta en el manifiesto; sin clave la app no se cae y las pantallas
  de mapa muestran «El mapa no está disponible: falta la clave de Google Maps». El panel usa la API de JavaScript
  (`@googlemaps/js-api-loader`) con `@googlemaps/markerclusterer`, una sola instancia de mapa por vista y la clave
  `VITE_GOOGLE_MAPS_API_KEY`, restringida por sitio web (`civika-panel.vercel.app` y `localhost:5173`).
- **Consecuencias:** el proyecto de Google Cloud necesita la facturación activa (aunque el SDK de Maps para Android
  es gratis e ilimitado según la lista de precios oficial). La clave se restringe por nombre de paquete
  (`pe.civika.app`) y huella SHA-1 de cada keystore (debug y release). La clave va dentro del APK, así que la restricción
  es la defensa. La atribución la dibuja Google, por lo que se quitó la de OpenFreeMap. Se elimina el motor nativo de
  MapLibre y, con él, el filtro de arquitecturas del release. La geocodificación inversa sigue con Nominatim (ADR-3). **Costo:** el proyecto «Google Maps API» es el único con
  facturación. La API de JavaScript tiene 10.000 cargas gratis al mes y se limitó a 300 por día (cada `Map` cuenta como
  una carga) para no superar ese tope; el SDK de Android es gratis e ilimitado. Las vistas previas de Vercel no
  muestran el mapa, porque Google no admite un comodín a mitad del dominio.

### ADR-23. Indicadores públicos por Zona con el cálculo del panel
- **Contexto:** RF-14 promete indicadores para el ciudadano, pero la app solo mostraba totales globales
  (`resumen_publico`). Si la pantalla pública calculara sus cifras aparte, podrían no coincidir con lo que ve la
  Entidad en su panel.
- **Decisión:** el cálculo del panel se extrae a `private.incidentes_indicadores(p_dias, p_todas, p_entidad_id)`, que
  devuelve los incidentes de la ventana con su tiempo de atención (§6). La usan `indicadores_panel` (mismas cifras; su
  JSON solo gana `tiempo_promedio_dias` en `por_zona`) y la nueva RPC `indicadores_publicos()`, ejecutable por `anon` y
  `authenticated`, que devuelve una fila por Zona: recibidos, resueltos, tiempo promedio en días y % dentro del plazo.
  Usa la ventana por defecto del panel, **90 días** (desde hoy menos 90, en America/Lima), con todo el piloto, así que
  sus cifras son las que ve moderación por defecto. Como en el panel, *recibidos* incluye los rechazados: se publica
  solo su conteo, nunca su contenido (la excepción a «la lectura pública filtra lo rechazado» del §7.3). Con menos de
  **5** incidentes en la ventana, la Zona devuelve las cifras nulas y `datos_insuficientes`. `resumen_publico` no
  cambia. La app la muestra en la pantalla Transparencia, a la que se llega desde Inicio sin sesión.
- **Consecuencias:** el panel de una Entidad solo coincide con la pantalla pública cuando la Entidad atiende toda la
  Zona; la comparación exacta es contra moderación (lo prueba `supabase/tests/08_indicadores_publicos.sql`). El umbral
  evita mostrar promedios de dos o tres casos, que confunden más de lo que informan, a cambio de que una Zona nueva no
  muestre cifras al principio. No protege la identidad de nadie, porque los incidentes ya son públicos y las cifras no
  llevan datos personales. Los indicadores por categoría o por semana siguen solo en el panel.

### ADR-24. Copia de la lista pública para usar la app sin conexión
- **Contexto:** RNF-11 pide que la app siga siendo útil sin señal, pero Room solo guardaba la cola de envíos (ADR-6).
  Sin red, Home y el mapa mostraban un error, y el paso 3 del reporte no cargaba las categorías.
- **Decisión:** el decorador `IncidentesConCache` de `shared` envuelve al `IncidenteRepository` real. Cuando la lista
  pública o las categorías llegan de la red, reemplaza entera la copia guardada en `CacheIncidentes`. Si la red falla
  con `SinConexion` (sin señal o el servidor no responde: también un 5xx), devuelve la última copia, y
  `listarConOrigen()` indica de cuándo es; `listar()` nunca devuelve la copia, porque no diría de cuándo es. Si no hay
  copia, propaga el error. Las demás lecturas (detalle, «Mis reportes», `indicadoresPublicos()`) pasan directo. Al listar con red también actualiza las categorías, para que un reporte sin señal llegue al paso 3 aunque el
  ciudadano nunca haya abierto el formulario con señal; `listarConOrigen()` las devuelve con la lista (de la red o,
  sin señal, las guardadas), así que el mapa no las pide otra vez. En Android, `CacheIncidentes` son dos tablas de Room
  (`incidentes_guardados` y `categorias_guardadas`): la base pasa a la versión 2 con una `AutoMigration` 1→2 que no
  toca la cola.
- **Consecuencias:** solo se guarda lo que cualquiera ve sin cuenta (nada del detalle, las fotos, el historial ni el
  ciudadano), así que la copia no se borra al cerrar sesión. Home y el mapa muestran «Sin conexión · datos de hace
  X min» con un botón para reintentar, y los días abiertos son los del momento en que se guardó la copia. Cuando la
  señal vuelve, recargan solos y la lista nueva reemplaza entera a la copia: lo avisa el contrato `Conectividad`
  (`device/`), que en Android sigue la red por defecto con `registerDefaultNetworkCallback`. Los demás
  errores (sesión, datos inválidos) no usan la copia. Cada cambio de esquema de Room sube la versión con su migración,
  nunca con `fallbackToDestructiveMigration`, porque se perdería la cola.

### ADR-25. Widget de pantalla de inicio con Glance
- **Contexto:** la historia 27 de la spec #45 pide reportar en menos pasos (RNF-01) y ver cómo va el último reporte
  sin abrir la app.
- **Decisión:** widget de Jetpack Glance (`glance-appwidget`) con un botón «Reportar» y el estado del **último
  reporte** del ciudadano. Qué mostrar lo decide una función pura de `shared/domain` (`estadoDelWidget`): primero lo
  que todavía espera en la cola del celular (pendiente, enviándose o con error); si no hay nada, el más reciente de
  los incidentes de los que es autor (`mis_incidentes` con relación `AUTOR`; los apoyos no cuentan). Sin sesión, una
  invitación a ingresar; sin señal y sin nada en la cola, «abre Cívika» en vez de un falso «no tienes reportes» o de
  un estado guardado que puede tener semanas. «Reportar» abre `MainActivity` con una acción propia que
  lleva al paso de la foto (o a iniciar sesión, igual que el botón de la app); si el reporte ya está abierto en otro
  paso, vuelve al de la foto sin perder lo escrito, y si ese reporte ya se envió, empieza uno nuevo. El widget se actualiza al llegar un
  push, al terminar la sincronización de la cola, cuando cambia lo que espera en la cola, al iniciar o cerrar sesión,
  al arrancar la app y cada 30 minutos (el mínimo del sistema). El estado va siempre en texto («Estado: En
  atención»), nunca solo con color.
- **Consecuencias:** el título del último reporte queda visible en la pantalla de inicio; por eso, al cerrar sesión
  el widget vuelve enseguida a la invitación. Cada actualización consulta `mis_incidentes` (una llamada pequeña).
  `notificar` manda el push con `notification`: con la app cerrada, FCM muestra el aviso sin despertar a la app, así
  que el widget se pone al día al abrirla (por ejemplo, al tocar el aviso) o en el siguiente ciclo de 30 minutos.
  Para actualizarlo al instante haría falta un push de solo datos, que la app mostraría con `Notificador`.
  Glance no se prueba de forma unitaria: se cubren la función pura y, con Robolectric, la acción «Reportar».

### ADR-26. Reporte en 3 pasos, 7 categorías y responsable siempre visible
- **Contexto:** en la revisión del 30-nov el profesor señaló que la app tenía mucho texto, muchas pantallas, pocas
  categorías, dos botones para lo mismo y poca consistencia, y pidió que se viera a quién llegan los reportes, porque
  la finalidad es que se resuelvan. El reporte tenía 5 pasos (foto, ubicación, categoría, duplicados, enviado) y la
  entidad responsable solo aparecía después de enviar y en el detalle.
- **Decisión:**
  - El reporte tiene **3 pasos**: foto y categoría (con la Sugerencia de categoría como chip que se acepta con un
    toque; sigue sin seleccionarse sola, ADR-13), lugar y descripción, y revisar y enviar. El tercero muestra **«Lo
    atenderá: X»** antes de enviar y, si hay un incidente parecido cerca, lo ofrece ahí para apoyarlo. No hay pantalla
    de confirmación: al enviar se abre el detalle con un aviso del código y del responsable.
  - **Siete categorías**: pistas y veredas, residuos, accesibilidad, alumbrado público, parques y áreas verdes, agua y
    desagüe y señalización, cada una con regla de ruteo en las dos Zonas. Sedapal se suma a las entidades del piloto
    (ADR-12; desde el 13-dic con los nombres reales y Pluz Energía para el alumbrado de los alrededores). Las nuevas entran por migración idempotente para llegar a producción.
  - **Robos y otros delitos no son una categoría.** Ninguna entidad del sistema puede resolverlos y Cívika no es un
    canal de emergencias: el aviso de emergencias los deriva al 105.
  - La entidad responsable se ve **en las tarjetas** (nombre corto, por ejemplo «UNMSM»), antes de enviar y en una
    **línea de tiempo** del detalle (reportado, derivado a X, en atención, resuelto) con el plazo junto al paso actual.
  - **Una acción por intención y un nombre por cosa:** un solo «Apoyar» (con foto opcional), un solo «Iniciar sesión»,
    «Notificaciones» con una entrada (la campana) y «Transparencia» con una entrada (la tarjeta de Inicio). En la app,
    «problema» es lo que está en la calle y «reporte» es lo que envía el ciudadano; «incidente» queda para el panel y
    el código.
- **Consecuencias:** nueva RPC para saber qué entidad atiende un punto y una categoría antes de enviar, que reutiliza
  la lógica de ruteo de `crear_reporte` para no divergir. La lista pública devuelve el nombre corto de la entidad
  (columna `nombre_corto`). Los E2E y las pruebas pgTAP que asumían 5 pasos o 3 categorías se actualizan. El
  clasificador solo sugiere las categorías nuevas que tienen etiquetas fiables en el modelo base de ML Kit.

### ADR-27. Segundo factor opcional hasta activarlo
- **Contexto:** el panel exigía `aal2` a toda cuenta de entidad y de moderación, así que nadie entraba sin dar de alta
  antes un TOTP. Eso frena la demo (cada cuenta nueva o restablecida pasa por el QR) y el uso real: el personal de
  una entidad que no tiene a mano una app de autenticación se queda fuera del panel.
- **Decisión:** se sigue el patrón de Supabase «enforce MFA only for users who have opted in». `private.mfa_satisfecho()`
  (`security definer`, porque `authenticated` no lee `auth.mfa_factors`) devuelve verdadero si el JWT trae `aal2` o si
  la persona no tiene ningún factor con `status = 'verified'`; un factor a medio activar no cuenta. Sustituye a
  `private.aal2()` en las políticas restrictivas, en `cambiar_estado`, en `private.exigir_panel` y en la lectura de
  fotos de moderación. El ciudadano no cambia. En el panel, la pantalla de activación ofrece **«Más tarde»**, que se
  recuerda solo en la pestaña (`sessionStorage`) y se olvida al cerrar sesión; quien entró así ve «Activar segundo
  factor» en la barra lateral. Con un factor verificado se pide el código y no hay «Más tarde».
- **Consecuencias:** el panel deja de ser una barrera de seguridad sobre esto: la regla la aplica la base de datos.
  Activar el factor es irreversible desde el panel (para quitarlo, el runbook de [despliegue.md](despliegue.md)).
- **Riesgo aceptado:** con solo la contraseña, una cuenta de entidad o de moderación **sin factor** puede leer los
  datos internos de su rol, cambiar estados y moderar (ocultar fotos, resolver denuncias, rechazar). El tech lead lo
  aceptó para el MVP; se recomienda que todo el personal active el segundo factor, y la cuenta robada sigue en el
  registro de riesgos. Quien roba esa contraseña también puede activar **su** factor y dejar fuera a la persona
  legítima: se recupera con el runbook «Alguien perdió su segundo factor» y un cambio de contraseña.

## 13. Cambios respecto a los entregables

Los entregables 1 y 2 son el registro de lo que se presentó. Durante el diseño se ajustó lo siguiente; esta tabla
sirve para justificar los cambios en el Entregable 3.

**Figuras actualizadas para el informe** (mismo estilo que las del Entregable 2):

| Figura 1 v2: arquitectura | Figura 2 v2: flujo del reporte |
|---|---|
| ![Arquitectura v2: cliente Kotlin Multiplatform, backend Supabase y servicios externos](img/v2/arquitectura.svg) | ![Flujo del reporte v2, con sugerencia de ML Kit, duplicados por categoría y ruteo automático](img/v2/flujo-reporte.svg) |

| Lo que decía el entregable | Lo que se hace | Por qué |
|---|---|---|
| Panel web básico (tecnología sin definir) | Primero Compose Multiplatform (ADR-9); desde noviembre, React + TypeScript (ADR-17) | La app es Kotlin; el panel necesita HTML real, accesible y ligero |
| Retrofit para consumir la API | supabase-kt sobre Ktor, multiplataforma | Funciona en Android y en web (ADR-11) |
| «Funciones de servidor» para duplicados, ruteo y prioridad | Funciones RPC en PostgreSQL; Edge Functions solo para FCM | Atomicidad y PostGIS (ADR-2) |
| Zona piloto en Lima, sin concretar | Ciudad Universitaria de la UNMSM y alrededores, con las entidades reales responsables y un aviso de piloto (sin convenio) | Hay usuarios reales para las pruebas (ADR-12) |
| Radio de duplicados de 50 m para todo | Radio y ventana por categoría | Una rampa a 50 m ya es otra rampa; un bache, no |
| La IA queda como evolución futura | Sugerencia de categoría con ML Kit en el celular (extra) | Refuerza lo disruptivo sin costo ni riesgos de privacidad (ADR-13) |
| Prioridad según apoyos, antigüedad y categoría | Además, +20 si se vence el plazo objetivo de la categoría | Da a la entidad un indicador de cumplimiento (SLA) |
| Tabla `notificaciones` con los tokens | `notificaciones` (bandeja) y `dispositivos` (tokens FCM) | Son dos cosas distintas |
| Validación ciudadana con apoyos | Apoyos + verificación «¿sigue arreglado?» al resolverse | Evita cierres falsos |
| Todo reporte pasa por moderación | Ruteo automático y moderación por excepción | Lo pide el RF-06 y no frena el flujo (ADR-8) |
| Roles: ciudadano, moderador y personal de la entidad | Además: cuentas de entidad creadas a mano, MFA, auditoría, desactivación y eliminación de cuenta con anonimización | Seguridad y Ley 29733 (§7.2) |
| Panel web básico (sin hosting definido) | Panel en React + TypeScript, publicado en Vercel | Accesibilidad, pruebas y despliegue más simples; hay una URL estable para la demo (ADR-17 y ADR-18) |
| RPC `urls_fotos` que firma las URLs | Política de lectura en Storage y firma en el cliente | PostgreSQL no puede firmar URLs de Storage (ADR-19) |
| Una denuncia envía el incidente a revisión | Hacen falta 3 denuncias de vecinos distintos | Evita que una sola persona saque un incidente del flujo (ADR-21) |
