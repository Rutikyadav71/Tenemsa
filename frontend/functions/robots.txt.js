// Cloudflare Pages Function: serves /robots.txt from the API (it points search engines at the sitemap).
// See sitemap.xml.js for why this is passed through.
export async function onRequestGet({ env }) {
  const res = await fetch(`${env.API_ORIGIN}/robots.txt`);
  return new Response(res.body, {
    status: res.status,
    headers: {
      "content-type": res.headers.get("content-type") || "text/plain",
      "cache-control": "public, max-age=3600",
    },
  });
}
