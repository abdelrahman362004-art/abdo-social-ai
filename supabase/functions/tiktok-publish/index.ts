import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": Deno.env.get("APP_ORIGIN") ?? "https://abdelrahman362004-art.github.io",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const json = (data: unknown, status = 200) => new Response(JSON.stringify(data), { status, headers: { ...cors, "Content-Type": "application/json" } });

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return json({ error: "Use POST." }, 405);
  try {
    const env = (key: string) => {
      const value = Deno.env.get(key);
      if (!value) throw new Error(`Missing server secret: ${key}`);
      return value;
    };
    const supabaseUrl = env("SUPABASE_URL");
    const serviceKey = env("SUPABASE_SERVICE_ROLE_KEY");
    const anonKey = env("SUPABASE_ANON_KEY");
    const auth = req.headers.get("Authorization") ?? "";
    const userClient = createClient(supabaseUrl, anonKey, { global: { headers: { Authorization: auth } } });
    const { data: { user }, error: authError } = await userClient.auth.getUser();
    if (authError || !user) return json({ error: "سجّل الدخول أولًا." }, 401);

    const admin = createClient(supabaseUrl, serviceKey);
    const { data: profile } = await admin.from("profiles").select("role").eq("id", user.id).maybeSingle();
    if (profile?.role !== "owner") return json({ error: "النشر متاح للمالك فقط." }, 403);

    const body = await req.json();
    const videoUrl = String(body.video_url ?? "");
    const title = String(body.title ?? "").slice(0, 150);
    const privacy = String(body.privacy_level ?? "SELF_ONLY");
    if (!videoUrl.startsWith("https://") || !title || !["PUBLIC_TO_EVERYONE", "MUTUAL_FOLLOW_FRIENDS", "SELF_ONLY"].includes(privacy)) {
      return json({ error: "أرسل رابط فيديو HTTPS وعنوانًا ومستوى خصوصية صحيحًا." }, 400);
    }
    const { data: connection } = await admin.from("tiktok_connections").select("access_token,access_expires_at").eq("user_id", user.id).maybeSingle();
    if (!connection) return json({ error: "اربط حساب TikTok أولًا." }, 409);
    if (new Date(connection.access_expires_at).getTime() < Date.now() + 60_000) return json({ error: "انتهت صلاحية ربط TikTok؛ يلزم تجديد التفويض." }, 409);

    const creatorResponse = await fetch("https://open.tiktokapis.com/v2/post/publish/creator_info/query/", {
      method: "POST", headers: { Authorization: `Bearer ${connection.access_token}`, "Content-Type": "application/json; charset=UTF-8" }, body: "{}",
    });
    const creator = await creatorResponse.json();
    if (!creatorResponse.ok || creator.error?.code !== "ok") return json({ error: "تعذر التحقق من إعدادات منشئ TikTok.", details: creator.error?.message }, 400);
    const allowed = creator.data?.privacy_level_options ?? [];
    if (!allowed.includes(privacy)) return json({ error: "مستوى الخصوصية غير متاح لهذا الحساب.", allowed_privacy_levels: allowed }, 400);
    if (creator.data?.comment_disabled === true && body.disable_comment === false) return json({ error: "إعدادات التعليقات لا تسمح بهذا الاختيار." }, 400);

    const initResponse = await fetch("https://open.tiktokapis.com/v2/post/publish/video/init/", {
      method: "POST",
      headers: { Authorization: `Bearer ${connection.access_token}`, "Content-Type": "application/json; charset=UTF-8" },
      body: JSON.stringify({
        post_info: {
          title,
          privacy_level: privacy,
          disable_comment: body.disable_comment !== false,
          disable_duet: body.disable_duet !== false,
          disable_stitch: body.disable_stitch !== false,
        },
        source_info: { source: "PULL_FROM_URL", video_url: videoUrl },
      }),
    });
    const result = await initResponse.json();
    if (!initResponse.ok || result.error?.code !== "ok") return json({ error: "TikTok رفض بدء النشر.", details: result.error?.message ?? result.error?.code }, 400);
    return json({ ok: true, publish_id: result.data.publish_id, message: "تم إرسال طلب النشر إلى TikTok. راجع حالة النشر من خلال واجهة الحالة الرسمية." });
  } catch (error) {
    return json({ error: error instanceof Error ? error.message : "Unexpected server error" }, 500);
  }
});
