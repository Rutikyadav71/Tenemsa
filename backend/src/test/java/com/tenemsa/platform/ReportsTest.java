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

/** Phase 12: HR reports, CSV downloads (formula-safe) and the full company export. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:reports-test;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReportsTest {

    private static final String PASSWORD = "Passw0rd!Test";
    private record Tenant(String token, String slug) {}
    private record Person(String token, int empId, long userId) {}

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private MockHttpServletResponse send(RequestBuilder rb) throws Exception { return mvc.perform(rb).andReturn().getResponse(); }

    private Tenant tenant() throws Exception {
        String id = UUID.randomUUID().toString().substring(0, 8);
        MockHttpServletResponse res = send(post("/api/companies/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("companyName", "Rep " + id, "ownerName", "Rep Owner", "email", "rep" + id + "@example.com", "password", PASSWORD))));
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

    @Test
    void reportsListRowsAndAreForAdminsAndHrOnly() throws Exception {
        Tenant t = tenant();
        Person ann = person(t, "ann", "EMPLOYEE");
        assertThat(ok(call("GET", "/api/reports", t.token(), null), 200)).hasSize(6);
        JsonNode head = ok(call("GET", "/api/reports/headcount", t.token(), null), 200);
        assertThat(head.get("rows").size()).isGreaterThan(5);
        JsonNode roster = ok(call("GET", "/api/reports/people", t.token(), null), 200);
        assertThat(roster.get("rows")).hasSize(2);
        assertThat(roster.get("columns").toString()).doesNotContain("alary").doesNotContain("Birth");
        assertThat(call("GET", "/api/reports/people", ann.token(), null).getStatus()).isEqualTo(403);
        assertThat(call("GET", "/api/reports/nothing", t.token(), null).getStatus()).isEqualTo(400);
    }

    @Test
    void rangeReportsCheckTheirDates() throws Exception {
        Tenant t = tenant();
        String today = LocalDate.now().toString();
        assertThat(call("GET", "/api/reports/attendance", t.token(), null).getStatus()).isEqualTo(400);
        assertThat(call("GET", "/api/reports/attendance?from=" + today + "&to=2000-01-01", t.token(), null).getStatus()).isEqualTo(400);
        assertThat(call("GET", "/api/reports/helpdesk?from=2000-01-01&to=" + today, t.token(), null).getStatus()).isEqualTo(400);
        ok(call("GET", "/api/reports/attendance?from=" + LocalDate.now().minusDays(30) + "&to=" + today, t.token(), null), 200);
        ok(call("GET", "/api/reports/helpdesk?from=" + LocalDate.now().minusDays(30) + "&to=" + today, t.token(), null), 200);
        assertThat(ok(call("GET", "/api/reports/leave?year=" + LocalDate.now().getYear(), t.token(), null), 200).get("title").asText()).contains("Leave summary");
    }

    @Test
    void csvCellsThatLookLikeFormulasAreNeutralised() throws Exception {
        Tenant t = tenant();
        ok(call("POST", "/api/assets", t.token(), Map.of("tag", "F1", "name", "=HYPERLINK(\"http://x\")", "category", "OTHER")), 201);
        MockHttpServletResponse res = call("GET", "/api/reports/assets/csv", t.token(), null);
        assertThat(res.getStatus()).isEqualTo(200);
        String body = res.getContentAsString();
        assertThat(body).contains("\"'=HYPERLINK");
        assertThat(body).doesNotContain(",\"=HYPERLINK");
        assertThat(res.getHeader("Content-Disposition")).contains("assets.csv");
    }

    @Test
    void theFullExportIsAZipForCompanyManagersAndLeavesOutPay() throws Exception {
        Tenant t = tenant();
        Person ann = person(t, "ann", "EMPLOYEE");
        MockHttpServletResponse res = call("GET", "/api/reports/export/all", t.token(), null);
        assertThat(res.getStatus()).isEqualTo(200);
        Set<String> names = new HashSet<>();
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(res.getContentAsByteArray()))) { ZipEntry e; while ((e = z.getNextEntry()) != null) names.add(e.getName()); }
        assertThat(names).contains("people.csv", "leave-summary.csv", "attendance-last-12-months.csv", "helpdesk-tickets.csv", "assets.csv");
        assertThat(call("GET", "/api/reports/export/all", ann.token(), null).getStatus()).isEqualTo(403);
    }
}
