-- Miniatura en las tarjetas de la lista pública y de «Mis reportes»: `foto_portada` es la ruta (storage_path) de la
-- primera foto visible del incidente, con la misma regla y el mismo orden que fotos_incidente (la primera foto del
-- detalle): nunca una foto oculta ni la de un incidente rechazado, aunque quien pregunta sea su autor. La app la firma
-- con su propio JWT (ADR-19); la política fotos_lectura_visible la deja leer a cualquiera, como en el detalle.
--
-- La columna va al final de cada fila. Cambiar el tipo de retorno obliga a borrar y crear, así que se repiten los
-- cuerpos vigentes (categorias_y_entidad_que_atiende) sin otros cambios, con los mismos permisos.
-- Idempotente: `drop function if exists` y `create function` en la misma migración.

drop function if exists public.listar_incidentes_publicos(integer, integer, public.estado);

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
    entidad_corta text,
    foto_portada text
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
        coalesce(e.nombre_corto, e.nombre) as entidad_corta,
        (
            select f.storage_path
            from public.fotos f
            join public.reportes r on r.id = f.reporte_id
            where r.incidente_id = i.id
              and not f.oculta
              and i.status <> 'rechazado'
            order by r.creado_en asc, f.id asc
            limit 1
        ) as foto_portada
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

drop function if exists public.mis_incidentes();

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
    entidad_corta text,
    foto_portada text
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
        coalesce(e.nombre_corto, e.nombre),
        (
            select f.storage_path
            from public.fotos f
            join public.reportes r on r.id = f.reporte_id
            where r.incidente_id = i.id
              and not f.oculta
              and i.status <> 'rechazado'
            order by r.creado_en asc, f.id asc
            limit 1
        )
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
