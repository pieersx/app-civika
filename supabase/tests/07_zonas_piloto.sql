begin;
create extension if not exists pgtap with schema extensions;
set search_path = public, extensions;
select no_plan();

-- Zonas del piloto (seed): el campus sale del contorno de OpenStreetMap y «Alrededores» es el resto del rectángulo.
-- Lee los datos del seed: se ejecuta sobre una base recién reseteada (`supabase db reset`), sin demo.sql.

select is(
    (select count(*) from public.zonas where nombre in ('Ciudad Universitaria UNMSM', 'Alrededores de la Ciudad Universitaria')),
    2::bigint,
    'existen las dos zonas del piloto'
);
select ok(
    (select bool_and(ST_IsValid(geom::geometry)) from public.zonas
     where nombre in ('Ciudad Universitaria UNMSM', 'Alrededores de la Ciudad Universitaria')),
    'las geometrías de las zonas son válidas'
);
select ok(
    (select ST_Area(geom::geography) / 10000 between 65 and 75 from public.zonas where nombre = 'Ciudad Universitaria UNMSM'),
    'el campus mide entre 65 y 75 hectáreas (el contorno real; el rectángulo antiguo medía unas 150)'
);
select is(
    (select round(ST_Area(ST_Intersection(c.geom::geometry, a.geom::geometry)::geography))
     from public.zonas c, public.zonas a
     where c.nombre = 'Ciudad Universitaria UNMSM' and a.nombre = 'Alrededores de la Ciudad Universitaria'),
    0::double precision,
    'las zonas no se superponen'
);

-- Cada punto cae en una sola zona; fuera del rectángulo no hay zona (crear_reporte responde «fuera de la zona piloto»).
select is(
    (select z.nombre from public.zonas z
     where ST_Covers(z.geom, ST_SetSRID(ST_MakePoint(-77.0845, -12.0575), 4326)::geography)),
    'Ciudad Universitaria UNMSM',
    'el centro del campus cae en la zona del campus'
);
select is(
    (select z.nombre from public.zonas z
     where ST_Covers(z.geom, ST_SetSRID(ST_MakePoint(-77.0960, -12.0560), 4326)::geography)),
    'Alrededores de la Ciudad Universitaria',
    'la calle de enfrente cae en los alrededores'
);
select is(
    (select count(*) from public.zonas z
     where ST_Covers(z.geom, ST_SetSRID(ST_MakePoint(-77.0428, -12.0464), 4326)::geography)),
    0::bigint,
    'la Plaza de Armas queda fuera de la zona piloto'
);
-- Sin huecos: campus + alrededores cubren exactamente el rectángulo de la zona piloto (un hueco dejaría a quien
-- reporta junto al borde del campus con «fuera de la zona piloto»).
select ok(
    (select abs(
        ST_Area(ST_Union(c.geom::geometry, a.geom::geometry)::geography)
        - ST_Area(ST_MakeEnvelope(-77.0980, -12.0680, -77.0710, -12.0470, 4326)::geography)
    ) < 1
     from public.zonas c, public.zonas a
     where c.nombre = 'Ciudad Universitaria UNMSM' and a.nombre = 'Alrededores de la Ciudad Universitaria'),
    'las dos zonas juntas cubren todo el rectángulo, sin huecos'
);
-- Un punto 3 m fuera de cada vértice del campus siempre pertenece a una zona (la de los alrededores).
select is(
    (select count(*) from public.zonas c,
        lateral (select (ST_DumpPoints(ST_ExteriorRing(ST_GeometryN(c.geom::geometry, 1)))).geom as v) puntos
     where c.nombre = 'Ciudad Universitaria UNMSM'
       and not exists (
           select 1 from public.zonas z
           where ST_Covers(z.geom, ST_SetSRID(ST_Translate(puntos.v, 0.00003, 0), 4326)::geography)
              or ST_Covers(z.geom, ST_SetSRID(ST_Translate(puntos.v, -0.00003, 0), 4326)::geography)
       )),
    0::bigint,
    'ningún punto pegado al borde del campus queda sin zona'
);

-- Catálogo del piloto: entidades reales y reglas de ruteo (ADR-12).
select is(
    (select array_agg(nombre || ' | ' || nombre_corto order by nombre) from public.entidades),
    array['Municipalidad Metropolitana de Lima | Municipalidad de Lima', 'Pluz Energía Perú | Pluz Energía',
          'Servicio de Agua Potable y Alcantarillado de Lima (Sedapal) | Sedapal',
          'Universidad Nacional Mayor de San Marcos | UNMSM'],
    'las cuatro entidades del piloto existen con su nombre real y su nombre corto'
);
select is(
    (select count(*) from public.entidades where nombre ilike '%simulad%' or nombre ilike '%limpieza%'),
    0::bigint,
    'ninguna entidad se llama «simulada» ni queda el servicio de limpieza pública'
);
select is(
    (select array_agg(service_code || ':' || plazo_objetivo_dias order by service_code) from public.categorias
     where service_code in ('alumbrado', 'parques', 'agua', 'senalizacion') and activa),
    array['agua:3', 'alumbrado:7', 'parques:15', 'senalizacion:10'],
    'las cuatro categorías nuevas existen activas con su plazo objetivo'
);
select is(
    (select count(*) from public.entidades where nombre like '%distrito piloto%'),
    0::bigint,
    'no quedan entidades con los nombres antiguos'
);
select is(
    (select count(*) from public.reglas_ruteo r
     join public.categorias c on c.id = r.categoria_id
      and c.service_code in ('vial', 'residuos', 'accesibilidad', 'alumbrado', 'parques', 'agua', 'senalizacion')
     join public.zonas z on z.id = r.zona_id
      and z.nombre in ('Ciudad Universitaria UNMSM', 'Alrededores de la Ciudad Universitaria')),
    14::bigint,
    'cada categoría del piloto tiene regla en el campus y en los alrededores (7 + 7)'
);
select is(
    (select count(*) from public.reglas_ruteo r
     join public.zonas z on z.id = r.zona_id and z.nombre = 'Ciudad Universitaria UNMSM'
     join public.entidades e on e.id = r.entidad_id and e.nombre <> 'Universidad Nacional Mayor de San Marcos'),
    0::bigint,
    'todo lo del campus va a la universidad'
);
select is(
    (select array_agg(c.service_code || ':' || e.nombre_corto order by c.service_code) from public.reglas_ruteo r
     join public.categorias c on c.id = r.categoria_id
     join public.zonas z on z.id = r.zona_id and z.nombre = 'Alrededores de la Ciudad Universitaria'
     join public.entidades e on e.id = r.entidad_id),
    array['accesibilidad:Municipalidad de Lima', 'agua:Sedapal', 'alumbrado:Pluz Energía',
          'parques:Municipalidad de Lima', 'residuos:Municipalidad de Lima', 'senalizacion:Municipalidad de Lima',
          'vial:Municipalidad de Lima'],
    'en los alrededores: el alumbrado va a Pluz, el agua a Sedapal y el resto a la municipalidad'
);
select is(
    (select e.nombre from public.reglas_ruteo r
     join public.categorias c on c.id = r.categoria_id and c.service_code = 'residuos'
     join public.zonas z on z.id = r.zona_id and z.nombre = 'Alrededores de la Ciudad Universitaria'
     join public.entidades e on e.id = r.entidad_id),
    'Municipalidad Metropolitana de Lima',
    'los residuos de los alrededores van a la Municipalidad Metropolitana de Lima'
);
select is(
    (select e.nombre from public.reglas_ruteo r
     join public.categorias c on c.id = r.categoria_id and c.service_code = 'alumbrado'
     join public.zonas z on z.id = r.zona_id and z.nombre = 'Alrededores de la Ciudad Universitaria'
     join public.entidades e on e.id = r.entidad_id),
    'Pluz Energía Perú',
    'el alumbrado de los alrededores va a Pluz Energía Perú'
);
select is(
    (select e.nombre from public.reglas_ruteo r
     join public.categorias c on c.id = r.categoria_id and c.service_code = 'agua'
     join public.zonas z on z.id = r.zona_id and z.nombre = 'Alrededores de la Ciudad Universitaria'
     join public.entidades e on e.id = r.entidad_id),
    'Servicio de Agua Potable y Alcantarillado de Lima (Sedapal)',
    'el agua de los alrededores va a Sedapal'
);
select is(
    (select e.nombre from public.reglas_ruteo r
     join public.categorias c on c.id = r.categoria_id and c.service_code = 'vial'
     join public.zonas z on z.id = r.zona_id and z.nombre = 'Ciudad Universitaria UNMSM'
     join public.entidades e on e.id = r.entidad_id),
    'Universidad Nacional Mayor de San Marcos',
    'lo vial dentro del campus va a la universidad'
);

select * from finish();
rollback;
