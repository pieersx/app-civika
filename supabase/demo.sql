-- Datos de demostración del piloto (Sprint 2, tarea 2 del plan): 24 incidentes DEMO-001..024 con foto.
--
-- Se carga a mano, solo en Supabase local y en el proyecto demo (docs/despliegue.md §1). No es parte de `seed.sql`:
-- `supabase db reset` no lo ejecuta, así que hay que volver a cargarlo después de cada reset.
-- Idempotente: los ids son fijos. Cada carga borra los incidentes DEMO-… (con sus reportes, fotos, apoyos, historial
-- y notificaciones, en cascada) y los vuelve a crear, así que las fechas se recalculan desde el día de la carga y
-- Transparencia siempre tiene datos dentro de su ventana de 90 días. Ojo: también se borran los apoyos, comentarios y
-- seguimientos que una cuenta real haya dejado en un incidente demo.
--
-- Las pruebas pgTAP (`supabase test db`) asumen una base SIN incidentes: con el demo cargado fallan. Antes de
-- ejecutarlas, haz `supabase db reset`.
--
-- Requiere el seed (categorías, zonas y reglas de ruteo). `apoyos_count` y `prioridad` NO se escriben a mano:
-- los calculan los triggers a partir de las filas de `public.apoyos`. Por eso hay 5 usuarios que apoyan; un sexto
-- usuario es la autora de los demás reportes (el autor de un incidente no lo apoya).
--
-- Los 6 usuarios demo se insertan directo en `public.usuarios`, sin fila en `auth.users`: no son cuentas de acceso.
--
-- Cuentas de acceso (las de scripts/cuentas-demo.mjs). Si ya existen al cargar, se buscan por correo en `auth.users`
-- y se vinculan, para que la app y el panel no se vean vacíos al entrar con ellas:
--   * ciudadano.demo: autora de DEMO-002 (en revisión), 005 (derivado), 012 (resuelto) y 017 (en atención); apoya
--     003, 007 y 019; y tiene en su bandeja los avisos que habría dejado el historial (los de los 3 últimos días, sin
--     leer).
--   * vecino1.demo: apoya 003, 009 y 017; verifica 009 como «sigue arreglado»; denuncia el reporte de 023.
--   * vecino2.demo: apoya 012, 013 y 017; verifica 013 como «sigue igual»; denuncia el reporte de 021.
--   * unmsm.demo: comenta 007, 015 y 017 (incidentes de la UNMSM).
--   * moderacion.demo: nada propio; su cola tiene 002 y 021 en revisión y las 2 denuncias pendientes.
-- Si una cuenta no existe, lo suyo simplemente no se crea (los 4 reportes quedan de la autora demo): el archivo se
-- puede cargar igual en una base sin cuentas. Por eso el orden es cuentas-demo.mjs (y los roles) → este archivo.
-- Los vecinos solo verifican lo que siguen (apoyan) y las denuncias son 2, por debajo de las 3 que mandan a revisión.
--
-- Fotos: las filas de `public.fotos` apuntan a `{uid de la autora demo}/demo-NNN-k.jpg`, la carpeta que usaría
-- `crear_reporte`. Los archivos se suben aparte con `node scripts/demo-fotos.mjs`, que lee el mapeo ruta → archivo de
-- `supabase/demo/fotos/asignacion.json` y comprueba que coincide con las rutas de este archivo. Créditos de las fotos:
-- `supabase/demo/fotos/ATRIBUCIONES.md`. Los 4 reportes de ciudadano.demo conservan esas rutas (no cambian con la
-- cuenta, así que el script de fotos no depende de la base): la lectura no depende de la carpeta, porque
-- `private.puede_ver_foto` deja ver a cualquiera una foto no oculta de un incidente no rechazado, y al autor siempre.
--
-- Push: durante la carga se desactivan los triggers de usuario de `notificaciones` (el que llama a la Edge Function
-- `notificar` con pg_net) y de `comentarios`, además de los de avisos y auditoría del historial. Las notificaciones
-- se insertan a mano, con las mismas columnas que dejaría `notificar_cambio_estado` o `notificar_comentario`.
--
-- Para borrar el demo (en este orden; los reportes, fotos, apoyos, verificaciones, denuncias, comentarios,
-- notificaciones y el historial se borran en cascada, también los de las cuentas de acceso; los archivos del bucket
-- se borran aparte, desde Storage):
--   delete from public.incidentes where codigo like 'DEMO-%';
--   delete from public.usuarios where nombre like 'Ciudadano demo%';

begin;

-- Guarda: este archivo no se carga sobre una base que ya tiene incidentes reales.
do $$
begin
    if exists (select 1 from public.incidentes where codigo not like 'DEMO-%') then
        raise exception 'Hay incidentes que no son de demostración: el demo no se carga aquí. En local, haz primero supabase db reset.';
    end if;
end
$$;

-- Se vuelve a crear desde cero (ver la cabecera).
delete from public.incidentes where codigo like 'DEMO-%';

-- 6 ciudadanos demo (rol ciudadano y cuenta activa por defecto).
insert into public.usuarios (id, nombre)
select
    ('00000000-0000-0000-0000-0000000d' || lpad(n::text, 4, '0'))::uuid,
    'Ciudadano demo ' || n
from generate_series(1, 6) as n
on conflict do nothing;

-- Cuentas de acceso que ya existan (ver la cabecera). Sin cuentas, la tabla queda vacía y nada se vincula.
create temporary table demo_cuentas on commit drop as
select v.clave, u.id
from (
    values
        ('ciudadano', 'ciudadano.demo@civika.test'),
        ('vecino1',   'vecino1.demo@civika.test'),
        ('vecino2',   'vecino2.demo@civika.test'),
        ('unmsm',     'unmsm.demo@civika.test')
) as v (clave, correo)
join auth.users a on a.email = v.correo
join public.usuarios u on u.id = a.id;

-- Un incidente por fila. `dias` = antigüedad; `apoyos` = cuántos usuarios demo (del 1 al 5) lo apoyan.
-- `atencion` y `resuelto` = días tras la creación en que pasó a «En atención» y a «Resuelto» (para el historial).
-- Plazos por categoría (seed): vial 15, residuos 5, accesibilidad 10, alumbrado 7, parques 15, agua 3,
-- señalización 10. Resueltos dentro del plazo: 007, 009, 011, 013, 016, 018, 022; fuera: 010, 012, 020, 024.
-- Con 5 o más por zona en 90 días, Transparencia muestra cifras (ADR-23).
create temporary table demo_incidentes on commit drop as
select *
from (
    values
        (1, 'DEMO-001', 'vial',          'Alrededores de la Ciudad Universitaria', 'derivado'::public.estado, 12, -77.0950, -12.0500, 5, null::int, null::int),
        (2, 'DEMO-002', 'accesibilidad', 'Ciudad Universitaria UNMSM',             'en_revision',              2, -77.0830, -12.0590, 3, null, null),
        (3, 'DEMO-003', 'residuos',      'Alrededores de la Ciudad Universitaria', 'en_atencion',              8, -77.0750, -12.0560, 4, 2, null),
        (4, 'DEMO-004', 'vial',          'Ciudad Universitaria UNMSM',             'reportado',                1, -77.0850, -12.0560, 0, null, null),
        (5, 'DEMO-005', 'residuos',      'Ciudad Universitaria UNMSM',             'derivado',                 0, -77.0870, -12.0610, 1, null, null),
        (6, 'DEMO-006', 'accesibilidad', 'Alrededores de la Ciudad Universitaria', 'en_atencion',             20, -77.0830, -12.0650, 2, 3, null),
        (7, 'DEMO-007', 'vial',          'Ciudad Universitaria UNMSM',             'resuelto',                30, -77.0813, -12.0562, 5, 1, 4),
        (8, 'DEMO-008', 'senalizacion',  'Ciudad Universitaria UNMSM',             'rechazado',                3, -77.0860, -12.0580, 0, null, null),
        (9, 'DEMO-009', 'residuos',      'Alrededores de la Ciudad Universitaria', 'resuelto',                25, -77.0940, -12.0520, 3, 1, 3),
        (10, 'DEMO-010', 'vial',         'Alrededores de la Ciudad Universitaria', 'resuelto',                40, -77.0760, -12.0530, 2, 6, 20),
        (11, 'DEMO-011', 'accesibilidad', 'Alrededores de la Ciudad Universitaria', 'resuelto',               15, -77.0900, -12.0660, 1, 2, 6),
        (12, 'DEMO-012', 'residuos',     'Ciudad Universitaria UNMSM',             'resuelto',                18, -77.0840, -12.0600, 2, 3, 7),
        (13, 'DEMO-013', 'accesibilidad', 'Ciudad Universitaria UNMSM',            'resuelto',                50, -77.0820, -12.0575, 4, 2, 8),
        (14, 'DEMO-014', 'agua',         'Alrededores de la Ciudad Universitaria', 'derivado',                 6, -77.0780, -12.0640, 2, null, null),
        (15, 'DEMO-015', 'residuos',     'Ciudad Universitaria UNMSM',             'en_atencion',              4, -77.0855, -12.0590, 1, 1, null),
        (16, 'DEMO-016', 'vial',         'Ciudad Universitaria UNMSM',             'resuelto',                60, -77.0865, -12.0570, 3, 4, 10),
        (17, 'DEMO-017', 'alumbrado',    'Ciudad Universitaria UNMSM',             'en_atencion',              3, -77.0845, -12.0545, 4, 1, null),
        (18, 'DEMO-018', 'alumbrado',    'Alrededores de la Ciudad Universitaria', 'resuelto',                22, -77.0920, -12.0610, 2, 2, 5),
        (19, 'DEMO-019', 'alumbrado',    'Alrededores de la Ciudad Universitaria', 'derivado',                 2, -77.0730, -12.0600, 3, null, null),
        (20, 'DEMO-020', 'parques',      'Ciudad Universitaria UNMSM',             'resuelto',                35, -77.0825, -12.0605, 3, 5, 21),
        (21, 'DEMO-021', 'parques',      'Alrededores de la Ciudad Universitaria', 'en_revision',              5, -77.0965, -12.0560, 1, null, null),
        (22, 'DEMO-022', 'agua',         'Alrededores de la Ciudad Universitaria', 'resuelto',                12, -77.0790, -12.0500, 4, 1, 2),
        (23, 'DEMO-023', 'senalizacion', 'Alrededores de la Ciudad Universitaria', 'en_atencion',              7, -77.0890, -12.0490, 2, 2, null),
        (24, 'DEMO-024', 'senalizacion', 'Alrededores de la Ciudad Universitaria', 'resuelto',                28, -77.0740, -12.0660, 1, 4, 14)
) as t (n, codigo, categoria, zona, estado, dias, lon, lat, apoyos, atencion, resuelto);

-- Con entidad solo si el incidente sigue en manos de una (igual que crear_reporte con una regla de ruteo). Los que están
-- en revisión o rechazados la perdieron cuando la entidad dijo que no le correspondía.
-- La entidad sale de las reglas de ruteo del seed, no de un nombre fijo: en los alrededores, el alumbrado va a Pluz
-- Energía Perú, el agua a Sedapal y el resto (también los residuos) a la Municipalidad Metropolitana de Lima (ADR-12).
insert into public.incidentes (id, codigo, categoria_id, zona_id, entidad_id, geom, status, creado_en)
select
    ('00000000-0000-0000-0000-0000000e' || lpad(d.n::text, 4, '0'))::uuid,
    d.codigo,
    c.id,
    z.id,
    case when d.estado in ('derivado', 'en_atencion', 'resuelto') then rr.entidad_id end,
    extensions.ST_SetSRID(extensions.ST_MakePoint(d.lon, d.lat), 4326)::extensions.geography,
    d.estado,
    now() - make_interval(days => d.dias)
from demo_incidentes d
join public.categorias c on c.service_code = d.categoria
join public.zonas z on z.nombre = d.zona
left join public.reglas_ruteo rr on rr.categoria_id = c.id and rr.zona_id = z.id
on conflict do nothing;

-- Apoyos reales: el trigger apoyos_recalcular actualiza apoyos_count y prioridad.
insert into public.apoyos (usuario_id, incidente_id)
select
    ('00000000-0000-0000-0000-0000000d' || lpad(u::text, 4, '0'))::uuid,
    ('00000000-0000-0000-0000-0000000e' || lpad(d.n::text, 4, '0'))::uuid
from demo_incidentes d
cross join lateral generate_series(1, d.apoyos) as u
on conflict do nothing;

-- Apoyos de las cuentas de acceso, unas horas después de la creación del incidente (antes de sus cambios de estado,
-- para que los avisos de abajo sean coherentes). También pasan por apoyos_recalcular.
insert into public.apoyos (usuario_id, incidente_id, creado_en)
select dc.id, i.id, i.creado_en + make_interval(hours => v.horas)
from (
    values
        ('ciudadano', 3, 1), ('ciudadano', 7, 2), ('ciudadano', 19, 1),
        ('vecino1', 3, 2), ('vecino1', 9, 1), ('vecino1', 17, 2),
        ('vecino2', 12, 1), ('vecino2', 13, 2), ('vecino2', 17, 1)
) as v (clave, n, horas)
join demo_cuentas dc on dc.clave = v.clave
join public.incidentes i on i.id = ('00000000-0000-0000-0000-0000000e' || lpad(v.n::text, 4, '0'))::uuid
on conflict do nothing;

-- Un reporte con descripción por incidente, de la usuaria 6 (que no apoya) o, en 002, 005, 012 y 017, de
-- ciudadano.demo si la cuenta existe: la RPC usa su descripción como título (hasta 80 caracteres). Cada descripción
-- casa con su foto. Sin categoria_sugerida: esa columna es solo para lo que propuso el clasificador del celular
-- (ADR-13).
insert into public.reportes (usuario_id, cliente_id, incidente_id, tipo, descripcion, geom, creado_en)
select
    coalesce(
        case when r.n in (2, 5, 12, 17) then (select dc.id from demo_cuentas dc where dc.clave = 'ciudadano') end,
        '00000000-0000-0000-0000-0000000d0006'::uuid
    ),
    ('00000000-0000-0000-0000-0000000c' || lpad(r.n::text, 4, '0'))::uuid,
    i.id,
    'original',
    r.descripcion,
    i.geom,
    i.creado_en
from (
    values
        (1, 'Bache profundo frente a la puerta 3, peligroso de noche'),
        (2, 'Escalera empinada y sin baranda en la entrada de Letras'),
        (3, 'Bolsas, cajas y restos de muebles en la esquina del mercado'),
        (4, 'Tramo hundido y con baches en la pista junto al comedor'),
        (5, 'Contenedor lleno y basura regada alrededor frente a Medicina'),
        (6, 'Poste en plena vereda angosta obliga a bajar a la pista'),
        (7, 'Grietas y asfalto levantado en el cruce de la vía interna'),
        (8, 'Señal de velocidad máxima colocada de cabeza en la vía interna'),
        (9, 'Desmonte, piedras y plásticos abandonados en plena calle'),
        (10, 'Vereda rota con un hueco entre las losas frente al paradero'),
        (11, 'Rampa del paso peatonal con borde alto: no sirve para sillas de ruedas'),
        (12, 'Bolsas de basura acumuladas en la berma junto a la biblioteca central'),
        (13, 'Escalera destruida y sin baranda en el acceso al pabellón'),
        (14, 'Buzón sin tapa en la berma, tapado solo con una reja'),
        (15, 'Queman basura al borde de la vía detrás del estadio'),
        (16, 'Losas de la vereda desprendidas junto al muro de la vía interna'),
        (17, 'Postes de alumbrado apagados en la esquina del paradero'),
        (18, 'Poste de alumbrado inclinado junto a una vivienda; podría caerse'),
        (19, 'Base del poste rajada, con los fierros oxidados a la vista'),
        (20, 'Árbol caído: el tronco y las ramas bloquean la vereda'),
        (21, 'Columpio oxidado y juegos infantiles sin mantenimiento'),
        (22, 'Buzón desbordado y con la tapa rota inunda la pista'),
        (23, 'Señal de cruce peatonal inclinada, a punto de caerse'),
        (24, 'Señal de zona escolar muy inclinada cerca del colegio')
) as r (n, descripcion)
join public.incidentes i on i.id = ('00000000-0000-0000-0000-0000000e' || lpad(r.n::text, 4, '0'))::uuid
on conflict do nothing;

-- Fotos del reporte original, en la carpeta de la autora demo (como las deja crear_reporte; en los 4 de
-- ciudadano.demo también, ver la cabecera). La primera de cada
-- incidente es su portada (foto_portada). Estas rutas deben coincidir con supabase/demo/fotos/asignacion.json:
-- scripts/demo-fotos.mjs lo comprueba antes de subir. El id es fijo y sigue el sufijo `-k`: la portada y el detalle
-- ordenan las fotos de un reporte por id, así que `-1` sale siempre primero.
insert into public.fotos (id, reporte_id, storage_path)
select ('00000000-0000-0000-0000-0000000f' || lpad((f.n * 10 + f.k)::text, 4, '0'))::uuid, r.id, f.ruta
from (
    values
        (1, 1, '00000000-0000-0000-0000-0000000d0006/demo-001-1.jpg'),
        (2, 1, '00000000-0000-0000-0000-0000000d0006/demo-002-1.jpg'),
        (3, 1, '00000000-0000-0000-0000-0000000d0006/demo-003-1.jpg'),
        (4, 1, '00000000-0000-0000-0000-0000000d0006/demo-004-1.jpg'),
        (5, 1, '00000000-0000-0000-0000-0000000d0006/demo-005-1.jpg'),
        (6, 1, '00000000-0000-0000-0000-0000000d0006/demo-006-1.jpg'),
        (7, 1, '00000000-0000-0000-0000-0000000d0006/demo-007-1.jpg'),
        (8, 1, '00000000-0000-0000-0000-0000000d0006/demo-008-1.jpg'),
        (9, 1, '00000000-0000-0000-0000-0000000d0006/demo-009-1.jpg'),
        (10, 1, '00000000-0000-0000-0000-0000000d0006/demo-010-1.jpg'),
        (11, 1, '00000000-0000-0000-0000-0000000d0006/demo-011-1.jpg'),
        (12, 1, '00000000-0000-0000-0000-0000000d0006/demo-012-1.jpg'),
        (13, 1, '00000000-0000-0000-0000-0000000d0006/demo-013-1.jpg'),
        (14, 1, '00000000-0000-0000-0000-0000000d0006/demo-014-1.jpg'),
        (15, 1, '00000000-0000-0000-0000-0000000d0006/demo-015-1.jpg'),
        (16, 1, '00000000-0000-0000-0000-0000000d0006/demo-016-1.jpg'),
        (17, 1, '00000000-0000-0000-0000-0000000d0006/demo-017-1.jpg'),
        (18, 1, '00000000-0000-0000-0000-0000000d0006/demo-018-1.jpg'),
        (19, 1, '00000000-0000-0000-0000-0000000d0006/demo-019-1.jpg'),
        (20, 1, '00000000-0000-0000-0000-0000000d0006/demo-020-1.jpg'),
        (21, 1, '00000000-0000-0000-0000-0000000d0006/demo-021-1.jpg'),
        (21, 2, '00000000-0000-0000-0000-0000000d0006/demo-021-2.jpg'),
        (22, 1, '00000000-0000-0000-0000-0000000d0006/demo-022-1.jpg'),
        (22, 2, '00000000-0000-0000-0000-0000000d0006/demo-022-2.jpg'),
        (23, 1, '00000000-0000-0000-0000-0000000d0006/demo-023-1.jpg'),
        (24, 1, '00000000-0000-0000-0000-0000000d0006/demo-024-1.jpg')
) as f (n, k, ruta)
join public.reportes r
  on r.incidente_id = ('00000000-0000-0000-0000-0000000e' || lpad(f.n::text, 4, '0'))::uuid
 and r.cliente_id = ('00000000-0000-0000-0000-0000000c' || lpad(f.n::text, 4, '0'))::uuid
on conflict do nothing;

-- Historial completo, como lo habrían dejado crear_reporte y cambiar_estado: la línea de tiempo del detalle y los
-- indicadores (que toman la fecha de «Resuelto») lo leen de aquí. Las transiciones posteriores a la creación van
-- 3 horas después del día indicado, para que no coincidan con la creación.
-- Sin los triggers de avisos y de auditoría: son cambios de demostración (algunos de hace semanas) y no deben crear
-- notificaciones, llamar al push ni dejar filas en la auditoría en cada carga. Por lo mismo se desactivan todos los
-- triggers de usuario de `comentarios` (el que avisa) y de `notificaciones` (el que llama a la Edge Function por
-- pg_net, y cualquier webhook que se haya añadido desde el dashboard). Todos se reactivan antes del commit; si algo
-- falla, el rollback deshace también los `alter table`.
alter table public.historial_estados disable trigger historial_notificar;
alter table public.historial_estados disable trigger historial_auditar_rechazo;
alter table public.comentarios disable trigger user;
alter table public.notificaciones disable trigger user;
insert into public.historial_estados (incidente_id, estado_anterior, estado_nuevo, comentario, autor_id, creado_en)
select
    i.id,
    p.anterior,
    p.nuevo,
    p.comentario,
    case when p.anterior is null then (
        select r.usuario_id from public.reportes r where r.incidente_id = i.id and r.tipo = 'original'
    ) end,
    i.creado_en + case when p.dia is null then interval '0' else make_interval(days => p.dia, hours => 3) end
from demo_incidentes d
join public.incidentes i on i.id = ('00000000-0000-0000-0000-0000000e' || lpad(d.n::text, 4, '0'))::uuid
cross join lateral (
    values
        -- Creación: queda «Reportado» solo si el incidente sigue así; si no, la regla de ruteo lo derivó.
        (1, null::public.estado,
            case when d.estado = 'reportado' then 'reportado'::public.estado else 'derivado' end,
            'Reporte creado', null::int, true),
        (2, 'derivado', 'en_revision', 'La entidad indicó que no le corresponde; pasa a moderación (demo).', 1,
            d.estado in ('en_revision', 'rechazado')),
        (3, 'en_revision', 'rechazado', 'Rechazado: en la revisión la señal estaba en su lugar (demo).', 2,
            d.estado = 'rechazado'),
        (4, 'derivado', 'en_atencion', 'La entidad empezó la atención (demo).', d.atencion,
            d.estado in ('en_atencion', 'resuelto')),
        (5, 'en_atencion', 'resuelto', 'Atendido por la entidad (demo).', d.resuelto,
            d.estado = 'resuelto')
) as p (orden, anterior, nuevo, comentario, dia, aplica)
where p.aplica
order by d.n, p.orden;

-- Comentarios públicos de unmsm.demo en incidentes de la UNMSM, después de su paso a «En atención». `horas` cuenta
-- desde la creación del incidente.
insert into public.comentarios (incidente_id, autor_id, visibilidad, texto, creado_en)
select i.id, dc.id, 'publico', v.texto, i.creado_en + make_interval(hours => v.horas)
from (
    values
        (7, 100, 'Se reparó el asfalto del cruce y se señalizó el tramo mientras fraguaba. Gracias por el aviso.'),
        (15, 48, 'Coordinamos con seguridad del campus la vigilancia de la zona y el recojo de los residuos acumulados.'),
        (17, 52, 'Mantenimiento eléctrico revisó los postes: el cambio de luminarias está programado para esta semana.')
) as v (n, horas, texto)
join demo_cuentas dc on dc.clave = 'unmsm'
join public.incidentes i on i.id = ('00000000-0000-0000-0000-0000000e' || lpad(v.n::text, 4, '0'))::uuid;

-- Verificaciones de los vecinos en incidentes resueltos que siguen (apoyan). Una sola «sigue igual» no reabre nada
-- (hacen falta 3; el trigger verificaciones_reabrir sigue activo y lo comprueba).
insert into public.verificaciones (usuario_id, incidente_id, sigue_resuelto, creado_en)
select dc.id, i.id, v.sigue_resuelto, now() - interval '1 day'
from (values ('vecino1', 9, true), ('vecino2', 13, false)) as v (clave, n, sigue_resuelto)
join demo_cuentas dc on dc.clave = v.clave
join public.incidentes i on i.id = ('00000000-0000-0000-0000-0000000e' || lpad(v.n::text, 4, '0'))::uuid
where i.status = 'resuelto'
on conflict do nothing;

-- Denuncias pendientes para la cola de moderación, sobre el reporte original (como denunciar_incidente). Son 2 en
-- incidentes distintos: no llegan a las 3 que mandan un incidente a revisión.
insert into public.denuncias (reporte_id, usuario_id, motivo, creado_en)
select r.id, dc.id, v.motivo, now() - make_interval(hours => v.horas)
from (
    values
        ('vecino1', 23, 6, 'La señal ya la retiraron y pusieron una nueva; el reporte parece desactualizado.'),
        ('vecino2', 21, 10, 'Los juegos están dentro de un local privado, no en el parque.')
) as v (clave, n, horas, motivo)
join demo_cuentas dc on dc.clave = v.clave
join public.reportes r
  on r.incidente_id = ('00000000-0000-0000-0000-0000000e' || lpad(v.n::text, 4, '0'))::uuid
 and r.tipo = 'original'
on conflict do nothing;

-- Bandeja de las cuentas de acceso: las filas que habrían dejado notificar_cambio_estado (cada cambio de estado
-- posterior a la creación, para quien reportó o apoyó antes del cambio y no es su autor) y notificar_comentario
-- (comentarios públicos). Solo las cuentas de acceso: los usuarios demo no tienen bandeja que mirar. Lo de los
-- últimos 3 días queda sin leer.
insert into public.notificaciones (usuario_id, incidente_id, tipo, estado, leida, creado_en)
select s.usuario_id, e.incidente_id, e.tipo, e.estado, e.creado_en < now() - interval '3 days', e.creado_en
from (
    select h.incidente_id,
           case
               when h.estado_anterior = 'resuelto' and h.estado_nuevo = 'en_atencion' then 'reabierto'
               else 'estado'
           end as tipo,
           h.estado_nuevo as estado,
           h.autor_id,
           h.creado_en
    from public.historial_estados h
    join public.incidentes i on i.id = h.incidente_id
    where i.codigo like 'DEMO-%' and h.estado_anterior is not null
    union all
    select c.incidente_id, 'comentario', null, c.autor_id, c.creado_en
    from public.comentarios c
    join public.incidentes i on i.id = c.incidente_id
    where i.codigo like 'DEMO-%' and c.visibilidad = 'publico'
) as e
cross join lateral (
    select distinct x.usuario_id
    from (
        select r.usuario_id, r.creado_en from public.reportes r where r.incidente_id = e.incidente_id
        union all
        select a.usuario_id, a.creado_en from public.apoyos a where a.incidente_id = e.incidente_id
    ) as x
    where x.creado_en <= e.creado_en
) as s
join demo_cuentas dc on dc.id = s.usuario_id
join public.usuarios u on u.id = s.usuario_id and u.activo and u.rol = 'ciudadano'
where s.usuario_id is distinct from e.autor_id;

alter table public.notificaciones enable trigger user;
alter table public.comentarios enable trigger user;
alter table public.historial_estados enable trigger historial_auditar_rechazo;
alter table public.historial_estados enable trigger historial_notificar;

commit;
