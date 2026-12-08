// Santra Live — fotoğraf ve hesap dosyası temizliği (supabase/forum_v47.sql).
// Veritabanı tetikleyicileri çağırır (pg_net, işlem kaydedildikten hemen sonra):
//   - profil fotoğrafı kaldırılınca / değiştirilince eski dosya   { "avatars": ["<üye>/<ad>.jpg"] }
//   - hesap silinince üyenin bütün fotoğraf klasörü               { "folders": ["<üye kimliği>"] }
//   - hata bildirimi silinince ekleri                            { "bugs": ["20261208/<ad>.jpg"] }
//   - saatte bir yedek tarama (yukarıdakiler bir an ulaşamadıysa) { "sweep": true }
// Dosyalar SQL ile silinemez (Supabase depolama API'si ister); service_role anahtarı Supabase tarafından otomatik verilir.
// Panelde "Verify JWT" kapalı dağıtılır (favori-bildirim gibi); çağrıyı "x-santra-hook" sırrı doğrular (push_v22.sql).

const SB_URL = Deno.env.get("SUPABASE_URL")!;
const SB_KEY = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
const H = { apikey: SB_KEY, Authorization: `Bearer ${SB_KEY}`, "Content-Type": "application/json" };

const AVATAR = /^[0-9a-f-]{36}\/[A-Za-z0-9_-]{8,64}\.(jpg|webp)$/;
const UID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
const BUG = /^[0-9]{8}\/[0-9a-f-]{36}\.(jpg|png|webp)$/;

async function rpc(name: string, args: unknown) {
  const res = await fetch(`${SB_URL}/rest/v1/rpc/${name}`, { method: "POST", headers: H, body: JSON.stringify(args) });
  if (!res.ok) throw new Error(`${name}: ${res.status} ${await res.text()}`);
  const t = await res.text();
  return t ? JSON.parse(t) : null;
}

async function authorized(req: Request): Promise<boolean> {
  const s = req.headers.get("x-santra-hook") ?? "";
  if (!/^[0-9a-f]{64}$/.test(s)) return false;
  try {
    return (await rpc("push_hook_ok", { s })) === true;
  } catch {
    return false;
  }
}

/** Dosyaları 100'erli siler (olmayan dosya hata değildir) */
async function remove(bucket: string, paths: string[]): Promise<number> {
  let n = 0;
  for (let i = 0; i < paths.length; i += 100) {
    const chunk = paths.slice(i, i + 100);
    const res = await fetch(`${SB_URL}/storage/v1/object/${bucket}`, { method: "DELETE", headers: H, body: JSON.stringify({ prefixes: chunk }) });
    if (!res.ok) throw new Error(`${bucket}: ${res.status} ${await res.text()}`);
    const js = await res.json().catch(() => []);
    n += Array.isArray(js) ? js.length : 0;
  }
  return n;
}

async function listFolder(bucket: string, folder: string): Promise<string[]> {
  const res = await fetch(`${SB_URL}/storage/v1/object/list/${bucket}`, {
    method: "POST", headers: H, body: JSON.stringify({ prefix: folder, limit: 1000 }),
  });
  if (!res.ok) throw new Error(`liste: ${res.status} ${await res.text()}`);
  const js = await res.json();
  return (Array.isArray(js) ? js : []).map((o: { name?: string }) => o?.name).filter((x): x is string => !!x).map((x) => `${folder}/${x}`);
}

const strings = (v: unknown): string[] => (Array.isArray(v) ? v.filter((x): x is string => typeof x === "string") : []);

Deno.serve(async (req: Request) => {
  if (req.method !== "POST") return new Response("POST", { status: 405 });
  if (!(await authorized(req))) return new Response("yetkisiz", { status: 401 });
  const body = await req.json().catch(() => ({})) as Record<string, unknown>;
  const out = { avatars: 0, folders: 0, bugs: 0, sweep: 0 };
  try {
    const avatars = strings(body.avatars).filter((p) => AVATAR.test(p));
    if (avatars.length) out.avatars = await remove("avatars", avatars);
    for (const f of strings(body.folders).filter((x) => UID.test(x)).slice(0, 50)) {
      const files = await listFolder("avatars", f);
      if (files.length) out.folders += await remove("avatars", files);
    }
    const bugs = strings(body.bugs).filter((p) => BUG.test(p));
    if (bugs.length) out.bugs = await remove("hata-ekleri", bugs);
    if (body.sweep === true) {
      const orphans = strings(await rpc("orphan_avatars", {})).filter((p) => AVATAR.test(p));
      if (orphans.length) out.sweep = await remove("avatars", orphans);
    }
  } catch (e) {
    return new Response(JSON.stringify({ ...out, error: String(e) }), { status: 500, headers: { "Content-Type": "application/json" } });
  }
  return new Response(JSON.stringify(out), { headers: { "Content-Type": "application/json" } });
});
