-- El bucket privado de las fotos de los reportes (ADR-19). supabase/config.toml lo crea en local con `supabase start`
-- y `db reset`, pero `db push` no aplica los buckets de config.toml a un proyecto alojado: sin esta migración, en
-- producción no se podía subir ninguna foto. Misma configuración que config.toml; si ya existe, se iguala.
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('fotos', 'fotos', false, 2097152, array['image/jpeg', 'image/webp'])
on conflict (id) do update
set public = excluded.public,
    file_size_limit = excluded.file_size_limit,
    allowed_mime_types = excluded.allowed_mime_types;
