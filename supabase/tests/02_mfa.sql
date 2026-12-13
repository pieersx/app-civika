begin;
create extension if not exists pgtap with schema extensions;
set search_path = public, extensions;
select no_plan();

-- MFA (docs/arquitectura.md §7.2 y ADR-27): el segundo factor es opcional hasta activarlo.
-- Moderación y entidad sin factor verificado entran con aal1; con un factor verificado,
-- solo con aal2. Un factor sin verificar no cuenta. El ciudadano no necesita segundo factor.
insert into auth.users (id, email, raw_user_meta_data)
values
    ('00000000-0000-0000-0000-0000000000a1', 'ciudadano-mfa@test.local', '{"nombre":"Ciudadano MFA"}'::jsonb),
    ('00000000-0000-0000-0000-0000000000a2', 'entidad-mfa@test.local', '{"nombre":"Entidad MFA"}'::jsonb),
    ('00000000-0000-0000-0000-0000000000a3', 'moderador-mfa@test.local', '{"nombre":"Moderación MFA"}'::jsonb);

update public.usuarios
set rol = 'entidad',
    entidad_id = (select id from public.entidades where nombre = 'Universidad Nacional Mayor de San Marcos')
where id = '00000000-0000-0000-0000-0000000000a2';

update public.usuarios
set rol = 'moderador'
where id = '00000000-0000-0000-0000-0000000000a3';

insert into public.incidentes (id, codigo, status, categoria_id, zona_id, entidad_id, geom)
values (
    '00000000-0000-0000-0000-0000000000b1',
    'MFA-0001',
    'derivado',
    (select id from public.categorias order by id limit 1),
    (select id from public.zonas order by id limit 1),
    (select id from public.entidades where nombre = 'Universidad Nacional Mayor de San Marcos'),
    extensions.ST_SetSRID(extensions.ST_MakePoint(-77.085, -12.057), 4326)::extensions.geography
);

insert into public.reportes (id, usuario_id, cliente_id, incidente_id, geom)
values (
    '00000000-0000-0000-0000-0000000000c1',
    '00000000-0000-0000-0000-0000000000a1',
    '00000000-0000-0000-0000-0000000000d1',
    '00000000-0000-0000-0000-0000000000b1',
    extensions.ST_SetSRID(extensions.ST_MakePoint(-77.085, -12.057), 4326)::extensions.geography
);

insert into public.denuncias (id, reporte_id, usuario_id, motivo)
values (
    '00000000-0000-0000-0000-0000000000e1',
    '00000000-0000-0000-0000-0000000000c1',
    '00000000-0000-0000-0000-0000000000a1',
    'Prueba de MFA'
);

insert into public.historial_estados (incidente_id, estado_nuevo, comentario)
values ('00000000-0000-0000-0000-0000000000b1', 'en_revision', 'Prueba de MFA');

insert into public.comentarios (incidente_id, autor_id, texto)
values ('00000000-0000-0000-0000-0000000000b1', '00000000-0000-0000-0000-0000000000a2', 'Comentario de prueba');

insert into public.fotos (reporte_id, storage_path)
values ('00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-0000000000a1/mfa.jpg');

insert into public.apoyos (usuario_id, incidente_id)
values ('00000000-0000-0000-0000-0000000000a1', '00000000-0000-0000-0000-0000000000b1');

insert into public.verificaciones (usuario_id, incidente_id, sigue_resuelto)
values ('00000000-0000-0000-0000-0000000000a1', '00000000-0000-0000-0000-0000000000b1', true);

-- Moderación desactivada: con aal2 tampoco ve nada (rol_actual() es nulo).
insert into auth.users (id, email, raw_user_meta_data)
values ('00000000-0000-0000-0000-0000000000a4', 'inactivo-mfa@test.local', '{"nombre":"Moderación inactiva"}'::jsonb);
update public.usuarios set rol = 'moderador', activo = false
where id = '00000000-0000-0000-0000-0000000000a4';

-- ------------------------------------------------ Sin factor verificado: basta aal1.
set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-0000000000a3","role":"authenticated","aal":"aal1"}';
select is((select count(*) from public.incidentes), 1::bigint, 'moderación sin factor y aal1 ve incidentes');
select is((select count(*) from public.reportes), 1::bigint, 'moderación sin factor y aal1 ve reportes');
select is((select count(*) from public.denuncias), 1::bigint, 'moderación sin factor y aal1 ve denuncias');
select ok((select count(*) from public.usuarios) >= 3, 'moderación sin factor y aal1 ve a los usuarios');
select lives_ok(
    $$select * from public.listar_denuncias()$$,
    'moderación sin factor y aal1 usa el panel'
);
select lives_ok(
    $$select public.resolver_denuncia('00000000-0000-0000-0000-0000000000e1', 'sin factor')$$,
    'moderación sin factor y aal1 resuelve denuncias'
);
-- Sin el claim aal en el JWT se trata como aal1.
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-0000000000a3","role":"authenticated"}';
select is((select count(*) from public.incidentes), 1::bigint, 'moderación sin factor ni claim aal ve incidentes');
reset role;

set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-0000000000a2","role":"authenticated","aal":"aal1"}';
select is((select count(*) from public.incidentes), 1::bigint, 'entidad sin factor y aal1 ve sus incidentes');
select is((select count(*) from public.reportes), 1::bigint, 'entidad sin factor y aal1 ve los reportes de su entidad');
select lives_ok(
    $$select * from public.listar_incidentes_panel()$$,
    'entidad sin factor y aal1 usa el panel'
);
select lives_ok(
    $$select * from public.cambiar_estado('00000000-0000-0000-0000-0000000000b1', 'en_atencion', 0)$$,
    'entidad sin factor y aal1 cambia el estado'
);
reset role;
select is(
    (select status from public.incidentes where id = '00000000-0000-0000-0000-0000000000b1'),
    'en_atencion'::public.estado,
    'el cambio de estado sin factor quedó guardado'
);

-- ------------------------------------------------ Un factor sin verificar no cuenta.
insert into auth.mfa_factors (id, user_id, friendly_name, factor_type, status, created_at, updated_at)
values
    ('00000000-0000-0000-0000-0000000000f2', '00000000-0000-0000-0000-0000000000a2', 'totp-entidad', 'totp', 'unverified', now(), now()),
    ('00000000-0000-0000-0000-0000000000f3', '00000000-0000-0000-0000-0000000000a3', 'totp-moderacion', 'totp', 'unverified', now(), now());

set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-0000000000a3","role":"authenticated","aal":"aal1"}';
select is((select count(*) from public.incidentes), 1::bigint, 'moderación con factor sin verificar y aal1 ve incidentes');
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-0000000000a2","role":"authenticated","aal":"aal1"}';
select is((select count(*) from public.incidentes), 1::bigint, 'entidad con factor sin verificar y aal1 ve incidentes');
reset role;

-- ------------------------------------------------ Factor verificado: aal1 ya no basta.
update auth.mfa_factors set status = 'verified'
where id in ('00000000-0000-0000-0000-0000000000f2', '00000000-0000-0000-0000-0000000000f3');

-- Moderación con factor y aal1: no ve nada interno.
set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-0000000000a3","role":"authenticated","aal":"aal1"}';
select is((select count(*) from public.incidentes), 0::bigint, 'moderación aal1 no ve incidentes');
select is((select count(*) from public.reportes), 0::bigint, 'moderación aal1 no ve reportes');
select is((select count(*) from public.denuncias), 0::bigint, 'moderación aal1 no ve denuncias');
select is((select count(*) from public.auditoria), 0::bigint, 'moderación aal1 no ve la auditoría');
select is(
    (select count(*) from public.historial_estados),
    0::bigint,
    'moderación aal1 no ve el historial'
);
select is(
    (select count(*) from public.comentarios),
    0::bigint,
    'moderación aal1 no ve comentarios'
);
select is(
    (select count(*) from public.fotos),
    0::bigint,
    'moderación aal1 no ve fotos'
);
select is(
    (select count(*) from public.verificaciones),
    0::bigint,
    'moderación aal1 no ve verificaciones'
);
select is(
    (select count(*) from public.apoyos),
    0::bigint,
    'moderación aal1 no ve apoyos'
);
select throws_ok(
    $$select public.resolver_denuncia('00000000-0000-0000-0000-0000000000e1', 'sin código')$$,
    '42501', null, 'moderación con factor y aal1 no resuelve denuncias'
);
reset role;

-- Entidad con factor y aal1: no ve incidentes ni reportes de su entidad.
set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-0000000000a2","role":"authenticated","aal":"aal1"}';
select is((select count(*) from public.incidentes), 0::bigint, 'entidad aal1 no ve incidentes');
select is((select count(*) from public.reportes), 0::bigint, 'entidad aal1 no ve reportes');
select throws_ok(
    $$select * from public.listar_incidentes_panel()$$,
    '42501', null, 'entidad con factor y aal1 no usa el panel'
);
select throws_ok(
    $$select * from public.cambiar_estado('00000000-0000-0000-0000-0000000000b1', 'resuelto', 1)$$,
    '42501', null, 'entidad con factor y aal1 no cambia el estado'
);
reset role;

-- Moderación con segundo factor (aal2): ve todo.
set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-0000000000a3","role":"authenticated","aal":"aal2"}';
select is((select count(*) from public.incidentes), 1::bigint, 'moderación aal2 ve incidentes');
select is((select count(*) from public.reportes), 1::bigint, 'moderación aal2 ve reportes');
select is((select count(*) from public.denuncias), 1::bigint, 'moderación aal2 ve denuncias');
select ok((select count(*) from public.auditoria) > 0, 'moderación aal2 ve la auditoría');
select ok((select count(*) from public.historial_estados) > 0, 'moderación aal2 ve el historial');
select is((select count(*) from public.comentarios), 1::bigint, 'moderación aal2 ve comentarios');
select is((select count(*) from public.fotos), 1::bigint, 'moderación aal2 ve fotos');
select is((select count(*) from public.apoyos), 1::bigint, 'moderación aal2 ve apoyos');
select is((select count(*) from public.verificaciones), 1::bigint, 'moderación aal2 ve verificaciones');
reset role;

-- El ciudadano sigue funcionando sin segundo factor.
set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-0000000000a1","role":"authenticated","aal":"aal1"}';
select is((select count(*) from public.reportes), 1::bigint, 'ciudadano aal1 ve su propio reporte');
select is((select count(*) from public.denuncias), 1::bigint, 'ciudadano aal1 ve su propia denuncia');
reset role;

-- Moderación con factor y aal1: solo ve su propia fila de usuarios.
set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-0000000000a3","role":"authenticated","aal":"aal1"}';
select is(
    (select count(*) from public.usuarios),
    1::bigint,
    'moderación aal1 solo ve su propia fila de usuarios'
);
-- Sin el claim aal en el JWT se trata como aal1.
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-0000000000a3","role":"authenticated"}';
select is((select count(*) from public.incidentes), 0::bigint, 'moderación sin claim aal no ve incidentes');
-- Escritura: con factor y sin aal2 la moderación no puede resolver denuncias.
update public.denuncias set resolucion = 'sin MFA' where id = '00000000-0000-0000-0000-0000000000e1';
reset role;
select is(
    (select resolucion from public.denuncias where id = '00000000-0000-0000-0000-0000000000e1'),
    'sin factor',
    'moderación aal1 no puede actualizar denuncias'
);

-- Moderación con segundo factor ve a todos los usuarios.
set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-0000000000a3","role":"authenticated","aal":"aal2"}';
select ok((select count(*) from public.usuarios) >= 3, 'moderación aal2 ve a todos los usuarios');
update public.denuncias set resolucion = 'con MFA' where id = '00000000-0000-0000-0000-0000000000e1';
reset role;
select is(
    (select resolucion from public.denuncias where id = '00000000-0000-0000-0000-0000000000e1'),
    'con MFA',
    'moderación aal2 sí puede actualizar denuncias'
);

-- Entidad con segundo factor: ve lo suyo y cambia el estado.
set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-0000000000a2","role":"authenticated","aal":"aal2"}';
select is((select count(*) from public.incidentes), 1::bigint, 'entidad aal2 ve sus incidentes');
select is((select count(*) from public.reportes), 1::bigint, 'entidad aal2 ve los reportes de su entidad');
select lives_ok(
    $$select * from public.cambiar_estado('00000000-0000-0000-0000-0000000000b1', 'resuelto', 1)$$,
    'entidad aal2 cambia el estado'
);
reset role;

-- Moderación desactivada con aal2: no ve nada.
set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-0000000000a4","role":"authenticated","aal":"aal2"}';
select is((select count(*) from public.incidentes), 0::bigint, 'moderación desactivada no ve incidentes ni con aal2');
select is((select count(*) from public.denuncias), 0::bigint, 'moderación desactivada no ve denuncias ni con aal2');
reset role;

select * from finish();
rollback;
