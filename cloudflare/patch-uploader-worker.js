const ALLOWED_ORIGIN = "https://harbertraj.github.io";

export default {
  async fetch(request, env) {
    const origin = request.headers.get("Origin") || "";
    const cors = {
      "Access-Control-Allow-Origin": ALLOWED_ORIGIN,
      "Access-Control-Allow-Methods": "POST, OPTIONS",
      "Access-Control-Allow-Headers": "Authorization, Content-Type",
      "Vary": "Origin"
    };

    if (origin !== ALLOWED_ORIGIN) {
      return new Response("Forbidden origin", { status: 403 });
    }
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: cors });
    }
    const json = (body, status = 200) => new Response(JSON.stringify(body), {
      status, headers: { ...cors, "Content-Type": "application/json", "Cache-Control": "no-store" }
    });
    if (request.method !== "POST") return json({ error: "Method not allowed" }, 405);

    const supplied = (request.headers.get("Authorization") || "").replace(/^Bearer\s+/i, "");
    if (!env.UPLOAD_PASSWORD || supplied.length !== env.UPLOAD_PASSWORD.length || supplied !== env.UPLOAD_PASSWORD) {
      return json({ error: "Invalid uploader passcode" }, 401);
    }
    if (!env.GITHUB_TOKEN) return json({ error: "Backend GitHub token is not configured" }, 500);

    let payload;
    try { payload = await request.json(); } catch { return json({ error: "Invalid JSON body" }, 400); }
    if (typeof payload.patch !== "string" || payload.patch.length === 0 || new TextEncoder().encode(payload.patch).length > 5 * 1024 * 1024) {
      return json({ error: "Patch must be between 1 byte and 5 MB" }, 400);
    }
    if (!payload.patch.includes("diff --git ") && !payload.patch.startsWith("From ")) {
      return json({ error: "Uploaded content is not a recognised Git patch" }, 400);
    }

    const bytes = new TextEncoder().encode(payload.patch);
    let binary = "";
    for (let i = 0; i < bytes.length; i += 0x8000) {
      binary += String.fromCharCode(...bytes.subarray(i, i + 0x8000));
    }
    const encodedPatch = btoa(binary);

    const filename = "patch-" + crypto.randomUUID() + ".patch";
    const path = "patch-inbox/" + filename;
    const api = "https://api.github.com/repos/Harbertraj/Beatraxus/contents/" + path;
    const result = await fetch(api, {
      method: "PUT",
      headers: {
        "Accept": "application/vnd.github+json",
        "Authorization": "Bearer " + env.GITHUB_TOKEN,
        "X-GitHub-Api-Version": "2022-11-28",
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        message: "Upload patch for automatic application",
        content: encodedPatch,
        branch: "main"
      })
    });
    const data = await result.json().catch(() => ({}));
    if (!result.ok) return json({ error: data.message || "GitHub upload failed" }, result.status);
    return json({
      ok: true,
      filename,
      commitUrl: data.commit?.html_url || null,
      actionsUrl: "https://github.com/Harbertraj/Beatraxus/actions"
    }, 201);
  }
};