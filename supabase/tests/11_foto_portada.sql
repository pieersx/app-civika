begin;
create extension if not exists pgtap with schema extensions;
set search_path = public, extensions;
select no_plan();

-- Miniatura de las tarjetas: `foto_portada` de la lista pública y de «Mis reportes» es la ruta de la primera foto
-- visible (la misma regla que fotos_incidente y la política de Storage): nunca una foto oculta ni la de un incidente
-- rechazado. Lee los datos del seed: se ejecuta sobre una base recién reseteada, sin demo.sql.

insert into auth.users (id, email, raw_user_meta_data)
values
    ('00000000-0000-0000-0000-000000001101', 'portada11@test.local', '{"nombre":"Autora"}'::jsonb),
    ('00000000-0000-0000-0000-000000001102', 'portada11b@test.local', '{"nombre":"Vecino"}'::jsonb);

insert into storage.objects (bucket_id, name, owner, owner_id)
values
    ('fotos', '00000000-0000-0000-0000-000000001101/p1.jpg',
     '00000000-0000-0000-0000-000000001101', '00000000-0000-0000-0000-000000001101'),
    ('fotos', '00000000-0000-0000-0000-000000001101/p2.jpg',
     '00000000-0000-0000-0000-000000001101', '00000000-0000-0000-0000-000000001101');

set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000001101","role":"authenticated"}';

create temp table t11_a on commit drop as
select * from public.crear_reporte(
    p_cliente_id => '00000000-0000-0000-0000-00000000b101',
    p_lat => -12.0575, p_lon => -77.0845,
    p_categoria_id => (select id from public.categorias where service_code = 'alumbrado'),
    p_descripcion => 'Poste apagado frente a la biblioteca central',
    p_fotos => array['00000000-0000-0000-0000-000000001101/p1.jpg']
);
create temp table t11_b on commit drop as
select * from public.crear_reporte(
    p_cliente_id => '00000000-0000-0000-0000-00000000b102',
    p_lat => -12.0570, p_lon => -77.0840,
    p_categoria_id => (select id from public.categorias where service_code = 'residuos'),
    p_descripcion => 'Basura acumulada junto al paradero interno',
    p_fotos => array['00000000-0000-0000-0000-000000001101/p2.jpg']
);

reset role;
grant select on t11_a, t11_b to authenticated, anon;

-- Un apoyo con foto, posterior al reporte original: la portada sigue siendo la del original.
insert into storage.objects (bucket_id, name, owner, owner_id)
values ('fotos', '00000000-0000-0000-0000-000000001102/apoyo.jpg',
        '00000000-0000-0000-0000-000000001102', '00000000-0000-0000-0000-000000001102');
with r as (
    insert into public.reportes (usuario_id, cliente_id, incidente_id, tipo, descripcion, geom, creado_en)
    select '00000000-0000-0000-0000-000000001102', '00000000-0000-0000-0000-00000000b103', a.incidente_id,
           'apoyo', null, i.geom, pg_catalog.now() + interval '1 minute'
    from t11_a a join public.incidentes i on i.id = a.incidente_id
    returning id
)
insert into public.fotos (reporte_id, storage_path)
select r.id, '00000000-0000-0000-0000-000000001102/apoyo.jpg' from r;

set local role authenticated;

select is(
    (select l.foto_portada from public.listar_incidentes_publicos() l where l.id = (select incidente_id from t11_a)),
    '00000000-0000-0000-0000-000000001101/p1.jpg',
    'la portada de la lista pública es la foto del reporte original'
);
select is(
    (select m.foto_portada from public.mis_incidentes() m where m.id = (select incidente_id from t11_a)),
    '00000000-0000-0000-0000-000000001101/p1.jpg',
    '«Mis reportes» trae la misma portada'
);
select is(
    (select m.foto_portada from public.mis_incidentes() m where m.id = (select incidente_id from t11_a)),
    (select f.ruta from public.fotos_incidente((select incidente_id from t11_a)) f limit 1),
    'la portada es la primera foto del detalle'
);

-- Sin sesión también se ve: la foto es pública si no está oculta y el incidente no fue rechazado.
reset role;
set local role anon;
set local request.jwt.claims = '{"role":"anon"}';
select is(
    (select l.foto_portada from public.listar_incidentes_publicos() l where l.id = (select incidente_id from t11_b)),
    '00000000-0000-0000-0000-000000001101/p2.jpg',
    'anon recibe la portada de un incidente público'
);

-- Una foto oculta por moderación nunca es portada: pasa a serlo la siguiente visible.
reset role;
update public.fotos set oculta = true where storage_path = '00000000-0000-0000-0000-000000001101/p1.jpg';
set local role anon;
select is(
    (select l.foto_portada from public.listar_incidentes_publicos() l where l.id = (select incidente_id from t11_a)),
    '00000000-0000-0000-0000-000000001102/apoyo.jpg',
    'con la foto del original oculta, la portada es la siguiente visible'
);

reset role;
update public.fotos set oculta = true where storage_path = '00000000-0000-0000-0000-000000001102/apoyo.jpg';
set local role anon;
select is(
    (select l.foto_portada from public.listar_incidentes_publicos() l where l.id = (select incidente_id from t11_a)),
    null,
    'con todas las fotos ocultas no hay portada'
);
reset role;
set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000001101","role":"authenticated"}';
select is(
    (select m.foto_portada from public.mis_incidentes() m where m.id = (select incidente_id from t11_a)),
    null,
    'la autora tampoco recibe como portada una foto oculta'
);

-- Un incidente sin fotos no tiene portada (y sigue en la lista).
reset role;
delete from public.fotos f using public.reportes r
where r.id = f.reporte_id and r.incidente_id = (select incidente_id from t11_b);
set local role anon;
select results_eq(
    $$select l.foto_portada from public.listar_incidentes_publicos() l where l.id = (select incidente_id from t11_b)$$,
    $$values (null::text)$$,
    'un incidente sin fotos sale en la lista con la portada nula'
);

-- Un incidente rechazado no muestra portada ni a su autora, aunque lo siga viendo en «Mis reportes».
reset role;
insert into storage.objects (bucket_id, name, owner, owner_id)
values ('fotos', '00000000-0000-0000-0000-000000001101/p3.jpg',
        '00000000-0000-0000-0000-000000001101', '00000000-0000-0000-0000-000000001101');
insert into public.fotos (reporte_id, storage_path)
select r.id, '00000000-0000-0000-0000-000000001101/p3.jpg'
from public.reportes r where r.incidente_id = (select incidente_id from t11_b) and r.tipo = 'original';
update public.incidentes set status = 'rechazado' where id = (select incidente_id from t11_b);
set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000001101","role":"authenticated"}';
select results_eq(
    $$select m.foto_portada from public.mis_incidentes() m where m.id = (select incidente_id from t11_b)$$,
    $$values (null::text)$$,
    'un incidente rechazado sale en «Mis reportes» de su autora sin portada'
);

-- Mismos permisos que antes: la columna nueva no abre nada.
reset role;
select function_privs_are(
    'public', 'listar_incidentes_publicos', array['integer', 'integer', 'public.estado'],
    'anon', array['EXECUTE'], 'anon sigue ejecutando listar_incidentes_publicos'
);
select function_privs_are(
    'public', 'mis_incidentes', array[]::text[],
    'anon', array[]::text[], 'anon sigue sin ejecutar mis_incidentes'
);
select function_privs_are(
    'public', 'mis_incidentes', array[]::text[],
    'authenticated', array['EXECUTE'], 'authenticated ejecuta mis_incidentes'
);
select ok(
    not has_function_privilege('public', 'public.listar_incidentes_publicos(integer, integer, public.estado)', 'execute')
    and not has_function_privilege('public', 'public.mis_incidentes()', 'execute'),
    'public no ejecuta las listas'
);
select is(
    (select p.proconfig from pg_catalog.pg_proc p where p.oid = 'public.listar_incidentes_publicos(integer, integer, public.estado)'::regprocedure),
    array['search_path=""'],
    'listar_incidentes_publicos fija search_path vacío'
);
select is(
    (select p.proconfig from pg_catalog.pg_proc p where p.oid = 'public.mis_incidentes()'::regprocedure),
    array['search_path=""'],
    'mis_incidentes fija search_path vacío'
);

select * from finish();
rollback;
