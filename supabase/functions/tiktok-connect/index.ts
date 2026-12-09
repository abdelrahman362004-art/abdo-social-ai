import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": Deno.env.get("APP_ORIGIN") ?? "https://abdelrahman362004-art.github.io",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
};

const enc = new TextEncoder();
const b64url = (bytes: Uint8Array) => btoa(String.fromCharCode(...bytes)).replace(/=/g, "").replace(/\+/g, "-").replace(/\//g, "_");
async function sign(value: string, secret: string) {
  const key = await crypto.subtle.importKey("raw", enc.encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  return b64url(new Uint8Array(await crypto.subtle.sign("HMAC", key, enc.encode(value))));
}
function json(data: unknown, status = 200) {
  return new Response(JSON.stringify(data), { status, headers: { ...cors, "Content-Type": "application/json" } });
}
const required = (name: string) => {
  const value = Deno.env.get(name);
  if (!value) throw new Error(`Missing server secret: ${name}`);
  return value;
};

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  try {
    const url = new URL(req.url);
    const supabaseUrl = required("SUPABASE_URL");
    const anonKey = required("SUPABASE_ANON_KEY");
    const serviceKey = required("SUPABASE_SERVICE_ROLE_KEY");
    const clientKey = required("TIKTOK_CLIENT_KEY");
    const clientSecret = required("TIKTOK_CLIENT_SECRET");
    const redirectUri = required("TIKTOK_REDIRECT_URI");
    const stateSecret = required("TIKTOK_STATE_SECRET");
    const admin = createClient(supabaseUrl, serviceKey);
    const action = url.searchParams.get("action") ?? (req.method === "POST" ? "start" : "callback");

    if (action === "start") {
      const auth = req.headers.get("Authorization") ?? "";
      const userClient = createClient(supabaseUrl, anonKey, { global: { headers: { Authorization: auth } } });
      const { data: { user }, error } = await userClient.auth.getUser();
      if (error || !user) return json({ error: "سجّل الدخول بحسابك أولًا." }, 401);
      const { data: profile } = await admin.from("profiles").select("role").eq("id", user.id).maybeSingle();
      if (profile?.role !== "owner") return json({ error: "ربط TikTok متاح للمالك فقط." }, 403);

      const payload = b64url(enc.encode(JSON.stringify({ uid: user.id, exp: Date.now() + 10 * 60 * 1000, nonce: crypto.randomUUID() })));
      const state = payload + "." + await sign(payload, stateSecret);
      const params = new URLSearchParams({
        client_key: clientKey,
        response_type: "code",
        scope: "user.info.basic,video.publish",
        redirect_uri: redirectUri,
        state,
      });
      return json({ authorize_url: "https://www.tiktok.com/v2/auth/authorize/?" + params.toString() });
    }

    if (action !== "callback") return json({ error: "Unsupported action." }, 400);
    const code = url.searchParams.get("code");
    const state = url.searchParams.get("state") ?? "";
    const [payload, signature, extra] = state.split(".");
    if (!code || !payload || !signature || extra) return json({ error: "OAuth callback غير مكتمل." }, 400);
    if (await sign(payload, stateSecret) !== signature) return json({ error: "حالة الربط غير صالحة." }, 400);

    const decoded = JSON.parse(new TextDecoder().decode(Uint8Array.from(atob(payload.replace(/-/g, "+").replace(/_/g, "/") + "=".repeat((4 - payload.length % 4) % 4)), c => c.charCodeAt(0))));
    if (!decoded.uid || decoded.exp < Date.now()) return json({ error: "انتهت صلاحية محاولة الربط. ابدأ من جديد." }, 400);

    const tokenResponse = await fetch("https://open.tiktokapis.com/v2/oauth/token/", {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({
        client_key: clientKey, client_secret: clientSecret, code,
        grant_type: "authorization_code", redirect_uri: redirectUri,
      }),
    });
    const tokenData = await tokenResponse.json();
    if (!tokenResponse.ok || tokenData.error) return json({ error: "TikTok لم يُكمل التفويض.", details: tokenData.error_description ?? tokenData.error ?? "Token exchange failed" }, 400);

    const infoResponse = await fetch("https://open.tiktokapis.com/v2/user/info/?fields=open_id,display_name", {
      headers: { Authorization: `Bearer ${tokenData.access_token}` },
    });
    const infoData = await infoResponse.json();
    if (!infoResponse.ok || infoData.error?.code !== "ok") return json({ error: "تم التفويض لكن تعذر قراءة بيانات الحساب." }, 400);

    const row = {
      user_id: decoded.uid,
      open_id: infoData.data.user.open_id,
      display_name: infoData.data.user.display_name ?? null,
      access_token: tokenData.access_token,
      refresh_token: tokenData.refresh_token,
      access_expires_at: new Date(Date.now() + Number(tokenData.expires_in) * 1000).toISOString(),
      refresh_expires_at: new Date(Date.now() + Number(tokenData.refresh_expires_in) * 1000).toISOString(),
      updated_at: new Date().toISOString(),
    };
    const { error: saveError } = await admin.from("tiktok_connections").upsert(row);
    if (saveError) return json({ error: "تعذر حفظ الربط بأمان.", details: saveError.message }, 500);

    const appOrigin = Deno.env.get("APP_ORIGIN") ?? "https://abdelrahman362004-art.github.io";
    return Response.redirect(appOrigin + "/abdo-social-ai/?tiktok=connected", 302);
  } catch (error) {
    return json({ error: error instanceof Error ? error.message : "Unexpected server error" }, 500);
  }
});
