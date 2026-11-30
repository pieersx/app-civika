-- Indicadores públicos por Zona (RF-14, ADR-23). El cálculo que usaba el panel se extrae a una función privada que
-- comparten `indicadores_panel` y la nueva RPC pública `indicadores_publicos`: una sola fuente de verdad.

-- ---------------------------------------------------------------------------
-- Incidentes de la ventana con su tiempo de atención. La ventana va de 7 a 365
-- días (90 por defecto) y se cuenta en días de calendario de America/Lima. El
-- tiempo de atención va de la creación a la última entrada «Resuelto» del
-- historial y solo existe si el Incidente sigue resuelto. Con `p_todas` cuenta
-- todo el piloto; si no, solo los Incidentes de `p_entidad_id`. Incluye los
-- rechazados, como el panel. No es `security definer`: solo la llaman las RPC.
-- ---------------------------------------------------------------------------
create or replace function private.incidentes_indicadores(
    p_dias integer,
    p_todas boolean,
    p_entidad_id integer
)
returns table (
    id uuid,
    categoria_id integer,
    categoria text,
    plazo_objetivo_dias integer,
    zona_id integer,
    zona text,
    status public.estado,
    creado date,
    resuelto date,
    dias_resolucion integer,
    dias_abierto integer
)
language sql
stable
set search_path = ''
as $$
    with hoy as (
        select (pg_catalog.timezone('America/Lima', pg_catalog.now()))::date as dia
    ),
    base as (
        select
            i.id,
            i.categoria_id,
            c.nombre as categoria,
            c.plazo_objetivo_dias,
            i.zona_id,
            z.nombre as zona,
            i.status,
            (pg_catalog.timezone('America/Lima', i.creado_en))::date as creado,
            (
                select (pg_catalog.timezone('America/Lima', pg_catalog.max(h.creado_en)))::date
                from public.historial_estados h
                where h.incidente_id = i.id and h.estado_nuevo = 'resuelto'
            ) as resuelto
        from public.incidentes i
        join public.categorias c on c.id = i.categoria_id
        join public.zonas z on z.id = i.zona_id
        cross join hoy
        where (p_todas or i.entidad_id = p_entidad_id)
          and (pg_catalog.timezone('America/Lima', i.creado_en))::date
              >= hoy.dia - least(greatest(coalesce(p_dias, 90), 7), 365)
    )
    select
        b.*,
        case when b.status = 'resuelto' and b.resuelto is not null
             then greatest(b.resuelto - b.creado, 0) end as dias_resolucion,
        greatest(hoy.dia - b.creado, 0) as dias_abierto
    from base b
    cross join hoy;
$$;

revoke execute on function private.incidentes_indicadores(integer, boolean, integer) from public, anon, authenticated;

-- ---------------------------------------------------------------------------
-- Indicadores del panel: misma firma y mismas cifras; ahora lee los Incidentes
-- de la función compartida. El único cambio del JSON es aditivo: `por_zona`
-- trae también `tiempo_promedio_dias`, la cifra que muestra la app pública.
-- ---------------------------------------------------------------------------
create or replace function public.indicadores_panel(p_dias integer default 90)
returns json
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
    v_usuario public.usuarios := private.exigir_panel();
    v_dias integer := least(greatest(coalesce(p_dias, 90), 7), 365);
    v_hoy date := (pg_catalog.timezone('America/Lima', pg_catalog.now()))::date;
    v_desde date := v_hoy - v_dias;
    v_resultado json;
begin
    with calc as (
        select *
        from private.incidentes_indicadores(v_dias, v_usuario.rol = 'moderador', v_usuario.entidad_id)
    ),
    semanas as (
        select (pg_catalog.date_trunc('week', v_hoy::timestamp)::date - (n * 7)) as semana
        from pg_catalog.generate_series(0, 7) as n
    )
    select pg_catalog.json_build_object(
        'desde', v_desde,
        'hasta', v_hoy,
        'total', (select count(*) from calc),
        'abiertos', (select count(*) from calc k where k.status in ('reportado', 'en_revision', 'derivado')),
        'en_atencion', (select count(*) from calc k where k.status = 'en_atencion'),
        'resueltos', (select count(*) from calc k where k.status = 'resuelto'),
        'rechazados', (select count(*) from calc k where k.status = 'rechazado'),
        'vencidos', (
            select count(*) from calc k
            where k.status not in ('resuelto', 'rechazado') and k.dias_abierto > k.plazo_objetivo_dias
        ),
        'tiempo_promedio_dias', (select pg_catalog.round(pg_catalog.avg(k.dias_resolucion), 1) from calc k),
        'pct_dentro_plazo', (
            select pg_catalog.round(
                100.0 * count(*) filter (where k.dias_resolucion <= k.plazo_objetivo_dias)
                / nullif(count(*), 0), 1
            )
            from calc k
            where k.dias_resolucion is not null
        ),
        'por_categoria', coalesce((
            select pg_catalog.json_agg(t order by t.total desc)
            from (
                select
                    k.categoria_id,
                    k.categoria,
                    pg_catalog.max(k.plazo_objetivo_dias) as plazo_objetivo_dias,
                    count(*) as total,
                    count(*) filter (where k.status = 'resuelto') as resueltos,
                    count(*) filter (
                        where k.status not in ('resuelto', 'rechazado') and k.dias_abierto > k.plazo_objetivo_dias
                    ) as vencidos,
                    pg_catalog.round(pg_catalog.avg(k.dias_resolucion), 1) as tiempo_promedio_dias,
                    pg_catalog.round(
                        100.0 * count(*) filter (where k.dias_resolucion <= k.plazo_objetivo_dias)
                        / nullif(count(*) filter (where k.dias_resolucion is not null), 0), 1
                    ) as pct_dentro_plazo
                from calc k
                group by k.categoria_id, k.categoria
            ) t
        ), '[]'::json),
        'por_zona', coalesce((
            select pg_catalog.json_agg(t order by t.total desc)
            from (
                select
                    k.zona_id,
                    k.zona,
                    count(*) as total,
                    count(*) filter (where k.status not in ('resuelto', 'rechazado')) as abiertos,
                    count(*) filter (where k.status = 'resuelto') as resueltos,
                    pg_catalog.round(
                        100.0 * count(*) filter (where k.dias_resolucion <= k.plazo_objetivo_dias)
                        / nullif(count(*) filter (where k.dias_resolucion is not null), 0), 1
                    ) as pct_dentro_plazo,
                    pg_catalog.round(pg_catalog.avg(k.dias_resolucion), 1) as tiempo_promedio_dias
                from calc k
                group by k.zona_id, k.zona
            ) t
        ), '[]'::json),
        'serie', (
            select pg_catalog.json_agg(t order by t.semana)
            from (
                select
                    s.semana,
                    (select count(*) from calc k where k.creado >= s.semana and k.creado < s.semana + 7) as creados,
                    (
                        select count(*) from calc k
                        where k.status = 'resuelto' and k.resuelto >= s.semana and k.resuelto < s.semana + 7
                    ) as resueltos
                from semanas s
            ) t
        )
    ) into v_resultado;

    return v_resultado;
end;
$$;

revoke execute on function public.indicadores_panel(integer) from public, anon;
grant execute on function public.indicadores_panel(integer) to authenticated;

-- ---------------------------------------------------------------------------
-- Indicadores públicos: una fila por Zona con las cifras del panel de
-- moderación en su ventana por defecto (90 días). Como en el panel, recibidos
-- incluye los rechazados: solo se publica su conteo, nunca su contenido. Con
-- menos de 5 Incidentes las cifras van nulas y `datos_insuficientes`, porque un
-- promedio de tan pocos casos no es representativo. Sin datos personales.
-- ---------------------------------------------------------------------------
create or replace function public.indicadores_publicos()
returns table (
    zona_id integer,
    zona text,
    recibidos bigint,
    resueltos bigint,
    tiempo_promedio_dias numeric,
    pct_dentro_plazo numeric,
    datos_insuficientes boolean
)
language sql
stable
security definer
set search_path = ''
as $$
    with por_zona as (
        select
            k.zona_id,
            count(*) as recibidos,
            count(*) filter (where k.status = 'resuelto') as resueltos,
            pg_catalog.round(pg_catalog.avg(k.dias_resolucion), 1) as tiempo_promedio_dias,
            pg_catalog.round(
                100.0 * count(*) filter (where k.dias_resolucion <= k.plazo_objetivo_dias)
                / nullif(count(*) filter (where k.dias_resolucion is not null), 0), 1
            ) as pct_dentro_plazo
        from private.incidentes_indicadores(90, true, null) k
        group by k.zona_id
    ),
    filas as (
        select z.id, z.nombre, p.*, coalesce(p.recibidos, 0) < 5 as insuficiente
        from public.zonas z
        left join por_zona p on p.zona_id = z.id
    )
    select
        s.id,
        s.nombre,
        case when not s.insuficiente then s.recibidos end,
        case when not s.insuficiente then s.resueltos end,
        case when not s.insuficiente then s.tiempo_promedio_dias end,
        case when not s.insuficiente then s.pct_dentro_plazo end,
        s.insuficiente
    from filas s
    order by s.nombre;
$$;

revoke execute on function public.indicadores_publicos() from public, anon;
grant execute on function public.indicadores_publicos() to anon, authenticated;
