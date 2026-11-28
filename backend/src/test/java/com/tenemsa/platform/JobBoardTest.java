package com.tenemsa.platform;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Round 5, stage 15: the global Tenemsa Jobs board. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:jobboard-test;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class JobBoardTest {

    private static final String PASSWORD = "Passw0rd!Test";
    private record Tenant(String token, String slug, String name) {}

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired com.tenemsa.platform.recruitment.careers.JobAlertRepository alertRepo;
    @Autowired com.tenemsa.platform.recruitment.careers.JobAlertService alertService;

    private MockHttpServletResponse send(RequestBuilder rb) throws Exception { return mvc.perform(rb).andReturn().getResponse(); }

    private Tenant tenant(String label) throws Exception {
        String id = UUID.randomUUID().toString().substring(0, 8);
        String name = label + " " + id;
        MockHttpServletResponse res = send(post("/api/companies/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("companyName", name, "ownerName", "Board Owner", "email", "board" + id + "@example.com", "password", PASSWORD))));
        assertThat(res.getStatus()).isEqualTo(201);
        JsonNode b = json.readTree(res.getContentAsString());
        return new Tenant(b.get("token").asText(), b.get("companySlug").asText(), name);
    }

    private MockHttpServletResponse call(String method, String url, String token, Object body) throws Exception {
        var rb = switch (method) { case "POST" -> post(url); case "PUT" -> put(url); default -> get(url); };
        rb.header("Authorization", "Bearer " + token);
        if (body != null) rb.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        return send(rb);
    }

    private JsonNode ok(MockHttpServletResponse res, int expected) throws Exception {
        assertThat(res.getStatus()).as(res.getContentAsString()).isEqualTo(expected);
        return json.readTree(res.getContentAsString());
    }

    private long job(Tenant t, String title, String type, String location, String status) throws Exception {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("title", title); m.put("employmentType", type); m.put("location", location); m.put("department", "Engineering");
        m.put("description", "We need someone to build and run services. Zebra-keyword inside the text."); m.put("status", status);
        return ok(call("POST", "/api/recruitment/openings", t.token(), m), 201).get("id").asLong();
    }

    private JsonNode search(String query) throws Exception { return ok(send(get("/api/public/jobs" + query)), 200); }

    @Test
    void boardSearchFiltersAndOptOut() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 6);         // unique words keep this test independent of other tests' data
        Tenant a = tenant("Alpha"), b = tenant("Beta");
        long j1 = job(a, "Platform Engineer " + tag, "FULL_TIME", "Pune, India", "OPEN");
        job(a, "Draft Role " + tag, "FULL_TIME", "Pune, India", "DRAFT");
        job(b, "Support Intern " + tag, "INTERN", "Remote", "OPEN");

        // no sign-in; drafts never appear; each card carries its company
        JsonNode all = search("?q=" + tag);
        assertThat(all.get("total").asInt()).isEqualTo(2);
        assertThat(all.toString()).doesNotContain("Draft Role");
        assertThat(search("?q=" + tag + "&type=INTERN").get("items").get(0).get("company").get("slug").asText()).isEqualTo(b.slug());
        assertThat(search("?q=" + tag + "&location=pune").get("total").asInt()).isEqualTo(1);
        assertThat(search("?q=" + tag + "&company=" + a.slug()).get("total").asInt()).isEqualTo(1);
        assertThat(search("?q=" + tag + "&posted=7").get("total").asInt()).isEqualTo(2);
        assertThat(search("?q=zebra-keyword+" + tag).get("total").asInt()).isZero();       // all words must be in one phrase; nothing matches this exact phrase
        assertThat(search("?q=" + tag + "&size=1&page=1").get("items")).hasSize(1);
        assertThat(search("?q=%25").get("total").asInt()).isZero();                         // a % is a plain character, not a wildcard

        // detail page and facets
        JsonNode one = ok(send(get("/api/public/jobs/" + j1)), 200);
        assertThat(one.get("title").asText()).startsWith("Platform Engineer");
        assertThat(one.get("description").asText()).contains("Zebra-keyword");
        assertThat(one.get("company").get("name").asText()).isEqualTo(a.name());
        assertThat(ok(send(get("/api/public/jobs/facets")), 200).get("locations").toString()).contains("Pune, India");
        assertThat(send(get("/api/public/jobs/99999999")).getStatus()).isEqualTo(404);

        // a company can leave the board; its own careers page keeps working
        assertThat(ok(call("PUT", "/api/recruitment/listing", a.token(), Map.of("listed", false)), 200).get("listed").asBoolean()).isFalse();
        assertThat(search("?q=" + tag).get("total").asInt()).isEqualTo(1);
        assertThat(send(get("/api/public/jobs/" + j1)).getStatus()).isEqualTo(404);
        assertThat(ok(send(get("/api/public/careers/" + a.slug())), 200).get("openings")).hasSize(1);
        ok(call("PUT", "/api/recruitment/listing", a.token(), Map.of("listed", true)), 200);
        assertThat(search("?q=" + tag).get("total").asInt()).isEqualTo(2);
    }

    private long jobWith(Tenant t, Map<String, Object> extra) throws Exception {
        Map<String, Object> m = new java.util.LinkedHashMap<>(Map.of("title", "Role", "employmentType", "FULL_TIME", "description", "Some description for the role.", "status", "OPEN"));
        m.putAll(extra);
        return ok(call("POST", "/api/recruitment/openings", t.token(), m), 201).get("id").asLong();
    }

    @Test
    void payWorkModeAndRelevance() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 6);
        Tenant t = tenant("Pay");
        // the pay range is checked
        assertThat(call("POST", "/api/recruitment/openings", t.token(), Map.of("title", "Bad pay " + tag, "employmentType", "FULL_TIME", "description", "A description long enough.", "salaryMin", 900000, "salaryMax", 100000, "salaryCurrency", "INR", "salaryPeriod", "YEAR")).getStatus()).isEqualTo(400);
        assertThat(call("POST", "/api/recruitment/openings", t.token(), Map.of("title", "Bad mode " + tag, "employmentType", "FULL_TIME", "description", "A description long enough.", "workMode", "MOON")).getStatus()).isEqualTo(400);

        long older = jobWith(t, Map.of("title", "Engineer " + tag, "description", "Plain text about the role.", "workMode", "REMOTE",
                "salaryMin", 800000, "salaryMax", 1200000, "salaryCurrency", "INR", "salaryPeriod", "YEAR"));
        long newer = jobWith(t, Map.of("title", "Something else", "description", "This text mentions " + tag + " only in the description."));

        {
            JsonNode newest = search("?q=" + tag + "&sort=new");
            assertThat(newest.get("items").get(0).get("id").asLong()).isEqualTo(newer);
            JsonNode relevant = search("?q=" + tag);                                          // relevance is the default
            assertThat(relevant.get("items").get(0).get("id").asLong()).isEqualTo(older);      // a title match beats a newer description match
            JsonNode card = relevant.get("items").get(0);
            assertThat(card.get("workMode").asText()).isEqualTo("REMOTE");
            assertThat(card.get("salaryMin").asInt()).isEqualTo(800000);
            assertThat(card.get("salaryCurrency").asText()).isEqualTo("INR");
        }
        assertThat(search("?q=" + tag + "&workMode=REMOTE").get("total").asInt()).isEqualTo(1);
        assertThat(search("?q=" + tag + "&workMode=HYBRID").get("total").asInt()).isZero();

        // clearing the pay on edit
        ok(call("PUT", "/api/recruitment/openings/" + older, t.token(), Map.of("salaryPeriod", "YEAR")), 200);
        assertThat(ok(send(get("/api/public/jobs/" + older)), 200).get("salaryMin").isNull()).isTrue();

        // saved jobs
        JsonNode saved = json.readTree(send(get("/api/public/jobs/batch?ids=" + older + "," + newer + ",99999999")).getContentAsString());
        assertThat(saved).hasSize(2);
    }

    @Test
    void companyDirectoryAndSitemapShowOnlyPublicThings() throws Exception {
        Tenant t = tenant("Directory");
        long id = job(t, "Analyst", "FULL_TIME", "Mumbai", "OPEN");
        JsonNode dir = ok(send(get("/api/public/companies?q=" + t.name().substring("Directory ".length()).toLowerCase())), 200);
        assertThat(dir.get("items")).hasSize(1);
        assertThat(dir.get("items").get(0).get("openJobs").asInt()).isEqualTo(1);
        assertThat(dir.toString()).doesNotContain("contactEmail").doesNotContain("phone").doesNotContain("address");
        JsonNode page = ok(send(get("/api/public/careers/" + t.slug())), 200);
        assertThat(page.get("company").has("description")).isTrue();
        assertThat(page.toString()).doesNotContain("contactEmail");

        String xml = send(get("/sitemap.xml")).getContentAsString();
        assertThat(xml).contains("/jobs/" + id).contains("/careers/" + t.slug()).startsWith("<?xml");
        assertThat(send(get("/robots.txt")).getContentAsString()).contains("Sitemap:").contains("Disallow: /admin");
    }

    @Test
    void jobAlertsNeedConfirmationAndCanBeRemoved() throws Exception {
        String addr = "seeker" + UUID.randomUUID().toString().substring(0, 6) + "@example.com";
        String tag = UUID.randomUUID().toString().substring(0, 6);
        Tenant t = tenant("Alerts");
        Map<String, Object> body = Map.of("email", addr, "keywords", tag, "frequency", "DAILY");
        assertThat(send(post("/api/public/jobs/alerts").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("email", "nope", "keywords", tag)))).getStatus()).isEqualTo(400);
        assertThat(send(post("/api/public/jobs/alerts").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("email", addr)))).getStatus()).isEqualTo(400);   // nothing to watch
        assertThat(send(post("/api/public/jobs/alerts").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("email", addr, "keywords", tag, "website", "spam")))).getStatus()).isEqualTo(200);
        assertThat(alertRepo.findByEmailIgnoreCase(addr)).isEmpty();                                   // the hidden field caught a bot
        assertThat(send(post("/api/public/jobs/alerts").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))).getStatus()).isEqualTo(200);
        var alert = alertRepo.findByEmailIgnoreCase(addr).get(0);
        assertThat(alert.isConfirmed()).isFalse();
        assertThat(alertService.sendOne(alert, LocalDateTime.now())).isZero();

        // repeating the same search does not make a second alert
        send(post("/api/public/jobs/alerts").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
        assertThat(alertRepo.findByEmailIgnoreCase(addr)).hasSize(1);

        String ok = json.writeValueAsString(Map.of("token", alert.getToken()));
        assertThat(json.readTree(send(post("/api/public/jobs/alerts/confirm").contentType(MediaType.APPLICATION_JSON).content(ok)).getContentAsString()).get("ok").asBoolean()).isTrue();
        assertThat(json.readTree(send(post("/api/public/jobs/alerts/confirm").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("token", "wrong")))).getContentAsString()).get("ok").asBoolean()).isFalse();

        // a job posted after confirming is sent once, and not again straight away
        job(t, "Alert match " + tag, "FULL_TIME", "Pune", "OPEN");
        var confirmed = alertRepo.findByToken(alert.getToken()).orElseThrow();
        assertThat(alertService.sendOne(confirmed, LocalDateTime.now())).isEqualTo(1);
        assertThat(alertService.sendOne(alertRepo.findByToken(alert.getToken()).orElseThrow(), LocalDateTime.now())).isZero();

        // one-click removal
        assertThat(json.readTree(send(post("/api/public/jobs/alerts/unsubscribe").contentType(MediaType.APPLICATION_JSON).content(ok)).getContentAsString()).get("ok").asBoolean()).isTrue();
        assertThat(alertRepo.findByEmailIgnoreCase(addr)).isEmpty();
    }
}
