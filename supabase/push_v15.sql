-- v15: bildirim düzeltmeleri
-- * VAR'la iptal edilen skora sonradan gerçek gol gelirse yine bildirilir; iptal tekrar ederse yine bildirilir
-- * kart bildirimleri takım + kart türüne göre sayılır (oyuncu adı sonradan gelince ikinci bildirim gitmez)
-- * kuyrukta kalan bildirimler (fonksiyon çağrısı başarısız olduysa) bir sonraki canlı skor güncellemesinde yeniden gönderilir
--   (canlı ve yeni biten maçların satırları her turda güncellenir; zamanlanmış görev değişmez)
-- * ESPN skoru boş gönderirse yanlış "Gol iptal" / "GOL" bildirimi gitmez
-- * purge_deleted_accounts yalnızca sunucu tarafından çağrılabilir

-- kuyrukta 20 saniyeden uzun bekleyen bildirim varsa gönderim fonksiyonunu yeniden çağırır
create table if not exists public.push_state (id int primary key default 1 check (id = 1), last_kick timestamptz not null default now());
alter table public.push_state enable row level security;
revoke all on public.push_state from anon, authenticated;
insert into public.push_state (id) values (1) on conflict do nothing;

create or replace function public.push_kick() returns void
language plpgsql security definer set search_path = '' as $$
begin
  -- en fazla 20 saniyede bir (aynı turda güncellenen maç satırlarının hepsi tekrar çağırmasın)
  update public.push_state set last_kick = now() where id = 1 and last_kick < now() - interval '20 seconds';
  if not found then return; end if;
  delete from public.push_outbox o where o.created_at < now() - interval '15 minutes';
  if exists (select 1 from public.push_outbox o where o.created_at < now() - interval '20 seconds') then
    perform net.http_post(
      url := 'https://pvthsrzrurautohnwhnn.supabase.co/functions/v1/favori-bildirim',
      body := '{}'::jsonb,
      headers := jsonb_build_object('Content-Type', 'application/json'),
      timeout_milliseconds := 20000);
  end if;
exception when others then
  return;
end; $$;
revoke all on function public.push_kick() from public, anon, authenticated;

create or replace function public.live_events_push() returns trigger
language plpgsql security definer set search_path = '' as $$
declare
  score text; teams text; sent boolean := false; ev record; who text; nh int; na int; oh int; oa int;
  scorer text;
begin
  -- kuyrukta bekleyen (gönderimi başarısız olmuş) bildirim varsa yeniden dene (en fazla 20 sn'de bir)
  perform public.push_kick();
  -- bu maçı favorileyen yoksa bir şey yapma
  if not exists (select 1 from public.favorites f where f.espn_id = new.espn_id) then return new; end if;
  teams := coalesce(new.home_name, '?') || ' - ' || coalesce(new.away_name, '?');
  score := coalesce(new.home_name, '?') || ' ' || coalesce(new.home_score, '0') || '-' || coalesce(new.away_score, '0') || ' ' || coalesce(new.away_name, '?');

  -- maç başladı
  if new.state = 'in' and coalesce(old.state, 'pre') = 'pre' then
    sent := public.push_enqueue(new.espn_id, 'ko', '▶️ Maç başladı', teams) or sent;
  end if;

  -- gol: skora göre (atan oyuncu olay listesinden)
  nh := coalesce(substring(new.home_score from '^[0-9]+$')::int, 0); na := coalesce(substring(new.away_score from '^[0-9]+$')::int, 0);
  oh := coalesce(substring(old.home_score from '^[0-9]+$')::int, 0); oa := coalesce(substring(old.away_score from '^[0-9]+$')::int, 0);
  -- skor boş geldiyse (ESPN'in anlık eksik yanıtı) gol / iptal değerlendirilmez: 0 sayılırsa yanlış iptal ve gol bildirilirdi
  if coalesce(new.home_score, '') !~ '^[0-9]+$' or coalesce(new.away_score, '') !~ '^[0-9]+$'
     or coalesce(old.home_score, '') !~ '^[0-9]+$' or coalesce(old.away_score, '') !~ '^[0-9]+$' then
    null;
  elsif new.state in ('in', 'post') and nh + na > oh + oa then
    -- yeni eklenen gol olayı (aynı oyuncunun gol sayısı arttıysa)
    select x->>'m' || ' ' || coalesce(x->>'p', '') ||
           case x->>'k' when 'pen' then ' (penaltı)' when 'kk' then ' (kendi kalesine)' else '' end ||
           ' • ' || case when (x->>'h')::boolean then new.home_name else new.away_name end
      into scorer
      from jsonb_array_elements(coalesce(new.events, '[]'::jsonb)) with ordinality as t(x, n)
     where x->>'k' in ('gol', 'pen', 'kk')
       and (select count(*) from jsonb_array_elements(coalesce(new.events, '[]'::jsonb)) y
             where y->>'k' = x->>'k' and y->>'h' = x->>'h' and coalesce(y->>'p', '') = coalesce(x->>'p', ''))
         > (select count(*) from jsonb_array_elements(coalesce(old.events, '[]'::jsonb)) y
             where y->>'k' = x->>'k' and y->>'h' = x->>'h' and coalesce(y->>'p', '') = coalesce(x->>'p', ''))
     order by n desc limit 1;
    -- yeni gol: daha önceki iptal kayıtları temizlenir (aynı skor yeniden iptal edilirse yine bildirilsin)
    delete from public.push_sent s where s.espn_id = new.espn_id and s.sig like 'iptal:%';
    sent := public.push_enqueue(new.espn_id, 'skor:' || nh || '-' || na, '⚽ GOL! ' || score, coalesce(scorer, '')) or sent;
  elsif new.state = 'in' and nh + na < oh + oa then
    sent := public.push_enqueue(new.espn_id, 'iptal:' || nh || '-' || na || ':' || oh || '-' || oa, '❌ Gol iptal edildi', score) or sent;
    -- iptal edilen skorun gol kaydı silinir: aynı skor gerçek bir golle yeniden gelirse bildirilsin
    delete from public.push_sent s
     where s.espn_id = new.espn_id and s.sig like 'skor:%'
       and split_part(split_part(s.sig, ':', 2), '-', 1)::int + split_part(split_part(s.sig, ':', 2), '-', 2)::int > nh + na;
  end if;

  -- kartlar: takım ve kart türüne göre sayı arttıysa (oyuncu adı sonradan gelse ya da düzeltilse de tek bildirim)
  for ev in
    select k.k, h.h,
           (select count(*) from jsonb_array_elements(coalesce(new.events, '[]'::jsonb)) y
             where y->>'k' = k.k and (y->>'h')::boolean = h.h) as cnt_new,
           (select count(*) from jsonb_array_elements(coalesce(old.events, '[]'::jsonb)) y
             where y->>'k' = k.k and (y->>'h')::boolean = h.h) as cnt_old,
           (select y from jsonb_array_elements(coalesce(new.events, '[]'::jsonb)) with ordinality as t(y, n)
             where y->>'k' = k.k and (y->>'h')::boolean = h.h order by n desc limit 1) as last
      from (values ('sari'), ('kirmizi')) as k(k), (values (true), (false)) as h(h)
  loop
    if ev.cnt_new > ev.cnt_old then
      who := case when coalesce(ev.last->>'p', '') <> '' then (ev.last->>'p') || ' (' || case when ev.h then new.home_name else new.away_name end || ')'
                  else case when ev.h then new.home_name else new.away_name end end;
      sent := public.push_enqueue(new.espn_id, ev.k || ':' || ev.h || ':' || ev.cnt_new,
        case ev.k when 'kirmizi' then '🟥 Kırmızı kart: ' else '🟨 Sarı kart: ' end || who,
        coalesce((ev.last->>'m') || ' • ', '') || score) or sent;
    end if;
  end loop;

  -- ilk yarı sonucu
  if new.status_name = 'STATUS_HALFTIME' and coalesce(old.status_name, '') <> 'STATUS_HALFTIME' then
    sent := public.push_enqueue(new.espn_id, 'iy', '⏸ İlk yarı sonucu', score) or sent;
  end if;
  -- maç sonucu
  if new.state = 'post' and coalesce(old.state, '') = 'in' then
    sent := public.push_enqueue(new.espn_id, 'ms', '🏁 Maç sonucu', score) or sent;
  end if;

  if sent then
    perform net.http_post(
      url := 'https://pvthsrzrurautohnwhnn.supabase.co/functions/v1/favori-bildirim',
      body := '{}'::jsonb,
      headers := jsonb_build_object('Content-Type', 'application/json'),
      timeout_milliseconds := 20000);
  end if;
  return new;
exception when others then
  -- bildirim hatası canlı skor güncellemesini asla bozmasın
  return new;
end; $$;
revoke all on function public.live_events_push() from public, anon, authenticated;


revoke execute on function public.purge_deleted_accounts() from public, anon, authenticated;
