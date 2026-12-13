-- Entidades reales con aviso de piloto (ADR-12, actualizado el 13-dic).
--
-- Las entidades «simuladas» pasan a llevar el nombre de la institución real responsable. Cívika no tiene convenio con
-- ninguna: la app lo aclara con el aviso «i» de piloto. Una sola Zona «Alrededores» (dividirla por distrito queda como
-- mejora). Idempotente y por nombre: funciona en una base nueva (`supabase db reset`, donde la migración
-- categorias_y_entidad_que_atiende ya creó las entidades simuladas y seed.sql corre después) y en producción.
--
--   * Municipalidad de Lima (simulada)        → Municipalidad Metropolitana de Lima (conserva el id).
--   * Sedapal (simulada)                      → Servicio de Agua Potable y Alcantarillado de Lima (Sedapal) (ídem).
--   * Servicio de limpieza pública (simulado) → se fusiona en la Municipalidad Metropolitana de Lima: sus reglas de
--     ruteo, sus incidentes (también los reales) y su personal pasan a la municipalidad, y la fila se borra. El
--     historial de estados no se toca; el cambio de entidad de cada incidente queda en `auditoria`.
--   * Pluz Energía Perú: nueva; atiende el alumbrado público de los alrededores.
--   * Universidad Nacional Mayor de San Marcos: sin cambios (conserva el id).

-- ---------------------------------------------------------------------------
-- Renombrar o fusionar. Si el nombre nuevo no existe, se renombra la fila vieja (conserva el id); si ya existe, se
-- mueve todo lo que apunta a la vieja y se borra. Una segunda ejecución no encuentra nombres viejos y no hace nada.
-- ---------------------------------------------------------------------------
do $$
declare
    v_par record;
    v_vieja integer;
    v_nueva integer;
begin
    for v_par in
        select * from (values
            (1, 'Municipalidad del distrito piloto', 'Municipalidad Metropolitana de Lima'),
            (2, 'Municipalidad de Lima (simulada)', 'Municipalidad Metropolitana de Lima'),
            (3, 'Sedapal (simulada)', 'Servicio de Agua Potable y Alcantarillado de Lima (Sedapal)'),
            (4, 'Concesionaria de residuos del distrito piloto', 'Municipalidad Metropolitana de Lima'),
            (5, 'Servicio de limpieza pública (simulado)', 'Municipalidad Metropolitana de Lima')
        ) as t(orden, vieja, nueva)
        order by orden
    loop
        select e.id into v_vieja from public.entidades e where e.nombre = v_par.vieja;
        continue when v_vieja is null;

        select e.id into v_nueva from public.entidades e where e.nombre = v_par.nueva;

        if v_nueva is null then
            update public.entidades set nombre = v_par.nueva where id = v_vieja;
        else
            insert into public.auditoria (actor_id, accion, objeto, antes, despues)
            select null, 'incidente_reasignado', 'incidentes:' || i.id::text,
                   pg_catalog.jsonb_build_object('entidad_id', v_vieja, 'entidad', v_par.vieja),
                   pg_catalog.jsonb_build_object('entidad_id', v_nueva, 'entidad', v_par.nueva,
                                                 'motivo', 'Entidades reales (ADR-12)')
            from public.incidentes i
            where i.entidad_id = v_vieja;

            update public.incidentes set entidad_id = v_nueva where entidad_id = v_vieja;
            -- El trigger de auditoría de usuarios deja constancia de cada cambio de entidad del personal.
            update public.usuarios set entidad_id = v_nueva where entidad_id = v_vieja;
            -- Una regla por (categoría, zona): la de la vieja pasa a la nueva salvo que la nueva ya tenga esa regla.
            update public.reglas_ruteo r set entidad_id = v_nueva
            where r.entidad_id = v_vieja
              and not exists (
                  select 1 from public.reglas_ruteo o
                  where o.categoria_id = r.categoria_id and o.zona_id = r.zona_id and o.entidad_id = v_nueva
              );
            delete from public.reglas_ruteo where entidad_id = v_vieja;
            delete from public.entidades where id = v_vieja;
        end if;
    end loop;
end;
$$;

-- Nombres completos, tipo y nombre corto. Pluz Energía Perú es nueva; las demás ya existen (la UNMSM y las renombradas).
insert into public.entidades (nombre, tipo, nombre_corto)
values
    ('Municipalidad Metropolitana de Lima', 'municipalidad', 'Municipalidad de Lima'),
    ('Universidad Nacional Mayor de San Marcos', 'universidad', 'UNMSM'),
    ('Servicio de Agua Potable y Alcantarillado de Lima (Sedapal)', 'operador', 'Sedapal'),
    ('Pluz Energía Perú', 'operador', 'Pluz Energía')
on conflict (nombre) do update set tipo = excluded.tipo, nombre_corto = excluded.nombre_corto;

-- Ruteo de los alrededores (el del campus no cambia: todo a la UNMSM). Se une con las Zonas por nombre: en una base
-- nueva todavía no existen y no inserta nada (las reglas las crea seed.sql con los mismos nombres).
insert into public.reglas_ruteo (categoria_id, zona_id, entidad_id)
select c.id, z.id, e.id
from (values
    ('vial', 'Municipalidad Metropolitana de Lima'),
    ('residuos', 'Municipalidad Metropolitana de Lima'),
    ('accesibilidad', 'Municipalidad Metropolitana de Lima'),
    ('parques', 'Municipalidad Metropolitana de Lima'),
    ('senalizacion', 'Municipalidad Metropolitana de Lima'),
    ('alumbrado', 'Pluz Energía Perú'),
    ('agua', 'Servicio de Agua Potable y Alcantarillado de Lima (Sedapal)')
) as v(service_code, entidad)
join public.zonas z on z.nombre = 'Alrededores de la Ciudad Universitaria'
join public.categorias c on c.service_code = v.service_code
join public.entidades e on e.nombre = v.entidad
on conflict (categoria_id, zona_id) do update set entidad_id = excluded.entidad_id;

-- El alumbrado de los alrededores que ya tenía la municipalidad pasa a Pluz, igual que su regla (si no, el panel de
-- Pluz quedaría vacío y el de la municipalidad conservaría casos que ya no le tocan). Los que están sin entidad (en
-- revisión) no se tocan: al devolverlos a Derivado, moderación elige. Queda constancia en `auditoria`.
with movidos as (
    update public.incidentes i
    set entidad_id = pluz.id
    from public.categorias c, public.zonas z, public.entidades mml, public.entidades pluz
    where c.id = i.categoria_id and c.service_code = 'alumbrado'
      and z.id = i.zona_id and z.nombre = 'Alrededores de la Ciudad Universitaria'
      and mml.nombre = 'Municipalidad Metropolitana de Lima' and i.entidad_id = mml.id
      and pluz.nombre = 'Pluz Energía Perú'
    returning i.id, mml.id as antes_id, pluz.id as despues_id
)
insert into public.auditoria (actor_id, accion, objeto, antes, despues)
select null, 'incidente_reasignado', 'incidentes:' || m.id::text,
       pg_catalog.jsonb_build_object('entidad_id', m.antes_id, 'entidad', 'Municipalidad Metropolitana de Lima'),
       pg_catalog.jsonb_build_object('entidad_id', m.despues_id, 'entidad', 'Pluz Energía Perú',
                                     'motivo', 'Entidades reales (ADR-12)')
from movidos m;
