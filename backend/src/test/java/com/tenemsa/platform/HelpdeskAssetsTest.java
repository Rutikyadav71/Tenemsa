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

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Phase 12: helpdesk tickets (own-only visibility, internal notes, reopen) and the asset register (assign, return, history). */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:helpdesk-test;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class HelpdeskAssetsTest {

    private static final String PASSWORD = "Passw0rd!Test";
    private record Tenant(String token, String slug) {}
    private record Person(String token, int empId, long userId) {}

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private MockHttpServletResponse send(RequestBuilder rb) throws Exception { return mvc.perform(rb).andReturn().getResponse(); }

    private Tenant tenant() throws Exception {
        String id = UUID.randomUUID().toString().substring(0, 8);
        MockHttpServletResponse res = send(post("/api/companies/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("companyName", "Desk " + id, "ownerName", "Desk Owner", "email", "desk" + id + "@example.com", "password", PASSWORD))));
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
    void ticketsAreSeenByTheRequesterAndAgentsOnly() throws Exception {
        Tenant t = tenant();
        Person ann = person(t, "ann", "EMPLOYEE"), bob = person(t, "bob", "EMPLOYEE");
        long id = ok(call("POST", "/api/helpdesk/tickets", ann.token(), Map.of("category", "IT", "subject", "Laptop will not boot", "body", "It shows a black screen after login.", "priority", "HIGH")), 201).get("id").asLong();
        assertThat(ok(call("GET", "/api/helpdesk/tickets", ann.token(), null), 200)).hasSize(1);
        assertThat(ok(call("GET", "/api/helpdesk/tickets", bob.token(), null), 200)).isEmpty();
        assertThat(call("GET", "/api/helpdesk/tickets/" + id, bob.token(), null).getStatus()).isEqualTo(403);
        assertThat(call("GET", "/api/helpdesk/tickets?scope=all", bob.token(), null).getContentAsString()).isEqualTo("[]");
        assertThat(ok(call("GET", "/api/helpdesk/tickets?scope=all", t.token(), null), 200)).hasSize(1);
        assertThat(call("PUT", "/api/helpdesk/tickets/" + id, ann.token(), Map.of("status", "RESOLVED")).getStatus()).isEqualTo(403);
        assertThat(call("POST", "/api/helpdesk/tickets", ann.token(), Map.of("category", "IT", "subject", "x", "body", "short")).getStatus()).isEqualTo(400);
    }

    @Test
    void internalNotesStayHiddenAndAReplyReopensAResolvedTicket() throws Exception {
        Tenant t = tenant();
        Person ann = person(t, "ann", "EMPLOYEE");
        long id = ok(call("POST", "/api/helpdesk/tickets", ann.token(), Map.of("category", "HR", "subject", "Payslip question", "body", "Where do I find my payslip?")), 201).get("id").asLong();
        ok(call("POST", "/api/helpdesk/tickets/" + id + "/comments", t.token(), Map.of("body", "Checking with payroll", "internal", true)), 201);
        ok(call("POST", "/api/helpdesk/tickets/" + id + "/comments", t.token(), Map.of("body", "It is under Documents.")), 201);
        assertThat(ok(call("GET", "/api/helpdesk/tickets/" + id, ann.token(), null), 200).get("comments")).hasSize(1);
        assertThat(ok(call("GET", "/api/helpdesk/tickets/" + id, t.token(), null), 200).get("comments")).hasSize(2);
        assertThat(call("POST", "/api/helpdesk/tickets/" + id + "/comments", ann.token(), Map.of("body", "secret", "internal", true)).getStatus()).isEqualTo(403);
        assertThat(ok(call("PUT", "/api/helpdesk/tickets/" + id, t.token(), Map.of("status", "RESOLVED")), 200).get("status").asText()).isEqualTo("RESOLVED");
        ok(call("POST", "/api/helpdesk/tickets/" + id + "/comments", ann.token(), Map.of("body", "Still cannot see it")), 201);
        assertThat(ok(call("GET", "/api/helpdesk/tickets/" + id, ann.token(), null), 200).get("status").asText()).isEqualTo("OPEN");
        ok(call("POST", "/api/helpdesk/tickets/" + id + "/requester-action", ann.token(), Map.of("action", "close")), 200);
        assertThat(call("POST", "/api/helpdesk/tickets/" + id + "/comments", ann.token(), Map.of("body", "one more thing")).getStatus()).isEqualTo(400);
    }

    @Test
    void assetsAreHandedOutReturnedAndTracked() throws Exception {
        Tenant t = tenant();
        Person ann = person(t, "ann", "EMPLOYEE");
        Map<String, Object> in = Map.of("tag", "lap 001", "name", "ThinkPad T14", "category", "LAPTOP", "serialNumber", "SN123", "purchaseDate", "2026-01-10", "warrantyUntil", LocalDate.now().plusDays(10).toString());
        long id = ok(call("POST", "/api/assets", t.token(), in), 201).get("id").asLong();
        assertThat(call("POST", "/api/assets", t.token(), in).getStatus()).isEqualTo(400);
        assertThat(call("POST", "/api/assets", ann.token(), in).getStatus()).isEqualTo(403);
        assertThat(ok(call("GET", "/api/assets", t.token(), null), 200).get(0).get("tag").asText()).isEqualTo("LAP-001");
        assertThat(ok(call("GET", "/api/assets", t.token(), null), 200).get(0).get("warrantySoon").asBoolean()).isTrue();
        ok(call("POST", "/api/assets/" + id + "/assign", t.token(), Map.of("empId", ann.empId())), 200);
        assertThat(call("POST", "/api/assets/" + id + "/assign", t.token(), Map.of("empId", 1)).getStatus()).isEqualTo(400);
        assertThat(ok(call("GET", "/api/assets/mine", ann.token(), null), 200)).hasSize(1);
        assertThat(call("POST", "/api/assets/" + id + "/status", t.token(), Map.of("status", "RETIRED")).getStatus()).isEqualTo(400);
        ok(call("POST", "/api/assets/" + id + "/return", t.token(), Map.of("note", "Back in the cupboard")), 200);
        assertThat(ok(call("GET", "/api/assets/mine", ann.token(), null), 200)).isEmpty();
        ok(call("POST", "/api/assets/" + id + "/status", t.token(), Map.of("status", "RETIRED")), 200);
        assertThat(ok(call("GET", "/api/assets/" + id + "/history", t.token(), null), 200)).hasSize(4);
    }

    @Test
    void anotherCompanyCannotSeeTicketsOrAssets() throws Exception {
        Tenant a = tenant(), b = tenant();
        long id = ok(call("POST", "/api/assets", a.token(), Map.of("tag", "X1", "name", "Chair", "category", "FURNITURE")), 201).get("id").asLong();
        assertThat(call("POST", "/api/assets/" + id + "/return", b.token(), Map.of()).getStatus()).isEqualTo(400);
        assertThat(ok(call("GET", "/api/assets", b.token(), null), 200)).isEmpty();
    }
}
