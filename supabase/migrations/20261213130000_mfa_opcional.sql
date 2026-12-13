-- Segundo factor opcional hasta activarlo (docs/arquitectura.md, ADR-27).
-- Patrón de Supabase «enforce MFA only for users who have opted in»: se exige aal2
-- solo a quien tiene al menos un factor verificado en auth.mfa_factors; sin factores
-- verificados basta aal1. El ciudadano no cambia: nunca necesitó segundo factor.
-- Va en una migración nueva: las anteriores ya están aplicadas en otros entornos.

-- `security definer` porque `authenticated` no puede leer auth.mfa_factors.
-- Las políticas RLS se evalúan con el rol del usuario: por eso `authenticated` la ejecuta.
create or replace function private.mfa_satisfecho()
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
    select coalesce(auth.jwt() ->> 'aal', '') = 'aal2'
        or not exists (
            select 1
            from auth.mfa_factors f
            where f.user_id = (select auth.uid())
              and f.status = 'verified'
        )
$$;

revoke execute on function private.mfa_satisfecho() from public, anon;
grant execute on function private.mfa_satisfecho() to authenticated;

-- Políticas restrictivas de 20261022180000_mfa_restrictivo.sql: misma forma, otra condición.
do $$
declare
    v_tabla text;
begin
    foreach v_tabla in array array[
        'incidentes', 'reportes', 'fotos', 'historial_estados', 'denuncias',
        'comentarios', 'auditoria', 'verificaciones', 'apoyos'
    ] loop
        execute format(
            'alter policy mfa_requerido on public.%I '
            'using ((select private.rol_actual()) = ''ciudadano'' or (select private.mfa_satisfecho())) '
            'with check ((select private.rol_actual()) = ''ciudadano'' or (select private.mfa_satisfecho()))',
            v_tabla
        );
    end loop;
end;
$$;

alter policy mfa_requerido_lectura on public.usuarios
    using (
        id = (select auth.uid())
        or (select private.rol_actual()) = 'ciudadano'
        or (select private.mfa_satisfecho())
    );

-- Comprobación del panel (20261113090300_panel.sql), usada por todas sus RPC.
create or replace function private.exigir_panel(p_solo_moderador boolean default false)
returns public.usuarios
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
    v_usuario public.usuarios%rowtype;
begin
    select * into v_usuario
    from public.usuarios u
    where u.id = auth.uid() and u.activo;

    if not found or v_usuario.rol not in ('entidad', 'moderador') then
        raise exception 'El panel es solo para personal de entidad y moderación' using errcode = '42501';
    end if;
    if p_solo_moderador and v_usuario.rol <> 'moderador' then
        raise exception 'Esta acción es solo de moderación' using errcode = '42501';
    end if;
    if not private.mfa_satisfecho() then
        raise exception 'Se requiere el segundo factor (MFA)' using errcode = '42501';
    end if;
    return v_usuario;
end;
$$;

revoke execute on function private.exigir_panel(boolean) from public, anon;

-- Lectura de fotos del bucket (20261113090100_apoyos_y_fotos.sql).
create or replace function private.puede_ver_foto(p_ruta text)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
    select exists (
        select 1
        from public.fotos f
        join public.reportes r on r.id = f.reporte_id
        join public.incidentes i on i.id = r.incidente_id
        where f.storage_path = p_ruta
          and (
              r.usuario_id = (select auth.uid())
              or (not f.oculta and i.status <> 'rechazado')
              or ((select private.rol_actual()) = 'moderador' and (select private.mfa_satisfecho()))
          )
    )
$$;

revoke execute on function private.puede_ver_foto(text) from public;
grant execute on function private.puede_ver_foto(text) to anon, authenticated;

-- Cambio de estado (20261022170708_rpc_base.sql).
-- Cambia el estado con control de rol, entidad, versión y transición.
-- p_entidad_id solo se usa al devolver a Derivado; si falta y no hay entidad, falla.
create or replace function public.cambiar_estado(
    p_incidente_id uuid,
    p_nuevo_estado public.estado,
    p_version_esperada integer,
    p_comentario text default null,
    p_entidad_id integer default null
)
returns table (
    estado public.estado,
    version integer
)
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := auth.uid();
    v_usuario public.usuarios%rowtype;
    v_estado_actual public.estado;
    v_version integer;
    v_entidad_incidente integer;
    v_nueva_entidad integer;
    v_nuevo_estado public.estado;
    v_nueva_version integer;
begin
    if v_uid is null then
        raise exception 'Se requiere una sesión' using errcode = '42501';
    end if;

    select * into v_usuario
    from public.usuarios u
    where u.id = v_uid and u.activo;

    if not found then
        raise exception 'La cuenta no existe o está desactivada' using errcode = '42501';
    end if;
    if v_usuario.rol not in ('entidad', 'moderador') then
        raise exception 'Este rol no puede cambiar estados' using errcode = '42501';
    end if;
    if not private.mfa_satisfecho() then
        raise exception 'Se requiere MFA para cambiar estados' using errcode = '42501';
    end if;
    if p_incidente_id is null or p_nuevo_estado is null or p_version_esperada is null then
        raise exception 'Faltan datos para cambiar el estado' using errcode = '22023';
    end if;
    if p_comentario is not null and length(p_comentario) > 2000 then
        raise exception 'El comentario supera los 2000 caracteres' using errcode = '22023';
    end if;

    if p_nuevo_estado = 'rechazado' and nullif(pg_catalog.btrim(p_comentario), '') is null then
        raise exception 'El rechazo necesita un motivo' using errcode = '22023';
    end if;

    select i.status, i.version, i.entidad_id
    into v_estado_actual, v_version, v_entidad_incidente
    from public.incidentes i
    where i.id = p_incidente_id
    for update;

    if not found then
        raise exception 'Incidente no encontrado' using errcode = 'P0002';
    end if;
    if v_version <> p_version_esperada then
        raise exception 'La versión del incidente cambió; recarga antes de intentar de nuevo'
            using errcode = '40001';
    end if;
    if v_usuario.rol = 'entidad'
       and v_entidad_incidente is distinct from v_usuario.entidad_id then
        raise exception 'El incidente no pertenece a tu entidad' using errcode = '42501';
    end if;
    if not private.transicion_permitida(v_estado_actual, p_nuevo_estado, v_usuario.rol) then
        raise exception 'Transición no permitida para este rol' using errcode = '42501';
    end if;

    if p_nuevo_estado = 'en_revision' then
        v_nueva_entidad := null;
    elsif p_nuevo_estado = 'derivado' then
        if v_usuario.rol = 'entidad' then
            raise exception 'Solo moderación deriva un incidente' using errcode = '42501';
        end if;
        v_nueva_entidad := coalesce(p_entidad_id, v_entidad_incidente);
        if v_nueva_entidad is null then
            raise exception 'Derivado necesita una entidad' using errcode = '22023';
        end if;
        if not exists (select 1 from public.entidades e where e.id = v_nueva_entidad) then
            raise exception 'Entidad inexistente' using errcode = '22023';
        end if;
    else
        v_nueva_entidad := v_entidad_incidente;
    end if;

    if v_usuario.rol = 'entidad' and p_entidad_id is not null and p_entidad_id <> v_usuario.entidad_id then
        raise exception 'No puedes asignar el incidente a otra entidad' using errcode = '42501';
    end if;

    update public.incidentes i
    set status = p_nuevo_estado,
        entidad_id = v_nueva_entidad
    where i.id = p_incidente_id
    returning i.status, i.version into v_nuevo_estado, v_nueva_version;

    insert into public.historial_estados (
        incidente_id, estado_anterior, estado_nuevo, comentario, autor_id
    )
    values (
        p_incidente_id,
        v_estado_actual,
        v_nuevo_estado,
        nullif(pg_catalog.btrim(p_comentario), ''),
        v_uid
    );

    if p_nuevo_estado = 'resuelto' then
        delete from public.verificaciones v where v.incidente_id = p_incidente_id;
    end if;

    return query select v_nuevo_estado, v_nueva_version;
end;
$$;

revoke execute on function public.cambiar_estado(
    uuid, public.estado, integer, text, integer
) from public, anon;
grant execute on function public.cambiar_estado(
    uuid, public.estado, integer, text, integer
) to authenticated;

-- private.aal2() ya no la usa nadie.
drop function private.aal2();
