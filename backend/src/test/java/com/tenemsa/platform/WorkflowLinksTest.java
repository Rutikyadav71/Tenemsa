package com.tenemsa.platform;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tenemsa.platform.org.service.ExitService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Release 1.0 workflow links: approved leave shows in attendance, absences can cost pay, leavers are paid to their last day and switched off, hired candidates can be invited. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:workflow-test;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WorkflowLinksTest {

    private static final String PASSWORD = "Passw0rd!Test";
    private record Tenant(String token, String slug) {}
    private record Person(String token, int empId, long userId, String email) {}

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired ExitService exitService;
    @Autowired com.tenemsa.platform.auth.repository.RefreshTokenRepository refreshTokens;

    private MockHttpServletResponse send(RequestBuilder rb) throws Exception { return mvc.perform(rb).andReturn().getResponse(); }

    private Tenant tenant() throws Exception {
        String id = UUID.randomUUID().toString().substring(0, 8);
        MockHttpServletResponse res = send(post("/api/companies/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("companyName", "Flow " + id, "ownerName", "Flow Owner", "email", "flow" + id + "@example.com", "password", PASSWORD))));
        assertThat(res.getStatus()).isEqualTo(201);
        JsonNode b = json.readTree(res.getContentAsString());
        String token = b.get("token").asText();
        return new Tenant(token, b.get("companySlug").asText());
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
        String token = login.get("token").asText();
        long userId = ok(call("GET", "/api/profile/me", token, null), 200).get("userId").asLong();
        return new Person(token, created.get("empId").asInt(), userId, email);
    }

    private static final Map<String, Object> PAY = Map.of("basic", 40000, "hra", 16000, "special", 24000, "regime", "NEW");

    private static LocalDate nextMonday() { LocalDate d = LocalDate.now().plusDays(1); while (d.getDayOfWeek() != DayOfWeek.MONDAY) d = d.plusDays(1); return d; }

    private static int count(String text, String needle) { int n = 0, i = 0; while ((i = text.indexOf(needle, i)) >= 0) { n++; i += needle.length(); } return n; }

    private JsonNode slipOf(JsonNode run, int empId) {
        for (JsonNode p : run.get("payslips")) if (p.get("empId").asInt() == empId) return p;
        return null;
    }

    @Test
    void approvedLeaveShowsInAttendanceAndDisappearsWhenRemoved() throws Exception {
        Tenant t = tenant();
        Person ann = person(t, "ann");
        LocalDate mon = nextMonday(), fri = mon.plusDays(4), sun = mon.plusDays(6);
        long leave = ok(call("POST", "/api/leaves", ann.token(), Map.of("empId", ann.empId(), "startDate", mon.toString(), "endDate", sun.toString(), "reason", "Trip")), 200).get("id").asLong();
        String url = "/api/attendance/employee/" + ann.empId() + "?start=" + mon + "&end=" + sun;
        assertThat(count(call("GET", url, t.token(), null).getContentAsString(), "ON_LEAVE")).isZero();      // pending: nothing yet
        ok(call("PUT", "/api/leaves/" + leave + "/approve", t.token(), Map.of("note", "ok")), 200);
        String after = call("GET", url, t.token(), null).getContentAsString();
        assertThat(count(after, "ON_LEAVE")).as("Monday to Friday only, no weekend").isEqualTo(5);
        assertThat(after).doesNotContain(sun.toString());
        assertThat(fri).isAfter(mon);
        ok(call("DELETE", "/api/leaves/" + leave, t.token(), null), 200);
        assertThat(count(call("GET", url, t.token(), null).getContentAsString(), "ON_LEAVE")).isZero();       // removed with the request
    }

    @Test
    void absencesCostPayOnlyWhenTheCompanyTurnsItOn() throws Exception {
        Tenant t = tenant();
        Person ann = person(t, "ann");
        ok(call("PUT", "/api/payroll/structures/" + ann.empId(), t.token(), PAY), 200);
        YearMonth prev = YearMonth.now().minusMonths(1);
        LocalDate d = prev.atDay(1); while (d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY) d = d.plusDays(1);
        Map<String, Object> mark = new LinkedHashMap<>(); mark.put("empId", ann.empId()); mark.put("date", d.toString()); mark.put("status", "ABSENT");
        ok(call("POST", "/api/attendance/mark", t.token(), mark), 200);

        long off = ok(call("POST", "/api/payroll/runs", t.token(), Map.of("period", prev.toString())), 201).get("id").asLong();
        assertThat(slipOf(ok(call("GET", "/api/payroll/runs/" + off, t.token(), null), 200), ann.empId()).get("lopDays").asDouble()).isZero();
        jdbc.update("DELETE FROM payslips WHERE run_id = ?", off); jdbc.update("DELETE FROM payroll_runs WHERE id = ?", off);

        assertThat(ok(call("PUT", "/api/payroll/settings", t.token(), Map.of("lopForAbsence", true)), 200).get("lopForAbsence").asBoolean()).isTrue();
        long on = ok(call("POST", "/api/payroll/runs", t.token(), Map.of("period", prev.toString())), 201).get("id").asLong();
        assertThat(slipOf(ok(call("GET", "/api/payroll/runs/" + on, t.token(), null), 200), ann.empId()).get("lopDays").asDouble()).isEqualTo(1.0);
    }

    @Test
    void aLeaverIsPaidToTheLastDayThenSwitchedOff() throws Exception {
        Tenant t = tenant();
        Person bob = person(t, "bob"), carl = person(t, "carl");
        ok(call("PUT", "/api/payroll/structures/" + bob.empId(), t.token(), PAY), 200);
        assertThat(call("POST", "/api/org/exits", carl.token(), Map.of("userId", bob.userId(), "lastWorkingDay", LocalDate.now().toString())).getStatus()).isEqualTo(403);
        assertThat(call("POST", "/api/org/exits", t.token(), Map.of("userId", bob.userId(), "lastWorkingDay", "soon")).getStatus()).isEqualTo(400);

        JsonNode list = ok(call("POST", "/api/org/exits", t.token(), Map.of("userId", bob.userId(), "lastWorkingDay", LocalDate.now().toString(), "reason", "Moving cities")), 201);
        assertThat(list).hasSize(1);
        assertThat(list.get(0).get("status").asText()).isEqualTo("ACTIVE");
        assertThat(call("POST", "/api/org/exits", t.token(), Map.of("userId", bob.userId(), "lastWorkingDay", LocalDate.now().toString())).getStatus()).isEqualTo(400); // already planned
        JsonNode checklists = ok(call("GET", "/api/org/checklists", t.token(), null), 200);
        boolean offboarding = false; for (JsonNode c : checklists) if ("OFFBOARDING".equals(c.get("kind").asText()) && c.get("userId").asLong() == bob.userId()) offboarding = true;
        assertThat(offboarding).as("the offboarding checklist starts automatically").isTrue();
        ok(call("GET", "/api/profile/me", bob.token(), null), 200);                                            // still working today

        YearMonth ym = YearMonth.now();
        long run = ok(call("POST", "/api/payroll/runs", t.token(), Map.of("period", ym.toString())), 201).get("id").asLong();
        JsonNode slip = slipOf(ok(call("GET", "/api/payroll/runs/" + run, t.token(), null), 200), bob.empId());
        assertThat(slip.get("lopDays").asDouble()).as("paid up to the last working day").isEqualTo((double) (ym.lengthOfMonth() - LocalDate.now().getDayOfMonth()));

        jdbc.update("UPDATE employee_exits SET last_working_day = ? WHERE user_id = ?", LocalDate.now().minusDays(1), bob.userId());
        exitService.sweep();
        assertThat(send(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", bob.email(), "password", PASSWORD, "workspace", t.slug())))).getStatus()).isNotEqualTo(200);
        assertThat(refreshTokens.findAllByUserIdAndRevokedFalse(bob.userId())).as("no session can be renewed any more").isEmpty();
        assertThat(ok(call("GET", "/api/org/exits", t.token(), null), 200).get(0).get("status").asText()).isEqualTo("COMPLETED");
        assertThat(call("POST", "/api/org/exits", t.token(), Map.of("userId", ok(call("GET", "/api/profile/me", t.token(), null), 200).get("userId").asLong(), "lastWorkingDay", LocalDate.now().toString())).getStatus()).as("the owner can not be offboarded").isEqualTo(400);
    }

    @Test
    void aHiredCandidateCanBeInvitedToJoin() throws Exception {
        Tenant t = tenant();
        long opening = ok(call("POST", "/api/recruitment/openings", t.token(), Map.of("title", "Backend Engineer", "employmentType", "FULL_TIME", "description", "Build and run our Java services.", "status", "OPEN")), 201).get("id").asLong();
        String email = "hire" + UUID.randomUUID().toString().substring(0, 6) + "@example.com";
        long cand = ok(call("POST", "/api/recruitment/candidates", t.token(), Map.of("openingId", opening, "name", "Priya Shah", "email", email, "origin", "REFERRAL")), 201).get("id").asLong();
        assertThat(call("POST", "/api/recruitment/candidates/" + cand + "/invite", t.token(), Map.of("role", "EMPLOYEE")).getStatus()).as("not hired yet").isEqualTo(400);
        for (String stage : new String[]{"SCREEN", "INTERVIEW", "OFFER", "HIRED"}) ok(call("POST", "/api/recruitment/candidates/" + cand + "/stage", t.token(), Map.of("stage", stage)), 200);
        JsonNode res = ok(call("POST", "/api/recruitment/candidates/" + cand + "/invite", t.token(), Map.of("role", "EMPLOYEE")), 200);
        assertThat(res.get("email").asText()).isEqualTo(email);
        JsonNode pending = ok(call("GET", "/api/invitations", t.token(), null), 200);
        assertThat(pending.toString()).contains(email);
    }
}
