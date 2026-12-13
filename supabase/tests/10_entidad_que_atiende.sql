begin;
create extension if not exists pgtap with schema extensions;
set search_path = public, extensions;
select no_plan();

-- «Lo atenderá: X» antes de enviar (ADR-26) y nombre corto de la entidad en las listas y el detalle.
-- Lee los datos del seed: se ejecuta sobre una base recién reseteada (`supabase db reset`), sin demo.sql.

select function_privs_are(
    'public', 'entidad_que_atiende', array['double precision', 'double precision', 'text'],
    'anon', array[]::text[],
    'anon no ejecuta entidad_que_atiende: reportar exige sesión'
);
select function_privs_are(
    'public', 'entidad_que_atiende', array['double precision', 'double precision', 'text'],
    'authenticated', array['EXECUTE'],
    'authenticated ejecuta entidad_que_atiende'
);
select ok(
    not has_function_privilege(
        'public', 'public.entidad_que_atiende(double precision, double precision, text)', 'execute'
    ),
    'public no ejecuta entidad_que_atiende'
);
select ok(
    not has_function_privilege('authenticated', 'private.ruteo(double precision, double precision, integer)', 'execute')
    and not has_function_privilege('anon', 'private.ruteo(double precision, double precision, integer)', 'execute'),
    'la función interna de ruteo no se ejecuta desde la API'
);

insert into auth.users (id, email, raw_user_meta_data)
values ('00000000-0000-0000-0000-000000001001', 'ruteo10@test.local', '{"nombre":"Ciudadana"}'::jsonb);

set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000001001","role":"authenticated"}';

select results_eq(
    $$select nombre, nombre_corto from public.entidad_que_atiende(-12.0575, -77.0845, 'alumbrado')$$,
    $$values ('Universidad Nacional Mayor de San Marcos'::text, 'UNMSM'::text)$$,
    'dentro del campus lo atiende la universidad'
);
select results_eq(
    $$select nombre, nombre_corto from public.entidad_que_atiende(-12.0560, -77.0960, 'agua')$$,
    $$values ('Servicio de Agua Potable y Alcantarillado de Lima (Sedapal)'::text, 'Sedapal'::text)$$,
    'en los alrededores el agua la atiende Sedapal'
);
select results_eq(
    $$select nombre, nombre_corto from public.entidad_que_atiende(-12.0560, -77.0960, 'residuos')$$,
    $$values ('Municipalidad Metropolitana de Lima'::text, 'Municipalidad de Lima'::text)$$,
    'en los alrededores los residuos los atiende la Municipalidad Metropolitana de Lima'
);
select results_eq(
    $$select nombre, nombre_corto from public.entidad_que_atiende(-12.0560, -77.0960, 'alumbrado')$$,
    $$values ('Pluz Energía Perú'::text, 'Pluz Energía'::text)$$,
    'en los alrededores el alumbrado lo atiende Pluz Energía'
);
select results_eq(
    $$select nombre_corto from public.entidad_que_atiende(-12.0560, -77.0960, 'senalizacion')$$,
    $$values ('Municipalidad de Lima'::text)$$,
    'en los alrededores la señalización la atiende la municipalidad'
);
select is_empty(
    $$select * from public.entidad_que_atiende(-12.0464, -77.0428, 'vial')$$,
    'fuera de la zona piloto no hay entidad'
);
select is_empty(
    $$select * from public.entidad_que_atiende(-12.0575, -77.0845, 'no_existe')$$,
    'una categoría desconocida no tiene entidad'
);
select is_empty(
    $$select * from public.entidad_que_atiende(null, -77.0845, 'vial')$$,
    'sin coordenadas no hay entidad (y no falla)'
);

-- Sin regla de ruteo irá a moderación: no hay entidad que mostrar.
reset role;
delete from public.reglas_ruteo r
using public.categorias c, public.zonas z
where r.categoria_id = c.id and r.zona_id = z.id
  and c.service_code = 'parques' and z.nombre = 'Alrededores de la Ciudad Universitaria';
set local role authenticated;
select is_empty(
    $$select * from public.entidad_que_atiende(-12.0560, -77.0960, 'parques')$$,
    'sin regla de ruteo no hay entidad: el reporte irá a moderación'
);

-- Una categoría desactivada no se puede reportar: tampoco tiene entidad.
reset role;
update public.categorias set activa = false where service_code = 'alumbrado';
set local role authenticated;
select is_empty(
    $$select * from public.entidad_que_atiende(-12.0575, -77.0845, 'alumbrado')$$,
    'una categoría inactiva no tiene entidad'
);

-- crear_reporte usa la misma regla: lo que se anunció antes de enviar es a quien se deriva.
reset role;
insert into storage.objects (bucket_id, name, owner, owner_id)
values ('fotos', '00000000-0000-0000-0000-000000001001/f1.jpg',
        '00000000-0000-0000-0000-000000001001', '00000000-0000-0000-0000-000000001001');
set local role authenticated;
create temp table t10_creado on commit drop as
select * from public.crear_reporte(
    p_cliente_id => '00000000-0000-0000-0000-00000000a001',
    p_lat => -12.0560, p_lon => -77.0960,
    p_categoria_id => (select id from public.categorias where service_code = 'agua'),
    p_descripcion => 'Buzón de desagüe rebalsando en la vereda',
    p_fotos => array['00000000-0000-0000-0000-000000001001/f1.jpg']
);
reset role;
grant select on t10_creado to authenticated, anon;
set local role authenticated;
select is(
    (select e.nombre_corto from t10_creado t join public.entidades e on e.id = t.entidad_id),
    'Sedapal',
    'crear_reporte deriva a la misma entidad que anunció entidad_que_atiende'
);

-- Nombre corto en la lista pública, en «Mis reportes» y en el detalle.
select is(
    (select l.entidad_corta from public.listar_incidentes_publicos() l
     where l.id = (select incidente_id from t10_creado)),
    'Sedapal',
    'la lista pública trae el nombre corto de la entidad'
);
select is(
    (select m.entidad_corta from public.mis_incidentes() m
     where m.id = (select incidente_id from t10_creado)),
    'Sedapal',
    '«Mis reportes» trae el nombre corto de la entidad'
);
select is(
    (select d.entidad_corta from public.detalle_incidente((select incidente_id from t10_creado)) d),
    'Sedapal',
    'el detalle trae el nombre corto de la entidad'
);

-- Un incidente sin entidad (en revisión) llega con el nombre corto nulo; anon también lo lee.
reset role;
insert into public.incidentes (id, codigo, categoria_id, zona_id, entidad_id, geom, status)
select '00000000-0000-0000-0000-00000000b001', 'T10-001', c.id, z.id, null,
       ST_SetSRID(ST_MakePoint(-77.0845, -12.0575), 4326)::geography, 'en_revision'
from public.categorias c, public.zonas z
where c.service_code = 'vial' and z.nombre = 'Ciudad Universitaria UNMSM';
set local role anon;
set local request.jwt.claims = '{"role":"anon"}';
select ok(
    (select entidad_corta is null from public.listar_incidentes_publicos()
     where id = '00000000-0000-0000-0000-00000000b001'),
    'sin entidad, el nombre corto llega nulo'
);
select is(
    (select count(*) from public.listar_incidentes_publicos() where entidad_corta = 'Sedapal'),
    1::bigint,
    'anon lee el nombre corto en la lista pública'
);

select * from finish();
rollback;
