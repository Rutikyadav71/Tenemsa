package com.tenemsa.platform;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tenemsa.platform.billing.model.Plan;
import com.tenemsa.platform.billing.repository.PlanRepository;
import com.tenemsa.platform.connections.provider.ConnectorHttp;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Round 5: interview scheduling, panels, scorecards, reports and Zoom meetings through the company connection (Zoom is stubbed). */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:interviews-test;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "connections.secret=0123456789abcdef0123456789abcdef-test",
        "connections.zoom.client-id=z-client", "connections.zoom.client-secret=z-secret",
        "app.backend-url=http://localhost:8080", "app.frontend-url=http://localhost:5173"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InterviewsTest {

    private static final String PASSWORD = "Passw0rd!Test";
    private record Tenant(String token, String slug) {}
    private record Person(String token, int empId) {}

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired PlanRepository plans;
    @MockitoBean ConnectorHttp http;

    @BeforeEach
    void stubZoom() throws Exception {
        if (plans.count() == 0) {
            Plan free = new Plan();
            free.setCode("FREE"); free.setName("Free"); free.setPricePaise(0); free.setMaxConnections(5); free.setSortOrder(1); free.setActive(true);
            plans.save(free);
        }
        when(http.postFormBasic(anyString(), anyMap(), anyString(), anyString())).thenReturn(json.readTree("{\"access_token\":\"zoom_secret_token\",\"refresh_token\":\"zr\",\"expires_in\":3600}"));
        when(http.get(anyString(), anyString())).thenReturn(json.readTree("{\"email\":\"hr@zoom.example\"}"));
        when(http.postJson(anyString(), anyString(), any())).thenReturn(json.readTree("{\"join_url\":\"https://zoom.us/j/123456\",\"id\":123456}"));
    }

    private MockHttpServletResponse send(RequestBuilder rb) throws Exception { return mvc.perform(rb).andReturn().getResponse(); }

    private Tenant tenant() throws Exception {
        String id = UUID.randomUUID().toString().substring(0, 8);
        MockHttpServletResponse res = send(post("/api/companies/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("companyName", "Intv " + id, "ownerName", "Intv Owner", "email", "intv" + id + "@example.com", "password", PASSWORD))));
        assertThat(res.getStatus()).isEqualTo(201);
        JsonNode b = json.readTree(res.getContentAsString());
        return new Tenant(b.get("token").asText(), b.get("companySlug").asText());
    }

    private MockHttpServletResponse call(String method, String url, String token, Object body) throws Exception {
        var rb = switch (method) { case "POST" -> post(url); case "PUT" -> put(url); case "DELETE" -> delete(url); default -> get(url); };
        rb.header("Authorization", "Bearer " + token);
        if (body != null) rb.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        return send(rb);
    }

    private JsonNode ok(MockHttpServletResponse res, int expected) throws Exception {
        assertThat(res.getStatus()).as(res.getContentAsString()).isEqualTo(expected);
        String b = res.getContentAsString();
        return b.isEmpty() ? null : json.readTree(b);
    }

    private Person person(Tenant t, String label) throws Exception {
        String email = label + t.slug() + "@example.com";
        Map<String, Object> emp = new LinkedHashMap<>();
        emp.put("name", label); emp.put("email", email); emp.put("password", PASSWORD); emp.put("role", "EMPLOYEE");
        JsonNode created = ok(call("POST", "/api/employees", t.token(), emp), 200);
        JsonNode login = ok(send(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", PASSWORD, "workspace", t.slug())))), 200);
        return new Person(login.get("token").asText(), created.get("empId").asInt());
    }

    private long candidate(Tenant t) throws Exception {
        long opening = ok(call("POST", "/api/recruitment/openings", t.token(), Map.of("title", "Backend Engineer", "employmentType", "FULL_TIME", "description", "Build and run our Java services.", "status", "OPEN")), 201).get("id").asLong();
        return ok(call("POST", "/api/recruitment/candidates", t.token(), Map.of("openingId", opening, "name", "Priya Shah", "email", "priya" + UUID.randomUUID().toString().substring(0, 6) + "@example.com", "origin", "REFERRAL")), 201).get("id").asLong();
    }

    private Map<String, Object> slot(long candidateId, String mode, Instant at, List<Integer> panel) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("candidateId", candidateId); m.put("round", "Technical round"); m.put("startsAt", at.toString()); m.put("durationMin", 45);
        m.put("mode", mode); m.put("interviewers", panel);
        return m;
    }

    private Instant inDays(int d) { return Instant.now().plus(d, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MINUTES); }

    @Test
    void scheduleCollectScorecardsAndReport() throws Exception {
        Tenant t = tenant();
        Person ann = person(t, "ann"), bob = person(t, "bob"), carl = person(t, "carl");
        long cand = candidate(t);
        Instant at = inDays(2);

        // employees cannot schedule
        assertThat(call("POST", "/api/interviews", ann.token(), slot(cand, "ONSITE", at, List.of(ann.empId()))).getStatus()).isEqualTo(403);

        JsonNode iv = ok(call("POST", "/api/interviews", t.token(), slot(cand, "ONSITE", at, List.of(ann.empId(), bob.empId()))), 201);
        long id = iv.get("id").asLong();
        assertThat(iv.get("status").asText()).isEqualTo("SCHEDULED");
        assertThat(iv.get("panel")).hasSize(2);
        // the candidate moved into the interview stage
        assertThat(ok(call("GET", "/api/recruitment/candidates/" + cand, t.token(), null), 200).get("stage").asText()).isEqualTo("INTERVIEW");

        // the same person cannot be in two overlapping interviews
        assertThat(call("POST", "/api/interviews", t.token(), slot(cand, "ONSITE", at.plus(15, ChronoUnit.MINUTES), List.of(ann.empId()))).getStatus()).isEqualTo(400);
        // past times are refused
        assertThat(call("POST", "/api/interviews", t.token(), slot(cand, "ONSITE", Instant.now().minus(1, ChronoUnit.DAYS), List.of(carl.empId()))).getStatus()).isEqualTo(400);

        // panel members see it, others do not
        assertThat(ok(call("GET", "/api/interviews", ann.token(), null), 200)).hasSize(1);
        assertThat(ok(call("GET", "/api/interviews", carl.token(), null), 200)).isEmpty();
        assertThat(call("GET", "/api/interviews/" + id, carl.token(), null).getStatus()).isEqualTo(403);
        assertThat(ok(call("GET", "/api/interviews/" + id, ann.token(), null), 200).has("candidateEmail")).isFalse();
        assertThat(call("POST", "/api/interviews/" + id + "/feedback", carl.token(), Map.of("rating", 4, "recommendation", "YES")).getStatus()).isEqualTo(403);

        // scorecards are checked, then collected; reports are for HR only
        assertThat(call("POST", "/api/interviews/" + id + "/feedback", ann.token(), Map.of("rating", 9, "recommendation", "YES")).getStatus()).isEqualTo(400);
        assertThat(call("POST", "/api/interviews/" + id + "/feedback", ann.token(), Map.of("rating", 4, "recommendation", "MAYBE")).getStatus()).isEqualTo(400);
        ok(call("POST", "/api/interviews/" + id + "/feedback", ann.token(), Map.of("rating", 5, "recommendation", "STRONG_YES", "strengths", "Great system design")), 200);
        assertThat(call("GET", "/api/interviews/" + id + "/report", ann.token(), null).getStatus()).isEqualTo(403);
        JsonNode half = ok(call("GET", "/api/interviews/" + id + "/report", t.token(), null), 200);
        assertThat(half.get("summary").get("submitted").asInt()).isEqualTo(1);
        assertThat(half.get("pending")).hasSize(1);

        JsonNode done = ok(call("POST", "/api/interviews/" + id + "/feedback", bob.token(), Map.of("rating", 3, "recommendation", "YES", "concerns", "Thin on testing")), 200);
        assertThat(done.get("status").asText()).isEqualTo("COMPLETED");   // everyone has answered
        JsonNode report = ok(call("GET", "/api/interviews/" + id + "/report", t.token(), null), 200);
        assertThat(report.get("summary").get("averageRating").asDouble()).isEqualTo(4.0);
        assertThat(report.get("summary").get("verdict").asText()).isEqualTo("RECOMMEND_HIRE");
        assertThat(report.get("summary").get("concerns")).hasSize(1);
        assertThat(report.get("text").asText()).contains("Priya Shah").contains("Great system design");

        JsonNode all = ok(call("GET", "/api/interviews/candidate/" + cand + "/report", t.token(), null), 200);
        assertThat(all.get("rounds")).hasSize(1);
        assertThat(all.get("overall").get("submitted").asInt()).isEqualTo(2);
    }

    @Test
    void zoomNeedsAConnectionThenCreatesTheMeetingAndCancelsIt() throws Exception {
        Tenant t = tenant();
        Person ann = person(t, "ann");
        long cand = candidate(t);
        Instant at = inDays(3);

        // nothing connected yet: a clear, fixable message
        MockHttpServletResponse none = call("POST", "/api/interviews", t.token(), slot(cand, "ZOOM", at, List.of(ann.empId())));
        assertThat(none.getStatus()).isEqualTo(409);
        assertThat(none.getContentAsString()).contains("Zoom is not connected");

        // an admin connects Zoom once for the company
        ok(call("PUT", "/api/connections/apps/zoom", t.token(), Map.of("enabled", true)), 200);
        String url = ok(call("POST", "/api/connections/zoom/authorize-company", t.token(), null), 200).get("url").asText();
        assertThat(url).startsWith("https://zoom.us/oauth/authorize");
        String state = java.net.URLDecoder.decode(UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst("state"), java.nio.charset.StandardCharsets.UTF_8);
        assertThat(mvc.perform(get("/api/connections/callback/zoom").param("code", "abc").param("state", state)).andReturn().getResponse().getHeader("Location")).contains("status=ok");

        JsonNode iv = ok(call("POST", "/api/interviews", t.token(), slot(cand, "ZOOM", at, List.of(ann.empId()))), 201);
        assertThat(iv.get("meetingUrl").asText()).isEqualTo("https://zoom.us/j/123456");
        long id = iv.get("id").asLong();

        JsonNode cancelled = ok(call("POST", "/api/interviews/" + id + "/cancel", t.token(), null), 200);
        assertThat(cancelled.get("status").asText()).isEqualTo("CANCELLED");
        verify(http).delete("https://api.zoom.us/v2/meetings/123456", "zoom_secret_token");
        // a cancelled interview takes no scorecard and frees the slot
        assertThat(call("POST", "/api/interviews/" + id + "/feedback", ann.token(), Map.of("rating", 3, "recommendation", "YES")).getStatus()).isEqualTo(400);
        ok(call("POST", "/api/interviews", t.token(), slot(cand, "ONSITE", at, List.of(ann.empId()))), 201);
    }

    @Test
    void movingAnInterviewAndDeletingTheCandidate() throws Exception {
        Tenant t = tenant();
        Person ann = person(t, "ann");
        long cand = candidate(t);
        long id = ok(call("POST", "/api/interviews", t.token(), slot(cand, "PHONE", inDays(2), List.of(ann.empId()))), 201).get("id").asLong();
        Instant later = inDays(4);
        JsonNode moved = ok(call("PUT", "/api/interviews/" + id + "/reschedule", t.token(), Map.of("startsAt", later.toString())), 200);
        assertThat(moved.get("startsAt").asText()).isEqualTo(later.toString());
        assertThat(call("PUT", "/api/interviews/" + id + "/reschedule", ann.token(), Map.of("startsAt", inDays(5).toString())).getStatus()).isEqualTo(403);
        ok(call("DELETE", "/api/recruitment/candidates/" + cand, t.token(), null), 200);
        assertThat(ok(call("GET", "/api/interviews", t.token(), null), 200)).isEmpty();
    }
}
