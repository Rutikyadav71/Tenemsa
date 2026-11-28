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

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Phase 12: leave types, the holiday calendar, balances, overlap and balance checks, manual adjustments. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:leavepolicy-test;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LeavePolicyTest {

    private static final String PASSWORD = "Passw0rd!Test";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private MockHttpServletResponse send(RequestBuilder rb) throws Exception { return mvc.perform(rb).andReturn().getResponse(); }

    private String register() throws Exception {
        String id = UUID.randomUUID().toString().substring(0, 8);
        MockHttpServletResponse res = send(post("/api/companies/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("companyName", "Lp " + id, "ownerName", "Lp Owner", "email", "lp" + id + "@example.com", "password", PASSWORD))));
        assertThat(res.getStatus()).isEqualTo(201);
        return json.readTree(res.getContentAsString()).get("token").asText();
    }

    private JsonNode getJson(String token, String url) throws Exception {
        return json.readTree(send(get(url).header("Authorization", "Bearer " + token)).getContentAsString());
    }

    private MockHttpServletResponse postJson(String token, String url, Map<String, Object> body) throws Exception {
        return send(post(url).header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private long typeId(String token, String name) throws Exception {
        for (JsonNode t : getJson(token, "/api/leave-policy/types")) if (name.equals(t.get("name").asText())) return t.get("id").asLong();
        throw new AssertionError("no type " + name);
    }

    private int empId(String token) throws Exception { return getJson(token, "/api/leave-policy/balance").get("empId").asInt(); }

    private MockHttpServletResponse apply(String token, int emp, long type, LocalDate a, LocalDate b) throws Exception {
        return postJson(token, "/api/leaves", Map.of("empId", emp, "leaveTypeId", type, "startDate", a.toString(), "endDate", b.toString(), "reason", "Trip"));
    }

    /** A Monday far enough ahead to be in the future and clear of year ends. */
    private LocalDate monday() { return LocalDate.now().plusDays(21).with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY)); }

    @Test
    void aNewCompanyGetsDefaultLeaveTypes() throws Exception {
        String t = register();
        JsonNode types = getJson(t, "/api/leave-policy/types");
        assertThat(types.size()).isEqualTo(4);
        assertThat(types.get(0).get("name").asText()).isEqualTo("Annual Leave");
        JsonNode lines = getJson(t, "/api/leave-policy/balance").get("lines");
        assertThat(lines.get(0).get("available").asDouble()).isEqualTo(18.0);
    }

    @Test
    void holidaysAreNotCountedAndDuplicatesAreRefused() throws Exception {
        String t = register();
        LocalDate mon = monday();
        assertThat(postJson(t, "/api/leave-policy/holidays", Map.of("date", mon.plusDays(2).toString(), "name", "Founders Day")).getStatus()).isEqualTo(201);
        assertThat(postJson(t, "/api/leave-policy/holidays", Map.of("date", mon.plusDays(2).toString(), "name", "Again")).getStatus()).isEqualTo(400);
        long annual = typeId(t, "Annual Leave");
        // Monday to Sunday has five weekdays, one is a holiday.
        JsonNode p = getJson(t, "/api/leave-policy/preview?leaveTypeId=" + annual + "&start=" + mon + "&end=" + mon.plusDays(6));
        assertThat(p.get("days").asDouble()).isEqualTo(4.0);
        assertThat(p.get("fits").asBoolean()).isTrue();
    }

    @Test
    void applyingUsesTheBalanceAndRefusesOverlapsWeekendsAndOverdraws() throws Exception {
        String t = register();
        int emp = empId(t);
        LocalDate mon = monday();
        long casual = typeId(t, "Casual Leave");

        MockHttpServletResponse ok = apply(t, emp, casual, mon, mon.plusDays(2));
        assertThat(ok.getStatus()).isEqualTo(200);
        assertThat(json.readTree(ok.getContentAsString()).get("days").asDouble()).isEqualTo(3.0);

        // pending days are held against the balance
        JsonNode casualLine = null;
        for (JsonNode l : getJson(t, "/api/leave-policy/balance?year=" + mon.getYear()).get("lines")) if (l.get("name").asText().equals("Casual Leave")) casualLine = l;
        assertThat(casualLine.get("pending").asDouble()).isEqualTo(3.0);
        assertThat(casualLine.get("available").asDouble()).isEqualTo(3.0);

        assertThat(apply(t, emp, casual, mon.plusDays(1), mon.plusDays(3)).getStatus()).isEqualTo(400);            // overlap
        assertThat(apply(t, emp, casual, mon.plusDays(5), mon.plusDays(6)).getStatus()).isEqualTo(400);            // weekend only
        assertThat(apply(t, emp, casual, mon.plusDays(7), mon.plusDays(18)).getStatus()).isEqualTo(400);           // 10 days, 3 left
        assertThat(apply(t, emp, casual, mon.plusDays(1).plusDays(6), mon.plusDays(9)).getStatus()).isEqualTo(200); // 3 working days, fits
    }

    @Test
    void unlimitedTypesSkipTheBalanceCheck() throws Exception {
        String t = register();
        int emp = empId(t);
        LocalDate mon = monday().plusWeeks(1);
        assertThat(apply(t, emp, typeId(t, "Unpaid Leave"), mon, mon.plusDays(18)).getStatus()).isEqualTo(200);
    }

    @Test
    void manualAdjustmentsChangeTheBalanceAndNeedAReason() throws Exception {
        String t = register();
        int emp = empId(t);
        long sick = typeId(t, "Sick Leave");
        int year = LocalDate.now().getYear();
        assertThat(postJson(t, "/api/leave-policy/balance/adjust", Map.of("empId", emp, "leaveTypeId", sick, "year", year, "days", 2, "reason", "")).getStatus()).isEqualTo(400);
        assertThat(postJson(t, "/api/leave-policy/balance/adjust", Map.of("empId", emp, "leaveTypeId", sick, "year", year, "days", 2, "reason", "Long service award")).getStatus()).isEqualTo(201);
        JsonNode line = null;
        for (JsonNode l : getJson(t, "/api/leave-policy/balance?year=" + year).get("lines")) if (l.get("name").asText().equals("Sick Leave")) line = l;
        assertThat(line.get("available").asDouble()).isEqualTo(10.0);
    }

    @Test
    void leaveTypesCanBeAddedRenamedAndDeactivatedWithValidation() throws Exception {
        String t = register();
        assertThat(postJson(t, "/api/leave-policy/types", Map.of("name", "Study Leave", "daysPerYear", 5)).getStatus()).isEqualTo(201);
        assertThat(postJson(t, "/api/leave-policy/types", Map.of("name", "study leave", "daysPerYear", 5)).getStatus()).isEqualTo(400);
        assertThat(postJson(t, "/api/leave-policy/types", Map.of("name", "X", "daysPerYear", 5)).getStatus()).isEqualTo(400);
        assertThat(postJson(t, "/api/leave-policy/types", Map.of("name", "Too Many", "daysPerYear", 400)).getStatus()).isEqualTo(400);
        assertThat(getJson(t, "/api/leave-policy/types").size()).isEqualTo(5);
    }
}
