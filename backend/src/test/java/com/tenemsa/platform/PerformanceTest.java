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

/** Phase 12: goals and key results, review cycles with hidden-until-shared manager reviews, one-to-ones, peer feedback. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:performance-test;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PerformanceTest {

    private static final String PASSWORD = "Passw0rd!Test";
    private record Tenant(String token, String slug) {}
    private record Person(String token, int empId, long userId) {}

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private MockHttpServletResponse send(RequestBuilder rb) throws Exception { return mvc.perform(rb).andReturn().getResponse(); }

    private Tenant tenant() throws Exception {
        String id = UUID.randomUUID().toString().substring(0, 8);
        MockHttpServletResponse res = send(post("/api/companies/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("companyName", "Perf " + id, "ownerName", "Perf Owner", "email", "perf" + id + "@example.com", "password", PASSWORD))));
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

    private void reportsTo(Tenant t, Person who, Person manager) throws Exception {
        ok(call("PUT", "/api/profile/" + who.userId() + "/work", t.token(), Map.of("jobTitle", "Staff", "reportsToUserId", manager.userId())), 200);
    }

    private static final String P = "/api/performance";

    @Test
    void goalProgressFollowsKeyResultsAndVisibilityIsRespected() throws Exception {
        Tenant t = tenant(); Person lena = person(t, "Lena", "MANAGER"), ana = person(t, "Ana", "EMPLOYEE"), ben = person(t, "Ben", "EMPLOYEE");
        reportsTo(t, ana, lena);
        Map<String, Object> goal = new LinkedHashMap<>();
        goal.put("title", "Ship the new onboarding"); goal.put("visibility", "PRIVATE");
        goal.put("keyResults", List.of(Map.of("title", "Reach 100 signups", "startValue", 0, "targetValue", 100, "unit", "signups"), Map.of("title", "Cut setup time", "startValue", 0, "targetValue", 10)));
        JsonNode g = ok(call("POST", P + "/goals", ana.token(), goal), 201);
        long gid = g.get("id").asLong();
        long kr1 = g.get("keyResults").get(0).get("id").asLong(), kr2 = g.get("keyResults").get(1).get("id").asLong();

        assertThat(ok(call("PUT", P + "/key-results/" + kr1, ana.token(), Map.of("value", 50)), 200).get("progress").asInt()).isEqualTo(25);
        assertThat(ok(call("PUT", P + "/key-results/" + kr2, lena.token(), Map.of("value", 10)), 200).get("progress").asInt()).isEqualTo(75); // manager may update

        // private goal: manager sees it, a colleague does not and cannot change it
        assertThat(call("GET", P + "/goals/" + gid, lena.token(), null).getStatus()).isEqualTo(200);
        assertThat(call("GET", P + "/goals/" + gid, ben.token(), null).getStatus()).isEqualTo(403);
        assertThat(call("PUT", P + "/key-results/" + kr1, ben.token(), Map.of("value", 99)).getStatus()).isEqualTo(403);

        JsonNode after = ok(call("POST", P + "/goals/" + gid + "/checkins", ana.token(), Map.of("status", "AT_RISK", "note", "Waiting on design")), 200);
        assertThat(after.get("status").asText()).isEqualTo("AT_RISK");
        assertThat(after.get("checkins").size()).isEqualTo(1);

        assertThat(ok(call("GET", P + "/goals?scope=team", lena.token(), null), 200).size()).isEqualTo(1);
        assertThat(ok(call("GET", P + "/goals?scope=company", ben.token(), null), 200).size()).isEqualTo(0);
        assertThat(call("POST", P + "/goals", ana.token(), Map.of("title", "x")).getStatus()).isEqualTo(400);
        assertThat(call("POST", P + "/goals", ana.token(), Map.of("title", "A fine goal", "periodLabel", "soon")).getStatus()).isEqualTo(400);
    }

    @Test
    void reviewCycleHidesTheManagerSideUntilShared() throws Exception {
        Tenant t = tenant(); Person lena = person(t, "Lena", "MANAGER"), ana = person(t, "Ana", "EMPLOYEE");
        reportsTo(t, ana, lena);
        long cycle = ok(call("POST", P + "/cycles", t.token(), Map.of("name", "H2 review", "startDate", LocalDate.now().toString(), "endDate", LocalDate.now().plusDays(30).toString())), 201).get("id").asLong();
        assertThat(call("POST", P + "/cycles", ana.token(), Map.of("name", "Nope", "startDate", "2026-01-01", "endDate", "2026-02-01")).getStatus()).isEqualTo(403);
        ok(call("POST", P + "/cycles/" + cycle + "/open", t.token(), null), 200);
        long second = ok(call("POST", P + "/cycles", t.token(), Map.of("name", "Another", "startDate", LocalDate.now().toString(), "endDate", LocalDate.now().plusDays(5).toString())), 201).get("id").asLong();
        assertThat(call("POST", P + "/cycles/" + second + "/open", t.token(), null).getStatus()).isEqualTo(400);

        JsonNode mine = ok(call("GET", P + "/reviews/mine", ana.token(), null), 200);
        assertThat(mine.size()).isEqualTo(1);
        long rid = mine.get(0).get("id").asLong();
        assertThat(call("PUT", P + "/reviews/" + rid + "/self", ana.token(), Map.of("rating", 4, "text", "short", "submit", true)).getStatus()).isEqualTo(400);
        ok(call("PUT", P + "/reviews/" + rid + "/self", ana.token(), Map.of("rating", 4, "text", "I shipped the onboarding flow and mentored Ben.", "submit", true)), 200);

        // only the manager (or an admin) writes the manager side
        assertThat(call("PUT", P + "/reviews/" + rid + "/manager", ana.token(), Map.of("rating", 5, "text", "I am wonderful, truly.", "submit", true)).getStatus()).isEqualTo(403);
        assertThat(ok(call("GET", P + "/reviews/team", lena.token(), null), 200).size()).isEqualTo(1);
        ok(call("PUT", P + "/reviews/" + rid + "/manager", lena.token(), Map.of("rating", 3, "text", "Solid delivery, needs to speak up more.", "submit", true)), 200);

        JsonNode hidden = ok(call("GET", P + "/reviews/mine", ana.token(), null), 200).get(0);
        assertThat(hidden.get("managerRating").isNull()).isTrue();
        assertThat(hidden.get("managerText").isNull()).isTrue();

        ok(call("POST", P + "/reviews/" + rid + "/share", lena.token(), null), 200);
        JsonNode shown = ok(call("GET", P + "/reviews/mine", ana.token(), null), 200).get(0);
        assertThat(shown.get("managerRating").asInt()).isEqualTo(3);

        ok(call("POST", P + "/cycles/" + cycle + "/close", t.token(), null), 200);
        assertThat(call("PUT", P + "/reviews/" + rid + "/manager", lena.token(), Map.of("rating", 4, "text", "Changing my mind later.", "submit", true)).getStatus()).isEqualTo(400);
    }

    @Test
    void oneToOnesAreBetweenManagerAndReportAndPrivate() throws Exception {
        Tenant t = tenant(); Person lena = person(t, "Lena", "MANAGER"), ana = person(t, "Ana", "EMPLOYEE"), ben = person(t, "Ben", "EMPLOYEE");
        reportsTo(t, ana, lena);
        String date = LocalDate.now().plusDays(2).toString();
        assertThat(call("POST", P + "/one-on-ones", ana.token(), Map.of("withEmpId", ben.empId(), "date", date)).getStatus()).isEqualTo(400); // no reporting line
        long id = ok(call("POST", P + "/one-on-ones", ana.token(), Map.of("withEmpId", lena.empId(), "date", date)), 201).get("id").asLong();
        ok(call("POST", P + "/one-on-ones/" + id + "/items", ana.token(), Map.of("kind", "AGENDA", "body", "Talk about the roadmap")), 201);
        ok(call("PUT", P + "/one-on-ones/" + id + "/notes", lena.token(), Map.of("notes", "Ana wants a stretch project.")), 200);

        JsonNode mineAna = ok(call("GET", P + "/one-on-ones", ana.token(), null), 200);
        assertThat(mineAna.size()).isEqualTo(1);
        assertThat(mineAna.get(0).get("with").asText()).isEqualTo("Lena");
        assertThat(mineAna.get(0).get("items").size()).isEqualTo(1);
        assertThat(ok(call("GET", P + "/one-on-ones", ben.token(), null), 200).size()).isEqualTo(0);
        assertThat(call("PUT", P + "/one-on-ones/" + id + "/notes", ben.token(), Map.of("notes", "snoop")).getStatus()).isEqualTo(403);
    }

    @Test
    void peerFeedbackHidesAnonymousAuthors() throws Exception {
        Tenant t = tenant(); Person ana = person(t, "Ana", "EMPLOYEE"), ben = person(t, "Ben", "EMPLOYEE");
        assertThat(call("POST", P + "/peer-feedback", ana.token(), Map.of("toEmpId", ana.empId(), "kind", "PRAISE", "message", "I am great")).getStatus()).isEqualTo(400);
        assertThat(call("POST", P + "/peer-feedback", ana.token(), Map.of("toEmpId", ben.empId(), "kind", "PRAISE", "message", "Thanks for covering my on-call", "anonymous", true)).getStatus()).isEqualTo(201);
        assertThat(call("POST", P + "/peer-feedback", ana.token(), Map.of("toEmpId", ben.empId(), "kind", "SUGGESTION", "message", "Share the notes earlier")).getStatus()).isEqualTo(201);
        JsonNode got = ok(call("GET", P + "/peer-feedback/received", ben.token(), null), 200);
        assertThat(got.size()).isEqualTo(2);
        assertThat(got.get(1).get("from").asText()).isEqualTo("Someone");
        assertThat(got.get(0).get("from").asText()).isEqualTo("Ana");
        assertThat(ok(call("GET", P + "/peer-feedback/given", ana.token(), null), 200).size()).isEqualTo(2);
        assertThat(ok(call("GET", P + "/peer-feedback/received", ana.token(), null), 200).size()).isEqualTo(0);
    }
}
