// Takes a feedback report from the app and posts it to a private Discord channel. The webhook lives only here, as a
// secret: an APK can be read by anyone who holds it, and a webhook read out of one can post whatever it likes.

interface Env {
  FEEDBACK_APP_SECRET: string;
  DISCORD_WEBHOOK: string;
  LIMITER?: { limit(options: { key: string }): Promise<{ success: boolean }> };
}

// Discord takes 10 MiB of files from a webhook; a little is left for the rest of the request.
const MAX_BODY = 9.5 * 1024 * 1024;
const MAX_IMAGES = 4;
const TAGS: Record<string, string> = {
  bug: "🐛 Error",
  idea: "💡 Idea",
  design: "🎨 Diseño",
  performance: "⚡ Rendimiento",
  playback: "🎧 Audio y reproducción",
  other: "💬 Otro",
};

const hex = (bytes: ArrayBuffer) => [...new Uint8Array(bytes)].map((b) => b.toString(16).padStart(2, "0")).join("");

// HMAC-SHA256 of "timestamp.sha256(body)" under the secret the app and this Worker share. It keeps casual use of the
// URL out; it is not proof against someone who reads the secret out of the APK, which the rate limit is for.
async function signedByTheApp(request: Request, body: ArrayBuffer, secret: string): Promise<boolean> {
  if (!secret) return false;
  const ts = Number(request.headers.get("x-auden-ts"));
  const sig = request.headers.get("x-auden-sig") ?? "";
  if (!Number.isFinite(ts) || Math.abs(Date.now() / 1000 - ts) > 300 || !/^[0-9a-f]{64}$/.test(sig)) return false;
  const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["verify"]);
  const digest = hex(await crypto.subtle.digest("SHA-256", body));
  const bytes = new Uint8Array(sig.match(/../g)!.map((h) => parseInt(h, 16)));
  return crypto.subtle.verify("HMAC", key, bytes, new TextEncoder().encode(`${ts}.${digest}`));
}

const text = (value: unknown, max: number) => (typeof value === "string" ? value.trim().slice(0, max) : "");

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    if (request.method !== "POST" || new URL(request.url).pathname !== "/feedback") return new Response("not found", { status: 404 });

    const ip = request.headers.get("cf-connecting-ip") ?? "unknown";
    if (env.LIMITER && !(await env.LIMITER.limit({ key: ip })).success) return new Response("slow down", { status: 429 });
    if (Number(request.headers.get("content-length") ?? 0) > MAX_BODY) return new Response("too large", { status: 413 });

    const body = await request.arrayBuffer();
    if (body.byteLength > MAX_BODY) return new Response("too large", { status: 413 });
    if (!(await signedByTheApp(request, body, env.FEEDBACK_APP_SECRET))) return new Response("unauthorized", { status: 401 });

    let form: FormData;
    let report: { description?: unknown; tags?: unknown; contact?: unknown; app?: unknown; device?: unknown };
    try {
      form = await new Response(body, { headers: { "content-type": request.headers.get("content-type") ?? "" } }).formData();
      report = JSON.parse(String(form.get("report")));
    } catch {
      return new Response("bad request", { status: 400 });
    }

    const description = text(report.description, 4000);
    const tags = (Array.isArray(report.tags) ? report.tags : []).filter((t): t is string => typeof t === "string" && t in TAGS);
    if (!description || tags.length === 0) return new Response("description and tag required", { status: 400 });

    const fields = [
      { name: "Versión", value: text(report.app, 200) },
      { name: "Contacto", value: text(report.contact, 200) },
      { name: "Dispositivo", value: text(report.device, 1000) },
    ].filter((f) => f.value);

    const out = new FormData();
    out.set(
      "payload_json",
      JSON.stringify({
        username: "Auden Feedback",
        // What a person typed never pings anyone.
        allowed_mentions: { parse: [] },
        embeds: [{ title: tags.map((t) => TAGS[t]).join(" · "), description, fields, timestamp: new Date().toISOString() }],
      }),
    );
    let n = 0;
    const attach = (value: unknown, name: string) => {
      if (value && typeof value !== "string") out.set(`files[${n++}]`, value as Blob, name);
    };
    form.getAll("image").slice(0, MAX_IMAGES).forEach((image, i) => attach(image, `imagen-${i + 1}.jpg`));
    attach(form.get("video"), "video.mp4");
    attach(form.get("logs"), "logs.txt");

    const sent = await fetch(env.DISCORD_WEBHOOK, { method: "POST", body: out });
    if (!sent.ok) {
      console.log("discord", sent.status, (await sent.text()).slice(0, 300));
      return new Response("upstream", { status: 502 });
    }
    return new Response(null, { status: 204 });
  },
};
