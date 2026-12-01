// Supabase Edge Function: signup
// Naya user banata hai bina email bheje. Koi npm package nahi, seedhi fetch.
const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "content-type, apikey, authorization, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const reply = (obj: unknown, status = 200) =>
  new Response(JSON.stringify(obj), { status, headers: { ...cors, "Content-Type": "application/json" } });

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return reply({ error: "POST chahiye" }, 405);

  const { email, password, name } = await req.json().catch(() => ({}));
  if (!/^[A-Za-z][A-Za-z0-9 ]{1,19}$/.test(name || "")) return reply({ error: "Naam English akshar mein likho (2 se 20)" }, 400);
  if (typeof password !== "string" || password.length < 6) return reply({ error: "Password kam se kam 6 ka ho" }, 400);
  if (typeof email !== "string" || email.length > 120) return reply({ error: "Email galat" }, 400);

  const url = Deno.env.get("SUPABASE_URL")!;
  const key = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
  const res = await fetch(url + "/auth/v1/admin/users", {
    method: "POST",
    headers: { "Content-Type": "application/json", apikey: key, Authorization: "Bearer " + key },
    body: JSON.stringify({ email, password, email_confirm: true, user_metadata: { name } }),
  });
  if (!res.ok) {
    const j = await res.json().catch(() => ({}));
    const msg = j.msg || j.message || j.error_description || "Error " + res.status;
    if (/already|registered|exists/i.test(msg)) return reply({ error: "User already registered" }, 422);
    return reply({ error: msg }, 400);
  }
  return reply({ ok: true });
});
