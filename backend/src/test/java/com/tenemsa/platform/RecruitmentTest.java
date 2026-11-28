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

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Phase 12: job openings, candidates, stage rules and interview feedback. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:recruitment-test;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RecruitmentTest {

    private static final String PASSWORD = "Passw0rd!Test";
    private record Tenant(String token, String slug) {}
    private record Person(String token, int empId, long userId) {}

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private MockHttpServletResponse send(RequestBuilder rb) throws Exception { return mvc.perform(rb).andReturn().getResponse(); }

    private Tenant tenant() throws Exception {
        String id = UUID.randomUUID().toString().substring(0, 8);
        MockHttpServletResponse res = send(post("/api/companies/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("companyName", "Hire " + id, "ownerName", "Hire Owner", "email", "hire" + id + "@example.com", "password", PASSWORD))));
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

    private Person person(Tenant t, String label, String role) throws Exception {
        String email = label + t.slug() + "@example.com";
        Map<String, Object> emp = new LinkedHashMap<>();
        emp.put("name", label); emp.put("email", email); emp.put("password", PASSWORD); emp.put("role", role);
        JsonNode created = ok(call("POST", "/api/employees", t.token(), emp), 200);
        JsonNode login = ok(send(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", PASSWORD, "workspace", t.slug())))), 200);
        String token = login.get("token").asText();
        long userId = ok(call("GET", "/api/profile/me", token, null), 200).get("userId").asLong();
        return new Person(token, created.get("empId").asInt(), userId);
    }

    private long opening(Tenant t, String status) throws Exception {
        return ok(call("POST", "/api/recruitment/openings", t.token(), Map.of("title", "Backend Engineer", "employmentType", "FULL_TIME", "description", "Build and run our Java services.", "status", status)), 201).get("id").asLong();
    }

    private long candidate(Tenant t, long opening, String email) throws Exception {
        return ok(call("POST", "/api/recruitment/candidates", t.token(), Map.of("openingId", opening, "name", "Priya Shah", "email", email, "origin", "REFERRAL")), 201).get("id").asLong();
    }

    @Test
    void onlyAdminsAndHrCanUseRecruitment() throws Exception {
        Tenant t = tenant();
        Person ann = person(t, "ann", "EMPLOYEE");
        assertThat(call("GET", "/api/recruitment/openings", ann.token(), null).getStatus()).isEqualTo(403);
        assertThat(call("POST", "/api/recruitment/openings", ann.token(), Map.of("title", "x")).getStatus()).isEqualTo(403);
        assertThat(ok(call("GET", "/api/recruitment/openings", t.token(), null), 200)).isEmpty();
    }

    @Test
    void candidatesNeedAnOpenOpeningAndNoDuplicates() throws Exception {
        Tenant t = tenant();
        long draft = opening(t, "DRAFT");
        assertThat(call("POST", "/api/recruitment/candidates", t.token(), Map.of("openingId", draft, "name", "Priya Shah", "email", "priya@example.com")).getStatus()).isEqualTo(400);
        long open = opening(t, "OPEN");
        candidate(t, open, "priya@example.com");
        assertThat(call("POST", "/api/recruitment/candidates", t.token(), Map.of("openingId", open, "name", "Priya S", "email", "PRIYA@example.com")).getStatus()).isEqualTo(400);
        assertThat(call("POST", "/api/recruitment/candidates", t.token(), Map.of("openingId", open, "name", "Bad", "email", "not-an-email")).getStatus()).isEqualTo(400);
        JsonNode list = ok(call("GET", "/api/recruitment/openings", t.token(), null), 200);
        assertThat(list.get(1).get("candidates").asInt() + list.get(0).get("candidates").asInt()).isEqualTo(1);
        assertThat(ok(call("GET", "/api/recruitment/summary", t.token(), null), 200).get("activeCandidates").asInt()).isEqualTo(1);
    }

    @Test
    void stageRulesAndInterviewFeedback() throws Exception {
        Tenant t = tenant();
        long open = opening(t, "OPEN");
        long c = candidate(t, open, "priya@example.com");
        assertThat(call("POST", "/api/recruitment/candidates/" + c + "/stage", t.token(), Map.of("stage", "HIRED")).getStatus()).isEqualTo(400);
        assertThat(call("POST", "/api/recruitment/candidates/" + c + "/stage", t.token(), Map.of("stage", "REJECTED")).getStatus()).isEqualTo(400);
        ok(call("POST", "/api/recruitment/candidates/" + c + "/stage", t.token(), Map.of("stage", "INTERVIEW")), 200);
        ok(call("POST", "/api/recruitment/candidates/" + c + "/notes", t.token(), Map.of("kind", "INTERVIEW", "score", 4, "body", "Strong on design.")), 201);
        ok(call("POST", "/api/recruitment/candidates/" + c + "/notes", t.token(), Map.of("kind", "INTERVIEW", "score", 5, "body", "Great communicator.")), 201);
        assertThat(call("POST", "/api/recruitment/candidates/" + c + "/notes", t.token(), Map.of("kind", "NOTE", "score", 3, "body", "Scores belong to interviews.")).getStatus()).isEqualTo(400);
        assertThat(call("POST", "/api/recruitment/candidates/" + c + "/notes", t.token(), Map.of("kind", "INTERVIEW", "score", 9, "body", "Too high.")).getStatus()).isEqualTo(400);
        JsonNode d = ok(call("GET", "/api/recruitment/candidates/" + c, t.token(), null), 200);
        assertThat(d.get("history")).hasSize(2);
        assertThat(d.get("averageScore").asDouble()).isEqualTo(4.5);
        ok(call("POST", "/api/recruitment/candidates/" + c + "/stage", t.token(), Map.of("stage", "OFFER")), 200);
        assertThat(ok(call("POST", "/api/recruitment/candidates/" + c + "/stage", t.token(), Map.of("stage", "HIRED")), 200).get("stage").asText()).isEqualTo("HIRED");
        assertThat(call("POST", "/api/recruitment/candidates/" + c + "/stage", t.token(), Map.of("stage", "APPLIED")).getStatus()).isEqualTo(400);
    }

    @Test
    void rejectionNeedsAReasonAndCanBeUndoneAndDataStaysInsideTheCompany() throws Exception {
        Tenant a = tenant(), b = tenant();
        long open = opening(a, "OPEN");
        long c = candidate(a, open, "priya@example.com");
        ok(call("POST", "/api/recruitment/candidates/" + c + "/stage", a.token(), Map.of("stage", "REJECTED", "reason", "Not enough experience")), 200);
        assertThat(ok(call("GET", "/api/recruitment/candidates/" + c, a.token(), null), 200).get("rejectReason").asText()).contains("experience");
        ok(call("POST", "/api/recruitment/candidates/" + c + "/stage", a.token(), Map.of("stage", "APPLIED")), 200);
        assertThat(call("GET", "/api/recruitment/candidates/" + c, b.token(), null).getStatus()).isEqualTo(400);
        assertThat(call("GET", "/api/recruitment/openings/" + open + "/candidates", b.token(), null).getStatus()).isEqualTo(400);
        ok(call("DELETE", "/api/recruitment/candidates/" + c, a.token(), null), 200);
        ok(call("DELETE", "/api/recruitment/openings/" + open, a.token(), null), 200);
        assertThat(ok(call("GET", "/api/recruitment/openings", a.token(), null), 200)).isEmpty();
    }
}
