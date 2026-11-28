package com.tenemsa.platform.recruitment.careers;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** What search engines read: a sitemap of the public pages and the jobs on them, and robots.txt. Serve both from the site's root (see docs/jobs-board.md). */
@RestController
public class SeoController {

    private final JobBoardRepository repo;
    private final String site;

    public SeoController(JobBoardRepository repo, @Value("${app.frontend-url}") String frontendUrl) { this.repo = repo; this.site = frontendUrl.replaceAll("/+$", ""); }

    @GetMapping(value = "/sitemap.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity<String> sitemap() {
        StringBuilder x = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
        for (String p : List.of("/", "/jobs", "/companies", "/how-it-works", "/contact")) url(x, site + p, null);
        for (Object[] j : repo.sitemapJobs(PageRequest.of(0, 5000))) url(x, site + "/jobs/" + j[0], (LocalDateTime) j[2]);
        for (String slug : repo.sitemapCompanies(PageRequest.of(0, 2000))) url(x, site + "/careers/" + slug, null);
        x.append("</urlset>\n");
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.maxAge(1, TimeUnit.HOURS).cachePublic()).body(x.toString());
    }

    @GetMapping(value = "/robots.txt", produces = MediaType.TEXT_PLAIN_VALUE)
    public String robots() {
        return "User-agent: *\nAllow: /\nDisallow: /admin\nDisallow: /user\nDisallow: /settings\nDisallow: /api/\nSitemap: " + site + "/sitemap.xml\n";
    }

    private static void url(StringBuilder x, String loc, LocalDateTime lastmod) {
        x.append("  <url><loc>").append(esc(loc)).append("</loc>");
        if (lastmod != null) x.append("<lastmod>").append(DateTimeFormatter.ISO_INSTANT.format(lastmod.toInstant(ZoneOffset.UTC))).append("</lastmod>");
        x.append("</url>\n");
    }

    private static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;"); }
}
