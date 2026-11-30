begin;
create extension if not exists pgtap with schema extensions;
set search_path = public, extensions;
select no_plan();

-- Indicadores públicos por Zona (RF-14): mismas cifras que el panel, sin cuenta y con umbral de 5 Incidentes.
-- Usa zonas propias para no depender de otros datos de la base. «Pistas y veredas» tiene un Plazo objetivo de 15 días.
insert into public.zonas (nombre, tipo, geom)
values
    ('Zona de prueba 08 A', 'distrito', ST_Multi(ST_MakeEnvelope(-77.20, -12.20, -77.19, -12.19, 4326))),
    ('Zona de prueba 08 B', 'distrito', ST_Multi(ST_MakeEnvelope(-77.18, -12.20, -77.17, -12.19, 4326))),
    ('Zona de prueba 08 C', 'distrito', ST_Multi(ST_MakeEnvelope(-77.16, -12.20, -77.15, -12.19, 4326)));

insert into auth.users (id, email, raw_user_meta_data)
values ('00000000-0000-0000-0000-000000000801', 'moderacion08@test.local', '{"nombre":"Moderación 08"}'::jsonb);
update public.usuarios set rol = 'moderador' where id = '00000000-0000-0000-0000-000000000801';

-- dias: hace cuántos días se creó; resuelto_hace: hace cuántos días pasó a «Resuelto» (null si nunca).
create temporary table casos_08 (codigo text, zona text, estado text, dias integer, resuelto_hace integer) on commit drop;
insert into casos_08 values
    -- A: 6 Incidentes en la ventana de 90 días (el rechazado también cuenta, como en el panel) y uno fuera.
    ('T08-A1', 'Zona de prueba 08 A', 'resuelto', 10, 4),      -- 6 días, dentro del plazo
    ('T08-A2', 'Zona de prueba 08 A', 'resuelto', 5, 3),       -- 2 días, dentro del plazo
    ('T08-A3', 'Zona de prueba 08 A', 'resuelto', 30, 10),     -- 20 días, fuera del plazo
    ('T08-A4', 'Zona de prueba 08 A', 'rechazado', 3, null),
    ('T08-A5', 'Zona de prueba 08 A', 'derivado', 2, null),
    ('T08-A6', 'Zona de prueba 08 A', 'en_atencion', 20, null),
    ('T08-A7', 'Zona de prueba 08 A', 'resuelto', 200, 150),   -- fuera de la ventana
    -- B: 4 Incidentes, por debajo del umbral.
    ('T08-B1', 'Zona de prueba 08 B', 'resuelto', 8, 1),
    ('T08-B2', 'Zona de prueba 08 B', 'reportado', 1, null),
    ('T08-B3', 'Zona de prueba 08 B', 'reportado', 1, null),
    ('T08-B4', 'Zona de prueba 08 B', 'en_revision', 2, null),
    -- C: exactamente 5, en el umbral, ninguno resuelto.
    ('T08-C1', 'Zona de prueba 08 C', 'reportado', 1, null),
    ('T08-C2', 'Zona de prueba 08 C', 'reportado', 2, null),
    ('T08-C3', 'Zona de prueba 08 C', 'derivado', 3, null),
    ('T08-C4', 'Zona de prueba 08 C', 'en_atencion', 4, null),
    ('T08-C5', 'Zona de prueba 08 C', 'en_revision', 5, null);

insert into public.incidentes (codigo, categoria_id, zona_id, geom, status, creado_en)
select k.codigo, c.id, z.id, ST_SetSRID(ST_MakePoint(-77.195, -12.195), 4326)::geography, k.estado::public.estado,
       now() - make_interval(days => k.dias)
from casos_08 k
join public.zonas z on z.nombre = k.zona
cross join public.categorias c
where c.service_code = 'vial';

insert into public.historial_estados (incidente_id, estado_anterior, estado_nuevo, creado_en)
select i.id, 'en_atencion', 'resuelto', now() - make_interval(days => k.resuelto_hace)
from casos_08 k
join public.incidentes i on i.codigo = k.codigo
where k.resuelto_hace is not null;

-- ---------------------------------------------------------------- Sin cuenta
set local role anon;
set local request.jwt.claims = '{"role":"anon"}';

select lives_ok($$select * from public.indicadores_publicos()$$, 'los indicadores públicos se leen sin cuenta');
select is(
    (select count(*) from public.indicadores_publicos()),
    (select count(*) from public.zonas),
    'hay una fila por Zona, aunque no tenga Incidentes'
);
select results_eq(
    $$select recibidos, resueltos, tiempo_promedio_dias, pct_dentro_plazo, datos_insuficientes
      from public.indicadores_publicos() where zona = 'Zona de prueba 08 A'$$,
    $$values (6::bigint, 3::bigint, 9.3::numeric, 66.7::numeric, false)$$,
    'la Zona A cuenta los 6 Incidentes de la ventana, 3 resueltos en 9,3 días de promedio y 66,7 % dentro del plazo'
);
select results_eq(
    $$select recibidos, resueltos, tiempo_promedio_dias, pct_dentro_plazo, datos_insuficientes
      from public.indicadores_publicos() where zona = 'Zona de prueba 08 B'$$,
    $$values (null::bigint, null::bigint, null::numeric, null::numeric, true)$$,
    'con menos de 5 Incidentes la Zona no muestra cifras: «datos insuficientes»'
);
select results_eq(
    $$select recibidos, resueltos, tiempo_promedio_dias, pct_dentro_plazo, datos_insuficientes
      from public.indicadores_publicos() where zona = 'Zona de prueba 08 C'$$,
    $$values (5::bigint, 0::bigint, null::numeric, null::numeric, false)$$,
    'con exactamente 5 Incidentes ya se muestran las cifras (sin resueltos no hay promedio ni porcentaje)'
);
select is(
    (select array_agg(c order by c)
     from (select json_object_keys(row_to_json(t)) as c from public.indicadores_publicos() t limit 7) k),
    array['datos_insuficientes', 'pct_dentro_plazo', 'recibidos', 'resueltos', 'tiempo_promedio_dias', 'zona', 'zona_id'],
    'solo devuelve cifras agregadas por Zona, sin datos personales'
);
reset role;

set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000801","role":"authenticated"}';
select lives_ok($$select * from public.indicadores_publicos()$$, 'también los lee un usuario con sesión, sin MFA');
reset role;

-- ---------------------------------------------------------------- Igualdad con el panel
-- El panel de moderación ve todo el piloto con la misma ventana por defecto (90 días).
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000801","role":"authenticated","aal":"aal2"}';
select results_eq(
    $$select p.zona, p.recibidos, p.resueltos, p.tiempo_promedio_dias, p.pct_dentro_plazo
      from public.indicadores_publicos() p
      where p.zona like 'Zona de prueba 08 %' and not p.datos_insuficientes
      order by p.zona$$,
    $$select z ->> 'zona', (z ->> 'total')::bigint, (z ->> 'resueltos')::bigint,
             (z ->> 'tiempo_promedio_dias')::numeric, (z ->> 'pct_dentro_plazo')::numeric
      from json_array_elements(public.indicadores_panel(90) -> 'por_zona') z
      where z ->> 'zona' like 'Zona de prueba 08 %' and z ->> 'zona' <> 'Zona de prueba 08 B'
      order by 1$$,
    'recibidos, resueltos, tiempo promedio y % dentro del plazo coinciden con el panel de moderación'
);
select is(
    (select (z ->> 'abiertos')::integer
     from json_array_elements(public.indicadores_panel(90) -> 'por_zona') z where z ->> 'zona' = 'Zona de prueba 08 A'),
    2,
    'el panel conserva su conteo de abiertos por Zona tras compartir el cálculo'
);

select * from finish();
rollback;
