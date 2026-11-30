begin;
create extension if not exists pgtap with schema extensions;
set search_path = public, extensions;
select no_plan();

-- crear_reporte guarda la Sugerencia de categoría y su confianza (ADR-13) y sigue funcionando sin ellas (APK viejo).
insert into auth.users (id, email, raw_user_meta_data)
values ('00000000-0000-0000-0000-000000000901', 'sugerencia09@test.local', '{"nombre":"Ciudadana"}'::jsonb);

insert into storage.objects (bucket_id, name, owner, owner_id)
select 'fotos', '00000000-0000-0000-0000-000000000901/f' || n || '.jpg',
       '00000000-0000-0000-0000-000000000901', '00000000-0000-0000-0000-000000000901'
from generate_series(1, 6) as n;

-- Una sola firma: un overload haría ambigua la llamada de PostgREST (PGRST203).
select is(
    (select count(*) from pg_catalog.pg_proc p
     where p.proname = 'crear_reporte' and p.pronamespace = 'public'::regnamespace),
    1::bigint,
    'crear_reporte tiene una sola firma'
);
select function_privs_are(
    'public', 'crear_reporte',
    array['uuid', 'double precision', 'double precision', 'integer', 'text', 'text[]', 'boolean', 'text', 'integer', 'real'],
    'anon', array[]::text[],
    'anon no ejecuta crear_reporte'
);
select function_privs_are(
    'public', 'crear_reporte',
    array['uuid', 'double precision', 'double precision', 'integer', 'text', 'text[]', 'boolean', 'text', 'integer', 'real'],
    'authenticated', array['EXECUTE'],
    'authenticated ejecuta crear_reporte'
);
select ok(
    not has_function_privilege(
        'public',
        'public.crear_reporte(uuid, double precision, double precision, integer, text, text[], boolean, text, integer, real)',
        'execute'
    ),
    'public no ejecuta crear_reporte'
);

set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000901","role":"authenticated"}';

-- App nueva: eligió «residuos» aunque el celular sugirió «vial» con 0,82.
select lives_ok(
    $$select * from public.crear_reporte(
        p_cliente_id => '00000000-0000-0000-0000-0000000009c1',
        p_lat => -12.0565, p_lon => -77.0850,
        p_categoria_id => (select id from public.categorias where service_code = 'residuos'),
        p_descripcion => 'Basura junto a la pista principal',
        p_fotos => array['00000000-0000-0000-0000-000000000901/f1.jpg'],
        p_categoria_sugerida => (select id from public.categorias where service_code = 'vial'),
        p_confianza => 0.82
    )$$,
    'crear_reporte acepta la sugerencia y su confianza'
);

-- APK viejo: los 8 parámetros de antes, nombrados como los manda supabase-kt.
select lives_ok(
    $$select * from public.crear_reporte(
        p_cliente_id => '00000000-0000-0000-0000-0000000009c2',
        p_lat => -12.0566, p_lon => -77.0851,
        p_categoria_id => (select id from public.categorias where service_code = 'vial'),
        p_descripcion => 'Bache profundo frente a la puerta',
        p_fotos => array['00000000-0000-0000-0000-000000000901/f2.jpg'],
        p_ubicacion_simulada => false,
        p_direccion => 'Av. Universitaria 123'
    )$$,
    'un cliente viejo, sin los parámetros nuevos, sigue creando reportes'
);

-- La sugerencia es un extra: una incompleta o inválida no impide reportar y no se guarda a medias.
select lives_ok(
    $$select * from public.crear_reporte(
        p_cliente_id => '00000000-0000-0000-0000-0000000009c3',
        p_lat => -12.0567, p_lon => -77.0852,
        p_categoria_id => (select id from public.categorias where service_code = 'vial'),
        p_descripcion => 'Bache en la entrada del estacionamiento',
        p_fotos => array['00000000-0000-0000-0000-000000000901/f3.jpg'],
        p_confianza => 0.9
    )$$,
    'una confianza sin categoría sugerida no impide reportar'
);
select lives_ok(
    $$select * from public.crear_reporte(
        p_cliente_id => '00000000-0000-0000-0000-0000000009c4',
        p_lat => -12.0568, p_lon => -77.0853,
        p_categoria_id => (select id from public.categorias where service_code = 'vial'),
        p_descripcion => 'Pista agrietada frente a la biblioteca',
        p_fotos => array['00000000-0000-0000-0000-000000000901/f4.jpg'],
        p_categoria_sugerida => -1,
        p_confianza => 0.9
    )$$,
    'una categoría sugerida inexistente no impide reportar'
);
select lives_ok(
    $$select * from public.crear_reporte(
        p_cliente_id => '00000000-0000-0000-0000-0000000009c5',
        p_lat => -12.0569, p_lon => -77.0854,
        p_categoria_id => (select id from public.categorias where service_code = 'vial'),
        p_descripcion => 'Hueco grande en la pista del comedor',
        p_fotos => array['00000000-0000-0000-0000-000000000901/f5.jpg'],
        p_categoria_sugerida => (select id from public.categorias where service_code = 'vial'),
        p_confianza => 1.5
    )$$,
    'una confianza fuera de 0..1 no impide reportar'
);
reset role;

-- Una categoría desactivada nunca cuenta como sugerida (ADR-13), aunque llegue de un envío viejo de la cola.
update public.categorias set activa = false where service_code = 'accesibilidad';
set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000901","role":"authenticated"}';
select lives_ok(
    $$select * from public.crear_reporte(
        p_cliente_id => '00000000-0000-0000-0000-0000000009c6',
        p_lat => -12.0570, p_lon => -77.0855,
        p_categoria_id => (select id from public.categorias where service_code = 'vial'),
        p_descripcion => 'Vereda rota junto a la escalera',
        p_fotos => array['00000000-0000-0000-0000-000000000901/f6.jpg'],
        p_categoria_sugerida => (select id from public.categorias where service_code = 'accesibilidad'),
        p_confianza => 0.7
    )$$,
    'una sugerencia de una categoría desactivada no impide reportar'
);
reset role;

select is(
    (select row(r.categoria_id_elegida, r.categoria_sugerida, r.confianza)::text from (
        select i.categoria_id as categoria_id_elegida, r.categoria_sugerida, r.confianza
        from public.reportes r join public.incidentes i on i.id = r.incidente_id
        where r.cliente_id = '00000000-0000-0000-0000-0000000009c1') r),
    row((select id from public.categorias where service_code = 'residuos'),
        (select id from public.categorias where service_code = 'vial'),
        0.82::real)::text,
    'guarda la categoría sugerida (no la elegida) y su confianza'
);
select is(
    (select row(r.categoria_sugerida, r.confianza)::text
     from public.reportes r where r.cliente_id = '00000000-0000-0000-0000-0000000009c2'),
    row(null::integer, null::real)::text,
    'sin sugerencia no inventa una: ambas columnas quedan nulas'
);
select is(
    (select count(*) from public.reportes r
     where r.cliente_id in ('00000000-0000-0000-0000-0000000009c3', '00000000-0000-0000-0000-0000000009c4',
                            '00000000-0000-0000-0000-0000000009c5', '00000000-0000-0000-0000-0000000009c6')
       and (r.categoria_sugerida is not null or r.confianza is not null)),
    0::bigint,
    'una sugerencia incompleta, inválida o de una categoría desactivada no se guarda'
);

-- La consulta de acierto de docs/arquitectura.md (ADR-13) cuenta solo los reportes con sugerencia: 0 de 1.
select is(
    (select row(count(*), count(*) filter (where r.categoria_sugerida = i.categoria_id))::text
     from public.reportes r join public.incidentes i on i.id = r.incidente_id
     where r.categoria_sugerida is not null and r.confianza is not null
       and r.usuario_id = '00000000-0000-0000-0000-000000000901'),
    row(1::bigint, 0::bigint)::text,
    'la medición del acierto ve la sugerencia y la compara con la elegida'
);

select * from finish();
rollback;
