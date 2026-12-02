-- v14: ertelenen / tarihi kesinleşen favori maçlar
-- Uygulama, tarihi değişen maçın favori satırını yeni anahtara taşıyabilsin (eski anahtar takvimde artık yok).
grant update (match_key, kickoff) on public.favorites to authenticated;

-- Aynı ESPN maçı iki favori satırında olsa da (eski + yeni anahtar) her cihaza tek bildirim gider.
create or replace function public.push_take(n int default 200)
returns table (id bigint, token text, title text, body text, match_key text)
language plpgsql security definer set search_path = '' as $$
begin
  -- 15 dakikadan eski bildirimler artık anlamsız
  delete from public.push_outbox o where o.created_at < now() - interval '15 minutes';
  delete from public.push_sent s where s.created_at < now() - interval '4 days';
  return query
  with taken as (
    delete from public.push_outbox o
     where o.id in (select o2.id from public.push_outbox o2 order by o2.id limit n for update skip locked)
    returning o.id, o.espn_id, o.title, o.body
  )
  select distinct on (t.id, pt.token) t.id, pt.token, t.title, t.body, f.match_key
    from taken t
    join public.favorites f on f.espn_id = t.espn_id
    join public.push_tokens pt on pt.user_id = f.user_id
   order by t.id, pt.token, f.created_at desc;
end; $$;
revoke all on function public.push_take(int) from public, anon, authenticated;
grant execute on function public.push_take(int) to service_role;
