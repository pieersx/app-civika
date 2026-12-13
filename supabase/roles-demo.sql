-- Roles de las cuentas fijas de la demo (las de scripts/cuentas-demo.mjs). Idempotente y sin contraseñas: busca las
-- cuentas por correo y las entidades por nombre, y solo toca las filas que cambian (cada cambio de rol o entidad
-- queda en `auditoria` por el trigger de usuarios). Una cuenta que no existe se salta; una entidad que no existe hace
-- fallar todo (la restricción usuarios_entidad_coherente no deja un rol entidad sin entidad), así no queda a medias.
--
-- Se ejecuta como `postgres`, el único rol al que el trigger deja cambiar roles (ver docs/despliegue.md §1):
--   producción: supabase db query --linked -f supabase/roles-demo.sql
--   local:      docker exec -i supabase_db_app-civika psql -U postgres -d postgres -v ON_ERROR_STOP=1 < supabase/roles-demo.sql
-- Va después de `node scripts/cuentas-demo.mjs` y de `supabase db push` (la migración entidades_reales crea Pluz y
-- pone los nombres reales).

begin;

with cuentas (correo, rol, entidad) as (
    values
        ('unmsm.demo@civika.test', 'entidad', 'Universidad Nacional Mayor de San Marcos'),
        ('municipalidad.demo@civika.test', 'entidad', 'Municipalidad Metropolitana de Lima'),
        ('pluz.demo@civika.test', 'entidad', 'Pluz Energía Perú'),
        ('sedapal.demo@civika.test', 'entidad', 'Servicio de Agua Potable y Alcantarillado de Lima (Sedapal)'),
        ('moderacion.demo@civika.test', 'moderador', null)
),
destino as (
    select a.id, c.rol::public.rol as rol, e.id as entidad_id
    from cuentas c
    join auth.users a on a.email = c.correo
    left join public.entidades e on e.nombre = c.entidad
)
update public.usuarios u
set rol = d.rol,
    entidad_id = d.entidad_id
from destino d
where u.id = d.id
  and (u.rol, u.entidad_id) is distinct from (d.rol, d.entidad_id);

commit;

-- Cómo quedaron (las que existen).
select a.email, u.rol, e.nombre as entidad
from public.usuarios u
join auth.users a on a.id = u.id
left join public.entidades e on e.id = u.entidad_id
where a.email in (
    'unmsm.demo@civika.test', 'municipalidad.demo@civika.test', 'pluz.demo@civika.test',
    'sedapal.demo@civika.test', 'moderacion.demo@civika.test'
)
order by a.email;
