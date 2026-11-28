package com.tenemsa.platform;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Round 5, stage 14: CV upload and the public careers page. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:careers-test;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CareersTest {

    private static final String PASSWORD = "Passw0rd!Test";
    private record Tenant(String token, String slug) {}

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private MockHttpServletResponse send(RequestBuilder rb) throws Exception { return mvc.perform(rb).andReturn().getResponse(); }

    private Tenant tenant() throws Exception {
        String id = UUID.randomUUID().toString().substring(0, 8);
        MockHttpServletResponse res = send(post("/api/companies/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("companyName", "Careers " + id, "ownerName", "Careers Owner", "email", "car" + id + "@example.com", "password", PASSWORD))));
        assertThat(res.getStatus()).isEqualTo(201);
        JsonNode b = json.readTree(res.getContentAsString());
        return new Tenant(b.get("token").asText(), b.get("companySlug").asText());
    }

    private MockHttpServletResponse call(String method, String url, String token, Object body) throws Exception {
        var rb = switch (method) { case "POST" -> post(url); case "DELETE" -> delete(url); default -> get(url); };
        rb.header("Authorization", "Bearer " + token);
        if (body != null) rb.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        return send(rb);
    }

    private JsonNode ok(MockHttpServletResponse res, int expected) throws Exception {
        assertThat(res.getStatus()).as(res.getContentAsString()).isEqualTo(expected);
        String b = res.getContentAsString();
        return b.isEmpty() ? null : json.readTree(b);
    }

    private long opening(Tenant t, String title, String status) throws Exception {
        return ok(call("POST", "/api/recruitment/openings", t.token(), Map.of("title", title, "employmentType", "FULL_TIME", "description", "Build and run our Java services.", "status", status)), 201).get("id").asLong();
    }

    private static final byte[] PDF = "%PDF-1.4 fake pdf body for tests".getBytes(StandardCharsets.UTF_8);

    private MockHttpServletResponse apply(Tenant t, long openingId, String email, String website, MockMultipartFile cv) throws Exception {
        MockMultipartHttpServletRequestBuilder rb = multipart("/api/public/careers/apply");
        if (cv != null) rb.file(cv);
        rb.param("slug", t.slug()).param("openingId", String.valueOf(openingId)).param("name", "Priya Shah").param("email", email).param("cover", "I have five years of Java experience.");
        if (website != null) rb.param("website", website);
        return send(rb);
    }

    private String mail() { return "priya" + UUID.randomUUID().toString().substring(0, 6) + "@example.com"; }

    @Test
    void publicPageShowsOnlyOpenJobsAndApplicationsReachHr() throws Exception {
        Tenant t = tenant();
        long open = opening(t, "Backend Engineer", "OPEN");
        long draft = opening(t, "Secret Role", "DRAFT");

        // no sign-in needed, drafts are not shown, unknown companies do not exist
        JsonNode page = ok(send(get("/api/public/careers/" + t.slug())), 200);
        assertThat(page.get("openings")).hasSize(1);
        assertThat(page.get("openings").get(0).get("title").asText()).isEqualTo("Backend Engineer");
        assertThat(page.toString()).doesNotContain("Secret Role");
        assertThat(send(get("/api/public/careers/no-such-company-xyz")).getStatus()).isEqualTo(404);

        String email = mail();
        ok(apply(t, open, email, null, new MockMultipartFile("cv", "My CV.pdf", "application/pdf", PDF)), 200);
        JsonNode list = ok(call("GET", "/api/recruitment/openings/" + open + "/candidates", t.token(), null), 200);
        assertThat(list).hasSize(1);
        assertThat(list.get(0).get("origin").asText()).isEqualTo("CAREERS");
        long cand = list.get(0).get("id").asLong();

        JsonNode detail = ok(call("GET", "/api/recruitment/candidates/" + cand, t.token(), null), 200);
        assertThat(detail.get("cv").get("fileName").asText()).isEqualTo("My CV.pdf");
        assertThat(detail.get("history").toString()).contains("five years of Java");
        MockHttpServletResponse dl = call("GET", "/api/recruitment/candidates/" + cand + "/cv", t.token(), null);
        assertThat(dl.getStatus()).isEqualTo(200);
        assertThat(dl.getContentType()).isEqualTo("application/pdf");
        assertThat(dl.getContentAsByteArray()).isEqualTo(PDF);

        // the CV can only be downloaded by HR, and not without signing in
        assertThat(send(get("/api/recruitment/candidates/" + cand + "/cv")).getStatus()).isIn(401, 403);

        // the same person cannot apply twice; drafts and closed jobs refuse applications
        assertThat(apply(t, open, email, null, null).getStatus()).isEqualTo(400);
        assertThat(apply(t, draft, mail(), null, null).getStatus()).isEqualTo(400);
    }

    @Test
    void badFilesAndBotsCreateNothing() throws Exception {
        Tenant t = tenant();
        long open = opening(t, "Backend Engineer", "OPEN");

        // a text file renamed to .pdf is refused: the file's own bytes decide the type
        MockMultipartFile fake = new MockMultipartFile("cv", "cv.pdf", "application/pdf", "just some text, not a pdf".getBytes(StandardCharsets.UTF_8));
        assertThat(apply(t, open, mail(), null, fake).getStatus()).isEqualTo(400);
        // an executable is refused too
        MockMultipartFile exe = new MockMultipartFile("cv", "cv.exe", "application/octet-stream", new byte[]{'M', 'Z', 1, 2, 3, 4});
        assertThat(apply(t, open, mail(), null, exe).getStatus()).isEqualTo(400);
        // a filled hidden field looks like success but creates nobody
        assertThat(apply(t, open, mail(), "http://spam.example", null).getStatus()).isEqualTo(200);
        assertThat(ok(call("GET", "/api/recruitment/openings/" + open + "/candidates", t.token(), null), 200)).isEmpty();
    }

    @Test
    void hrCanAttachReplaceAndRemoveACv() throws Exception {
        Tenant t = tenant();
        long open = opening(t, "Backend Engineer", "OPEN");
        long cand = ok(call("POST", "/api/recruitment/candidates", t.token(), Map.of("openingId", open, "name", "Ravi Kumar", "email", mail(), "origin", "REFERRAL")), 201).get("id").asLong();
        assertThat(ok(call("GET", "/api/recruitment/candidates/" + cand, t.token(), null), 200).get("cv").isNull()).isTrue();

        MockMultipartHttpServletRequestBuilder up = multipart("/api/recruitment/candidates/" + cand + "/cv");
        up.file(new MockMultipartFile("file", "first.pdf", "application/pdf", PDF)).header("Authorization", "Bearer " + t.token());
        assertThat(ok(send(up), 200).get("cv").get("fileName").asText()).isEqualTo("first.pdf");
        MockMultipartHttpServletRequestBuilder again = multipart("/api/recruitment/candidates/" + cand + "/cv");
        again.file(new MockMultipartFile("file", "second.pdf", "application/pdf", PDF)).header("Authorization", "Bearer " + t.token());
        assertThat(ok(send(again), 200).get("cv").get("fileName").asText()).isEqualTo("second.pdf");

        assertThat(ok(call("DELETE", "/api/recruitment/candidates/" + cand + "/cv", t.token(), null), 200).get("cv").isNull()).isTrue();
        assertThat(call("GET", "/api/recruitment/candidates/" + cand + "/cv", t.token(), null).getStatus()).isEqualTo(400);
    }
}
