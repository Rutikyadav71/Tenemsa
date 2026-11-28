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

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Round 5, stage 14b: project member roles (lead, member, viewer) and members-only projects. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:project-roles-test;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProjectRolesTest {

    private static final String PASSWORD = "Passw0rd!Test";
    private record Tenant(String token, String slug) {}
    private record Person(String token, int empId) {}

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private MockHttpServletResponse send(RequestBuilder rb) throws Exception { return mvc.perform(rb).andReturn().getResponse(); }

    private Tenant tenant() throws Exception {
        String id = UUID.randomUUID().toString().substring(0, 8);
        MockHttpServletResponse res = send(post("/api/companies/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("companyName", "Roles " + id, "ownerName", "Roles Owner", "email", "roles" + id + "@example.com", "password", PASSWORD))));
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

    private int createIssue(String token, long project, String title) throws Exception {
        return call("POST", "/api/projects/" + project + "/issues", token, Map.of("title", title)).getStatus();
    }

    @Test
    void membersOnlyProjectsAndRoles() throws Exception {
        Tenant t = tenant();
        Person ann = person(t, "ann"), bob = person(t, "bob"), cy = person(t, "cy");
        long project = ok(call("POST", "/api/projects", t.token(), Map.of("key", "RLS", "name", "Roles project")), 201).get("id").asLong();

        // by default the whole company sees it, as before
        assertThat(ok(call("GET", "/api/projects", cy.token(), null), 200)).hasSize(1);
        assertThat(createIssue(cy.token(), project, "Open to all")).isEqualTo(201);

        // members only: outsiders cannot see it at all, the owner still can
        assertThat(call("PUT", "/api/projects/" + project + "/access", cy.token(), Map.of("membersOnly", true)).getStatus()).isEqualTo(403);
        ok(call("PUT", "/api/projects/" + project + "/access", t.token(), Map.of("membersOnly", true)), 200);
        assertThat(ok(call("GET", "/api/projects", cy.token(), null), 200)).isEmpty();
        assertThat(call("GET", "/api/projects/" + project, cy.token(), null).getStatus()).isEqualTo(404);
        assertThat(call("GET", "/api/projects/" + project + "/issues", cy.token(), null).getStatus()).isEqualTo(404);
        assertThat(createIssue(cy.token(), project, "Sneaky")).isEqualTo(404);
        assertThat(ok(call("GET", "/api/projects", t.token(), null), 200)).hasSize(1);

        // roles: a member can work, a viewer can only read
        ok(call("PUT", "/api/projects/" + project + "/members", t.token(), Map.of("empId", ann.empId(), "role", "member")), 200);
        ok(call("PUT", "/api/projects/" + project + "/members", t.token(), Map.of("empId", bob.empId(), "role", "VIEWER")), 200);
        assertThat(ok(call("GET", "/api/projects", ann.token(), null), 200)).hasSize(1);
        assertThat(createIssue(ann.token(), project, "Ann's work")).isEqualTo(201);
        assertThat(call("GET", "/api/projects/" + project + "/issues", bob.token(), null).getStatus()).isEqualTo(200);
        assertThat(createIssue(bob.token(), project, "Bob tries")).isEqualTo(403);
        assertThat(ok(call("GET", "/api/projects/" + project + "/members", bob.token(), null), 200).get("myRole").asText()).isEqualTo("VIEWER");

        // a plain member cannot change who is in the project; a lead can
        assertThat(call("PUT", "/api/projects/" + project + "/members", ann.token(), Map.of("empId", cy.empId(), "role", "MEMBER")).getStatus()).isEqualTo(403);
        ok(call("PUT", "/api/projects/" + project + "/members", t.token(), Map.of("empId", ann.empId(), "role", "LEAD")), 200);
        JsonNode m = ok(call("PUT", "/api/projects/" + project + "/members", ann.token(), Map.of("empId", cy.empId(), "role", "MEMBER")), 200);
        assertThat(m.get("members")).hasSize(3);
        assertThat(createIssue(cy.token(), project, "Cy now works here")).isEqualTo(201);
        assertThat(call("PUT", "/api/projects/" + project + "/members", ann.token(), Map.of("empId", cy.empId(), "role", "BOSS")).getStatus()).isEqualTo(400);

        // removing someone hides the project from them again; opening it up restores company-wide access
        ok(call("DELETE", "/api/projects/" + project + "/members/" + cy.empId(), ann.token(), null), 200);
        assertThat(call("GET", "/api/projects/" + project, cy.token(), null).getStatus()).isEqualTo(404);
        ok(call("PUT", "/api/projects/" + project + "/access", ann.token(), Map.of("membersOnly", false)), 200);
        assertThat(call("GET", "/api/projects/" + project, cy.token(), null).getStatus()).isEqualTo(200);
        // a viewer stays a viewer even when the project is open
        assertThat(createIssue(bob.token(), project, "Still read only")).isEqualTo(403);
    }
}
