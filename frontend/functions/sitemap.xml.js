// Cloudflare Pages Function: serves /sitemap.xml on the website's own address.
// The list of live jobs is built by the API; Google only trusts a sitemap that lives on the same site,
// so this passes the API's answer through. (Local Docker uses nginx.conf for the same job.)
// API_ORIGIN is set in the Pages project: Settings > Variables, for example https://tenemsa-api.duckdns.org
export async function onRequestGet({ env }) {
  const res = await fetch(`${env.API_ORIGIN}/sitemap.xml`);
  return new Response(res.body, {
    status: res.status,
    headers: {
      "content-type": res.headers.get("content-type") || "application/xml",
      "cache-control": "public, max-age=3600",
    },
  });
}
