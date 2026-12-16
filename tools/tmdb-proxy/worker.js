// Minimal TMDB reverse proxy for Cloudflare Workers (free tier is plenty for personal use).
// Deploy:  npm create cloudflare@latest  ->  paste this file as the Worker  ->  deploy.
// Then set TMDB_PROXY_URL=https://<your-worker>.workers.dev in local.properties / the repo secret.
//
// It only forwards two TMDB path spaces and nothing else, so it cannot be used as an open proxy:
//   /3/...    -> https://api.themoviedb.org/3/...
//   /t/p/...  -> https://image.tmdb.org/t/p/...
// The app sends its TMDB key to YOUR worker (header or query); keep the worker private to you and disable request
// logging in the Worker settings if you do not want keys stored in logs.
export default {
  async fetch(request) {
    const url = new URL(request.url);
    let upstream;
    if (url.pathname.startsWith("/3/")) upstream = "https://api.themoviedb.org";
    else if (url.pathname.startsWith("/t/p/")) upstream = "https://image.tmdb.org";
    else return new Response("Not found", { status: 404 });
    if (request.method !== "GET" && request.method !== "HEAD") return new Response("Method not allowed", { status: 405 });
    const target = new Request(upstream + url.pathname + url.search, { method: request.method, headers: request.headers });
    target.headers.delete("host");
    const res = await fetch(target, { cf: { cacheEverything: url.pathname.startsWith("/t/p/"), cacheTtl: 86400 } });
    const out = new Response(res.body, res);
    out.headers.set("Access-Control-Allow-Origin", "*");
    return out;
  },
};
