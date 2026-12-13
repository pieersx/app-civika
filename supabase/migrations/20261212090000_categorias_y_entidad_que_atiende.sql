-- Siete categorías, Sedapal (simulada), nombre corto de las entidades y «Lo atenderá: X» antes de enviar (ADR-26).
--
-- Idempotente y con datos: en producción el catálogo ya existe (lo cargó seed.sql) y esta migración lo completa. En
-- una base nueva (`supabase db reset`) las Zonas todavía no existen cuando corre (las crea seed.sql después), así que
-- aquí se insertan 0 reglas de ruteo y las crea el seed, que repite el mismo catálogo.

-- ---------------------------------------------------------------------------
-- Nombre corto de la entidad: lo que se ve en las tarjetas y en «Lo atenderá: X» («UNMSM»). Opcional: una entidad
-- sin nombre corto se muestra con su nombre completo.
-- ---------------------------------------------------------------------------
alter table public.entidades add column if not exists nombre_corto text;

do $$
begin
    if not exists (
        select 1 from pg_catalog.pg_constraint
        where conname = 'entidades_nombre_corto_valido' and conrelid = 'public.entidades'::regclass
    ) then
        alter table public.entidades add constraint entidades_nombre_corto_valido
            check (nombre_corto is null or pg_catalog.char_length(pg_catalog.btrim(nombre_corto)) between 1 and 30);
    end if;
end;
$$;

-- Los nombres de la primera versión del seed (ver seed.sql): sin esto se crearían entidades duplicadas.
update public.entidades set nombre = 'Municipalidad de Lima (simulada)'
where nombre = 'Municipalidad del distrito piloto'
  and not exists (select 1 from public.entidades where nombre = 'Municipalidad de Lima (simulada)');
update public.entidades set nombre = 'Servicio de limpieza pública (simulado)'
where nombre = 'Concesionaria de residuos del distrito piloto'
  and not exists (select 1 from public.entidades where nombre = 'Servicio de limpieza pública (simulado)');

-- Todas simuladas (ADR-12). Mismo orden que seed.sql, así una base nueva tiene los mismos id que antes.
insert into public.entidades (nombre, tipo, nombre_corto)
values
    ('Municipalidad de Lima (simulada)', 'municipalidad', 'Municipalidad'),
    ('Universidad Nacional Mayor de San Marcos', 'universidad', 'UNMSM'),
    ('Servicio de limpieza pública (simulado)', 'operador', 'Limpieza pública'),
    ('Sedapal (simulada)', 'operador', 'Sedapal')
on conflict (nombre) do update set nombre_corto = excluded.nombre_corto;

-- Las tres de siempre van primero con `do nothing`: en una base nueva conservan los id 1 a 3 y en producción no se
-- tocan. Las cuatro nuevas se crean con sus valores.
insert into public.categorias (
    service_code, nombre, peso_prioridad, radio_duplicado_m, ventana_dias, plazo_objetivo_dias
)
values
    ('vial', 'Pistas y veredas', 3, 50, 30, 15),
    ('residuos', 'Residuos', 2, 30, 30, 5),
    ('accesibilidad', 'Accesibilidad', 3, 25, 30, 10),
    ('alumbrado', 'Alumbrado público', 3, 40, 30, 7),
    ('parques', 'Parques y áreas verdes', 1, 50, 30, 15),
    ('agua', 'Agua y desagüe', 3, 30, 30, 3),
    ('senalizacion', 'Señalización', 2, 30, 30, 10)
on conflict (service_code) do nothing;

-- Ruteo de las siete categorías. Se une con las Zonas por nombre: si no existen (base nueva), no inserta nada.
insert into public.reglas_ruteo (categoria_id, zona_id, entidad_id)
select c.id, z.id, e.id
from (values
    ('Ciudad Universitaria UNMSM', 'vial', 'Universidad Nacional Mayor de San Marcos'),
    ('Ciudad Universitaria UNMSM', 'residuos', 'Universidad Nacional Mayor de San Marcos'),
    ('Ciudad Universitaria UNMSM', 'accesibilidad', 'Universidad Nacional Mayor de San Marcos'),
    ('Ciudad Universitaria UNMSM', 'alumbrado', 'Universidad Nacional Mayor de San Marcos'),
    ('Ciudad Universitaria UNMSM', 'parques', 'Universidad Nacional Mayor de San Marcos'),
    ('Ciudad Universitaria UNMSM', 'agua', 'Universidad Nacional Mayor de San Marcos'),
    ('Ciudad Universitaria UNMSM', 'senalizacion', 'Universidad Nacional Mayor de San Marcos'),
    ('Alrededores de la Ciudad Universitaria', 'vial', 'Municipalidad de Lima (simulada)'),
    ('Alrededores de la Ciudad Universitaria', 'accesibilidad', 'Municipalidad de Lima (simulada)'),
    ('Alrededores de la Ciudad Universitaria', 'alumbrado', 'Municipalidad de Lima (simulada)'),
    ('Alrededores de la Ciudad Universitaria', 'parques', 'Municipalidad de Lima (simulada)'),
    ('Alrededores de la Ciudad Universitaria', 'senalizacion', 'Municipalidad de Lima (simulada)'),
    ('Alrededores de la Ciudad Universitaria', 'residuos', 'Servicio de limpieza pública (simulado)'),
    ('Alrededores de la Ciudad Universitaria', 'agua', 'Sedapal (simulada)')
) as v(zona, service_code, entidad)
join public.zonas z on z.nombre = v.zona
join public.categorias c on c.service_code = v.service_code
join public.entidades e on e.nombre = v.entidad
on conflict (categoria_id, zona_id) do update set entidad_id = excluded.entidad_id;

-- ---------------------------------------------------------------------------
-- Ruteo en un solo lugar: la Zona que cubre el punto y la entidad de su regla para la categoría. Sin fila si el punto
-- está fuera de toda Zona; con entidad nula si la Zona no tiene regla (el reporte va a moderación). La usan
-- crear_reporte y entidad_que_atiende, así lo que se anuncia antes de enviar es a quien se deriva.
-- Invoker y sin permisos para la API: solo la llaman funciones security definer, que leen reglas_ruteo.
-- ---------------------------------------------------------------------------
create or replace function private.ruteo(p_lat double precision, p_lon double precision, p_categoria_id integer)
returns table (zona_id integer, entidad_id integer)
language sql
stable
set search_path = ''
as $$
    select zona.id, rr.entidad_id
    from (
        select z.id
        from public.zonas z
        where extensions.ST_Covers(z.geom, extensions.ST_SetSRID(extensions.ST_MakePoint(p_lon, p_lat), 4326))
        -- Un punto en el borde entre dos Zonas las cubre a ambas: el orden fijo hace que el anuncio y la derivación
        -- elijan siempre la misma.
        order by z.id
        limit 1
    ) as zona
    left join public.reglas_ruteo rr on rr.zona_id = zona.id and rr.categoria_id = p_categoria_id;
$$;

revoke execute on function private.ruteo(double precision, double precision, integer) from public, anon, authenticated;

-- ---------------------------------------------------------------------------
-- «Lo atenderá: X» antes de enviar. Devuelve una fila con la entidad, o ninguna si el punto está fuera de la zona
-- piloto, la categoría no existe o está inactiva, o no hay regla de ruteo (irá a moderación).
-- Security definer porque reglas_ruteo no se puede leer desde la API (rls_y_permisos: revoke all); solo expone el
-- nombre de una entidad, que ya es público. No se concede a anon: reportar exige sesión.
-- No conoce la ubicación simulada: crear_reporte manda esos reportes a moderación aunque haya regla.
-- ---------------------------------------------------------------------------
create or replace function public.entidad_que_atiende(
    p_lat double precision,
    p_lon double precision,
    p_categoria text
)
returns table (nombre text, nombre_corto text)
language sql
stable
security definer
set search_path = ''
as $$
    select e.nombre, coalesce(e.nombre_corto, e.nombre)
    from public.categorias c
    cross join lateral private.ruteo(p_lat, p_lon, c.id) r
    join public.entidades e on e.id = r.entidad_id
    where c.service_code = p_categoria
      and c.activa
      and p_lat between -90 and 90
      and p_lon between -180 and 180;
$$;

revoke execute on function public.entidad_que_atiende(double precision, double precision, text) from public, anon;
grant execute on function public.entidad_que_atiende(double precision, double precision, text) to authenticated;

-- ---------------------------------------------------------------------------
-- crear_reporte: el cuerpo de sugerencia_en_crear_reporte; solo cambia que la Zona y la entidad salen de
-- private.ruteo. Misma firma: `create or replace` conserva los permisos.
-- ---------------------------------------------------------------------------
create or replace function public.crear_reporte(
    p_cliente_id uuid,
    p_lat double precision,
    p_lon double precision,
    p_categoria_id integer,
    p_descripcion text,
    p_fotos text[],
    p_ubicacion_simulada boolean default false,
    p_direccion text default null,
    p_categoria_sugerida integer default null,
    p_confianza real default null
)
returns table (
    incidente_id uuid,
    codigo text,
    estado public.estado,
    entidad_id integer
)
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := auth.uid();
    v_usuario_id uuid;
    v_zona_id integer;
    v_entidad_id integer;
    v_estado public.estado;
    v_incidente_id uuid;
    v_reporte_id uuid;
    v_codigo text;
    v_foto text;
    v_geog extensions.geography;
    v_reportes_recientes integer;
    v_sugerida integer;
    v_confianza real;
begin
    if v_uid is null then
        raise exception 'Se requiere una sesión' using errcode = '42501';
    end if;
    if p_cliente_id is null then
        raise exception 'cliente_id es obligatorio' using errcode = '22023';
    end if;
    if p_lat is null or p_lon is null or p_lat < -90 or p_lat > 90 or p_lon < -180 or p_lon > 180 then
        raise exception 'Coordenadas inválidas' using errcode = '22023';
    end if;

    select u.id into v_usuario_id
    from public.usuarios u
    where u.id = v_uid and u.activo;

    if v_usuario_id is null then
        raise exception 'La cuenta no existe o está desactivada' using errcode = '42501';
    end if;

    -- Si el cliente reintenta el mismo envío, devolvemos el incidente original.
    perform pg_catalog.pg_advisory_xact_lock(
        pg_catalog.hashtextextended(v_uid::text || ':' || p_cliente_id::text, 0)
    );

    select r.incidente_id into v_incidente_id
    from public.reportes r
    where r.usuario_id = v_uid and r.cliente_id = p_cliente_id;

    if found then
        select i.codigo, i.status, i.entidad_id
        into v_codigo, v_estado, v_entidad_id
        from public.incidentes i
        where i.id = v_incidente_id;

        return query select v_incidente_id, v_codigo, v_estado, v_entidad_id;
        return;
    end if;

    select count(*) into v_reportes_recientes
    from public.reportes r
    where r.usuario_id = v_uid
      and r.tipo = 'original'
      and r.creado_en >= pg_catalog.now() - interval '1 hour';

    if v_reportes_recientes >= 10 then
        raise exception 'Demasiados reportes en la última hora' using errcode = '22023';
    end if;

    if not exists (
        select 1 from public.categorias c
        where c.id = p_categoria_id and c.activa
    ) then
        raise exception 'Categoría inexistente o inactiva' using errcode = '22023';
    end if;

    if p_descripcion is null or length(pg_catalog.btrim(p_descripcion)) < 10 or length(p_descripcion) > 2000 then
        raise exception 'La descripción debe tener entre 10 y 2000 caracteres' using errcode = '22023';
    end if;

    perform private.validar_fotos(p_fotos);

    -- La sugerencia es un extra para medir el acierto: nunca impide reportar. Se guarda completa (categoría activa
    -- y confianza entre 0 y 1) o no se guarda; así un reporte nunca queda con media sugerencia.
    if p_confianza >= 0 and p_confianza <= 1 then
        select c.id into v_sugerida
        from public.categorias c
        where c.id = p_categoria_sugerida and c.activa;
    end if;
    if v_sugerida is not null then
        v_confianza := p_confianza;
    end if;

    v_geog := extensions.ST_SetSRID(
        extensions.ST_MakePoint(p_lon, p_lat),
        4326
    )::extensions.geography;

    select r.zona_id, r.entidad_id into v_zona_id, v_entidad_id
    from private.ruteo(p_lat, p_lon, p_categoria_id) r;

    if v_zona_id is null then
        raise exception 'Fuera de la zona piloto' using errcode = 'P0001';
    end if;

    if v_entidad_id is null or p_ubicacion_simulada then
        v_estado := 'en_revision';
        v_entidad_id := null;
    else
        v_estado := 'derivado';
    end if;

    v_codigo := 'CVK-' || pg_catalog.lpad(
        pg_catalog.nextval('public.incidentes_codigo_seq')::text,
        6,
        '0'
    );

    insert into public.incidentes (
        codigo, categoria_id, zona_id, entidad_id, geom, direccion, status
    )
    values (
        v_codigo,
        p_categoria_id,
        v_zona_id,
        v_entidad_id,
        v_geog,
        nullif(pg_catalog.btrim(p_direccion), ''),
        v_estado
    )
    returning id into v_incidente_id;

    insert into public.reportes (
        usuario_id, cliente_id, incidente_id, tipo, descripcion, geom,
        categoria_sugerida, confianza, ubicacion_simulada
    )
    values (
        v_uid,
        p_cliente_id,
        v_incidente_id,
        'original',
        pg_catalog.btrim(p_descripcion),
        v_geog,
        v_sugerida,
        v_confianza,
        coalesce(p_ubicacion_simulada, false)
    )
    returning id into v_reporte_id;

    foreach v_foto in array p_fotos loop
        insert into public.fotos (reporte_id, storage_path)
        values (v_reporte_id, v_foto);
    end loop;

    insert into public.historial_estados (
        incidente_id, estado_anterior, estado_nuevo, comentario, autor_id
    )
    values (
        v_incidente_id, null, v_estado, 'Reporte creado', v_uid
    );

    return query select v_incidente_id, v_codigo, v_estado, v_entidad_id;
end;
$$;

revoke execute on function public.crear_reporte(
    uuid, double precision, double precision, integer, text, text[], boolean, text, integer, real
) from public, anon;
grant execute on function public.crear_reporte(
    uuid, double precision, double precision, integer, text, text[], boolean, text, integer, real
) to authenticated;

-- ---------------------------------------------------------------------------
-- Nombre corto de la entidad en la lista pública, en «Mis reportes» y en el detalle (`entidad_corta`, nula si el
-- incidente no tiene entidad). Va al final de cada fila; cambiar el tipo de retorno obliga a borrar y crear, así que
-- se repiten los cuerpos vigentes (rpc_base, ciudadano y duplicado_avisa_al_autor) sin otros cambios.
-- ---------------------------------------------------------------------------
drop function public.listar_incidentes_publicos(integer, integer, public.estado);

create function public.listar_incidentes_publicos(
    p_zona_id integer default null,
    p_categoria_id integer default null,
    p_estado public.estado default null
)
returns table (
    id uuid,
    codigo text,
    titulo text,
    categoria text,
    categoria_id integer,
    estado public.estado,
    prioridad integer,
    apoyos_count integer,
    zona text,
    lat double precision,
    lon double precision,
    creado_en timestamptz,
    entidad_corta text
)
language sql
stable
security definer
set search_path = ''
as $$
    select
        i.id,
        i.codigo,
        coalesce(
            (
                select pg_catalog.left(pg_catalog.regexp_replace(r.descripcion, '\s+', ' ', 'g'), 80)
                from public.reportes r
                where r.incidente_id = i.id
                order by r.creado_en asc
                limit 1
            ),
            c.nombre
        ) as titulo,
        c.nombre as categoria,
        i.categoria_id,
        i.status,
        i.prioridad,
        i.apoyos_count,
        z.nombre as zona,
        pg_catalog.round(extensions.ST_Y(i.geom::extensions.geometry)::numeric, 4)::double precision as lat,
        pg_catalog.round(extensions.ST_X(i.geom::extensions.geometry)::numeric, 4)::double precision as lon,
        i.creado_en,
        coalesce(e.nombre_corto, e.nombre) as entidad_corta
    from public.incidentes i
    join public.categorias c on c.id = i.categoria_id
    join public.zonas z on z.id = i.zona_id
    left join public.entidades e on e.id = i.entidad_id
    where i.status <> 'rechazado'
      and (p_zona_id is null or i.zona_id = p_zona_id)
      and (p_categoria_id is null or i.categoria_id = p_categoria_id)
      and (p_estado is null or i.status = p_estado)
    order by i.prioridad desc, i.creado_en desc
    limit 200;
$$;

revoke execute on function public.listar_incidentes_publicos(integer, integer, public.estado) from public, anon;
grant execute on function public.listar_incidentes_publicos(integer, integer, public.estado) to anon, authenticated;

drop function public.mis_incidentes();

create function public.mis_incidentes()
returns table (
    id uuid,
    codigo text,
    titulo text,
    categoria text,
    categoria_id integer,
    estado public.estado,
    apoyos_count integer,
    zona text,
    lat double precision,
    lon double precision,
    creado_en timestamptz,
    relacion text,
    desde timestamptz,
    entidad_corta text
)
language sql
stable
security definer
set search_path = ''
as $$
    with mios as (
        select r.incidente_id,
               pg_catalog.bool_or(r.tipo = 'original') as autor,
               pg_catalog.min(r.creado_en) as desde
        from public.reportes r
        where r.usuario_id = (select auth.uid())
        group by r.incidente_id
        union all
        select a.incidente_id, false, a.creado_en
        from public.apoyos a
        where a.usuario_id = (select auth.uid())
    ),
    seguidos as (
        select m.incidente_id,
               pg_catalog.bool_or(m.autor) as autor,
               pg_catalog.min(m.desde) as desde
        from mios m
        group by m.incidente_id
    )
    select
        i.id,
        i.codigo,
        coalesce(
            (
                select pg_catalog.left(pg_catalog.regexp_replace(r.descripcion, '\s+', ' ', 'g'), 80)
                from public.reportes r
                where r.incidente_id = i.id and r.tipo = 'original'
                order by r.creado_en asc
                limit 1
            ),
            c.nombre
        ),
        c.nombre,
        i.categoria_id,
        i.status,
        i.apoyos_count,
        z.nombre,
        pg_catalog.round(extensions.ST_Y(i.geom::extensions.geometry)::numeric, 4)::double precision,
        pg_catalog.round(extensions.ST_X(i.geom::extensions.geometry)::numeric, 4)::double precision,
        i.creado_en,
        case when s.autor then 'autor' else 'apoyo' end,
        s.desde,
        coalesce(e.nombre_corto, e.nombre)
    from seguidos s
    join public.incidentes i on i.id = s.incidente_id
    join public.categorias c on c.id = i.categoria_id
    join public.zonas z on z.id = i.zona_id
    left join public.entidades e on e.id = i.entidad_id
    where s.autor or i.status <> 'rechazado'
    order by s.desde desc
    limit 200;
$$;

revoke execute on function public.mis_incidentes() from public, anon;
grant execute on function public.mis_incidentes() to authenticated;

drop function public.detalle_incidente(uuid);

create function public.detalle_incidente(p_incidente_id uuid)
returns table (
    id uuid,
    codigo text,
    titulo text,
    descripcion text,
    categoria text,
    categoria_id integer,
    estado public.estado,
    prioridad integer,
    apoyos_count integer,
    zona text,
    entidad text,
    lat double precision,
    lon double precision,
    creado_en timestamptz,
    plazo_objetivo_dias integer,
    yo_apoyo boolean,
    es_mio boolean,
    mi_verificacion boolean,
    motivo_rechazo text,
    entidad_corta text
)
language sql
stable
security definer
set search_path = ''
as $$
    with yo as (
        select (select auth.uid()) as uid
    ),
    original as (
        select r.usuario_id, r.descripcion
        from public.reportes r
        where r.incidente_id = p_incidente_id and r.tipo = 'original'
        order by r.creado_en asc
        limit 1
    )
    select
        i.id,
        i.codigo,
        coalesce(
            (select pg_catalog.left(pg_catalog.regexp_replace(o.descripcion, '\s+', ' ', 'g'), 80) from original o),
            c.nombre
        ),
        (select o.descripcion from original o),
        c.nombre,
        i.categoria_id,
        i.status,
        i.prioridad,
        i.apoyos_count,
        z.nombre,
        e.nombre,
        pg_catalog.round(extensions.ST_Y(i.geom::extensions.geometry)::numeric, 4)::double precision,
        pg_catalog.round(extensions.ST_X(i.geom::extensions.geometry)::numeric, 4)::double precision,
        i.creado_en,
        c.plazo_objetivo_dias,
        exists (
            select 1 from public.apoyos a, yo
            where a.incidente_id = i.id and a.usuario_id = yo.uid
        ),
        coalesce((select o.usuario_id = yo.uid from original o, yo), false),
        (
            select v.sigue_resuelto from public.verificaciones v, yo
            where v.incidente_id = i.id and v.usuario_id = yo.uid
        ),
        case when i.status = 'rechazado' then (
            select h.comentario
            from public.historial_estados h
            where h.incidente_id = i.id and h.estado_nuevo = 'rechazado'
            order by h.creado_en desc
            limit 1
        ) end,
        coalesce(e.nombre_corto, e.nombre)
    from public.incidentes i
    join public.categorias c on c.id = i.categoria_id
    join public.zonas z on z.id = i.zona_id
    left join public.entidades e on e.id = i.entidad_id
    where i.id = p_incidente_id
      and (
          i.status <> 'rechazado'
          or coalesce((select o.usuario_id = yo.uid from original o, yo), false)
          -- Un duplicado rechazado ya no conserva sus reportes: lo ve quien recibió el aviso de rechazo.
          or exists (
              select 1 from public.notificaciones nt, yo
              where nt.incidente_id = i.id and nt.usuario_id = yo.uid and nt.estado = 'rechazado'
          )
      );
$$;

revoke execute on function public.detalle_incidente(uuid) from public, anon;
grant execute on function public.detalle_incidente(uuid) to anon, authenticated;
