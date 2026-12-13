-- El bucket de fotos existe con la misma configuración que supabase/config.toml, también fuera de local: en un
-- proyecto alojado lo crea la migración 20261213120000, porque db push no aplica los buckets de config.toml.
begin;
create extension if not exists pgtap with schema extensions;
set search_path = public, extensions;

select plan(4);

select ok(exists (select 1 from storage.buckets where id = 'fotos'), 'existe el bucket fotos');
select is((select public from storage.buckets where id = 'fotos'), false, 'el bucket fotos es privado');
select is((select file_size_limit from storage.buckets where id = 'fotos'), 2097152::bigint, 'límite de 2 MiB');
select is(
    (select allowed_mime_types from storage.buckets where id = 'fotos'),
    array['image/jpeg', 'image/webp'],
    'solo JPEG y WebP'
);

select * from finish();
rollback;
