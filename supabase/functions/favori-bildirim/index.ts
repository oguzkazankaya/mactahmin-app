// Santra Live — favori maç bildirimleri.
// Veritabanı tetikleyicisi (live_events_push) yeni olay yazınca bu fonksiyonu çağırır.
// Kuyruk push_take() ile alınır ve FCM HTTP v1 ile gönderilir: eski uygulama sürümlerine cihaz başına,
// yeni sürümlere maç başına tek "konu" mesajıyla (token sütunu 'topic:m_<maç>'; push_v31.sql).
// Gizli anahtar: FCM_SERVICE_ACCOUNT (Firebase hizmet hesabı JSON'u, Supabase panelinde Edge Function Secrets).
// SUPABASE_URL ve SUPABASE_SERVICE_ROLE_KEY Supabase tarafından otomatik verilir.

const SB_URL = Deno.env.get("SUPABASE_URL")!;
const SB_KEY = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;

type Row = { id: number; token: string; title: string; body: string; match_key: string; tag: string | null; silent: boolean | null; tries?: number | null };

const isTopic = (r: Row) => typeof r.token === "string" && /^topic:[A-Za-z0-9_.~%-]{1,900}$/.test(r.token);

// aynı anda en fazla bu kadar FCM isteği (çok kalabalık kuyrukta bağlantı sınırına takılmasın)
const CHUNK = 100;

let cached: { token: string; exp: number } | null = null;

function b64url(data: Uint8Array | string): string {
  const bytes = typeof data === "string" ? new TextEncoder().encode(data) : data;
  let s = "";
  for (const b of bytes) s += String.fromCharCode(b);
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

// hizmet hesabıyla Google OAuth erişim anahtarı (RS256 imzalı JWT ile)
async function accessToken(sa: { client_email: string; private_key: string }): Promise<string> {
  const now = Math.floor(Date.now() / 1000);
  if (cached && cached.exp > now + 60) return cached.token;
  const header = b64url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claim = b64url(JSON.stringify({
    iss: sa.client_email,
    scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud: "https://oauth2.googleapis.com/token",
    iat: now,
    exp: now + 3600,
  }));
  const pem = sa.private_key.replace(/-----[^-]+-----/g, "").replace(/\s+/g, "");
  const der = Uint8Array.from(atob(pem), (c) => c.charCodeAt(0));
  const key = await crypto.subtle.importKey("pkcs8", der, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
  const sig = new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(`${header}.${claim}`)));
  const res = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: `${header}.${claim}.${b64url(sig)}`,
    }),
  });
  const js = await res.json();
  if (!res.ok || !js.access_token) throw new Error("oauth: " + JSON.stringify(js));
  cached = { token: js.access_token, exp: now + (js.expires_in ?? 3600) };
  return cached.token;
}

async function rpc(name: string, args: unknown) {
  const res = await fetch(`${SB_URL}/rest/v1/rpc/${name}`, {
    method: "POST",
    headers: { apikey: SB_KEY, Authorization: `Bearer ${SB_KEY}`, "Content-Type": "application/json" },
    body: JSON.stringify(args),
  });
  if (!res.ok) throw new Error(`${name}: ${res.status} ${await res.text()}`);
  const t = await res.text();
  return t ? JSON.parse(t) : null;
}

// yalnızca veritabanı çağırabilir: "x-santra-hook" başlığındaki sır push_hook_ok() ile doğrulanır (push_v22.sql)
async function authorized(req: Request): Promise<boolean> {
  const s = req.headers.get("x-santra-hook") ?? "";
  if (!/^[0-9a-f]{64}$/.test(s)) return false;
  try {
    return (await rpc("push_hook_ok", { s })) === true;
  } catch {
    return false;
  }
}

Deno.serve(async (req: Request) => {
  if (!(await authorized(req))) return new Response("yetkisiz", { status: 401 });
  const raw = Deno.env.get("FCM_SERVICE_ACCOUNT");
  if (!raw) return new Response("FCM_SERVICE_ACCOUNT eksik", { status: 500 });
  const sa = JSON.parse(raw);
  let sent = 0, failed = 0;
  const dead: string[] = [];
  const retry: Row[] = [];
  try {
    const at = await accessToken(sa);
    const send = async (r: Row) => {
      // tek bir ağ hatası bütün turu (ve kuyruktan alınmış diğer bildirimleri) düşürmesin
      try {
        const res = await fetch(`https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`, {
          method: "POST",
          headers: { Authorization: `Bearer ${at}`, "Content-Type": "application/json" },
          body: JSON.stringify({
            message: {
              ...(isTopic(r) ? { topic: r.token.slice(6) } : { token: r.token }),
              // yalnızca veri: uygulama bildirimi kendisi gösterir (kapalıyken de)
              // tag: aynı etiketli bildirim telefonda yerinde güncellenir; silent: ses çalmadan güncelleme (ör. golü atan oyuncu sonradan geldi)
              data: { title: r.title, body: r.body, match_key: r.match_key ?? "", tag: r.tag ?? "", silent: r.silent ? "1" : "0" },
              android: { priority: "HIGH", ttl: "900s" },
            },
          }),
        });
        if (res.ok) { sent++; return; }
        failed++;
        const txt = await res.text();
        // konu mesajında "ölü cihaz" yoktur: kalıcı hata yalnızca günlüğe yazılır
        if (isTopic(r)) { if (res.status === 429 || res.status >= 500) retry.push(r); else console.error("fcm konu", res.status, txt.slice(0, 300)); return; }
        if (res.status === 404 || /UNREGISTERED|registration-token-not-registered/.test(txt)) dead.push(r.token);
        // geçersiz anahtar biçimi ya da başka Firebase projesine ait anahtar: bir daha denemenin anlamı yok
        else if ((res.status === 400 && /registration token/i.test(txt)) || /SENDER_ID_MISMATCH/.test(txt)) dead.push(r.token);
        // geçici hata (kota, sunucu): biraz sonra yeniden dene
        else if (res.status === 429 || res.status >= 500) retry.push(r);
        else console.error("fcm", res.status, txt.slice(0, 300));
      } catch (e) {
        failed++;
        retry.push(r);
        console.error("fcm ağ hatası", String(e));
      }
    };
    // kuyruk boşalana kadar (bir çağrıda en fazla 30 tur ya da 100 saniye; kalanı bir sonraki dürtmede)
    const started = Date.now();
    for (let round = 0; round < 30 && Date.now() - started < 100_000; round++) {
      const rows: Row[] = (await rpc("push_take", { n: 200 })) ?? [];
      if (!rows.length) break;
      for (let i = 0; i < rows.length; i += CHUNK) await Promise.all(rows.slice(i, i + CHUNK).map(send));
    }
    if (dead.length) await rpc("push_drop_tokens", { ts: dead });
    if (retry.length) {
      await rpc("push_requeue", {
        rows: retry.map((r) => ({ token: r.token, title: r.title, body: r.body, match_key: r.match_key, tag: r.tag, silent: !!r.silent, tries: r.tries ?? 0 })),
      });
    }
  } catch (e) {
    console.error(String(e));
    return new Response(JSON.stringify({ sent, failed, error: String(e) }), { status: 500 });
  }
  return new Response(JSON.stringify({ sent, failed, dropped: dead.length, retried: retry.length }), { headers: { "Content-Type": "application/json" } });
});
