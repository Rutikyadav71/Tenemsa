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
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Phase 12: time logging rules, the weekly timesheet, summary and CSV export, workload and roadmap. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:timetrack-test;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TimeTrackingTest {

    private static final String PASSWORD = "Passw0rd!Test";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private MockHttpServletResponse send(RequestBuilder rb) throws Exception { return mvc.perform(rb).andReturn().getResponse(); }

    private String register() throws Exception {
        String id = UUID.randomUUID().toString().substring(0, 8);
        MockHttpServletResponse res = send(post("/api/companies/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("companyName", "Tt " + id, "ownerName", "Tt Owner", "email", "tt" + id + "@example.com", "password", PASSWORD))));
        assertThat(res.getStatus()).isEqualTo(201);
        return json.readTree(res.getContentAsString()).get("token").asText();
    }

    private MockHttpServletResponse postJson(String t, String url, Object body) throws Exception {
        return send(post(url).header("Authorization", "Bearer " + t).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private MockHttpServletResponse getRaw(String t, String url) throws Exception { return send(get(url).header("Authorization", "Bearer " + t)); }
    private JsonNode getJson(String t, String url) throws Exception { return json.readTree(getRaw(t, url).getContentAsString()); }

    private long project(String t) throws Exception {
        String key = "T" + UUID.randomUUID().toString().replaceAll("[^A-Z]", "X").substring(0, 3).toUpperCase();
        return json.readTree(postJson(t, "/api/projects", Map.of("key", key, "name", "Time project")).getContentAsString()).get("id").asLong();
    }

    private long issue(String t, long pid) throws Exception {
        MockHttpServletResponse r = postJson(t, "/api/projects/" + pid + "/issues", Map.of("title", "Build the thing", "type", "TASK", "priority", "MEDIUM"));
        assertThat(r.getStatus()).isEqualTo(201);
        return json.readTree(r.getContentAsString()).get("id").asLong();
    }

    @Test
    void loggingTimeAppearsInTheWeekAndSummary() throws Exception {
        String t = register(); long pid = project(t); long iid = issue(t, pid);
        String today = LocalDate.now().toString();
        MockHttpServletResponse ok = postJson(t, "/api/time/entries", Map.of("issueId", iid, "date", today, "minutes", 90, "note", "Pairing"));
        assertThat(ok.getStatus()).isEqualTo(201);
        assertThat(postJson(t, "/api/time/entries", Map.of("projectId", pid, "date", today, "minutes", 30)).getStatus()).isEqualTo(201);

        JsonNode week = getJson(t, "/api/time/week?start=" + today);
        assertThat(week.size()).isEqualTo(2);
        assertThat(week.get(0).get("issueKey").asText()).contains("-1");

        JsonNode sum = getJson(t, "/api/time/summary?from=" + LocalDate.now().minusDays(7) + "&to=" + today);
        assertThat(sum.get("totalMinutes").asInt()).isEqualTo(120);
        assertThat(sum.get("byProject").get(0).get("minutes").asInt()).isEqualTo(120);
    }

    @Test
    void invalidTimeIsRefusedWithAClearReason() throws Exception {
        String t = register(); long pid = project(t);
        LocalDate today = LocalDate.now();
        assertThat(postJson(t, "/api/time/entries", Map.of("projectId", pid, "date", today.plusDays(1).toString(), "minutes", 60)).getStatus()).isEqualTo(400);   // future
        assertThat(postJson(t, "/api/time/entries", Map.of("projectId", pid, "date", today.minusDays(90).toString(), "minutes", 60)).getStatus()).isEqualTo(400); // too old
        assertThat(postJson(t, "/api/time/entries", Map.of("projectId", pid, "date", today.toString(), "minutes", 0)).getStatus()).isEqualTo(400);
        assertThat(postJson(t, "/api/time/entries", Map.of("date", today.toString(), "minutes", 60)).getStatus()).isEqualTo(400);                                // no target
        assertThat(postJson(t, "/api/time/entries", Map.of("projectId", pid, "date", today.toString(), "minutes", 1000)).getStatus()).isEqualTo(201);
        assertThat(postJson(t, "/api/time/entries", Map.of("projectId", pid, "date", today.toString(), "minutes", 500)).getStatus()).isEqualTo(400);              // over 24h in a day
    }

    @Test
    void entriesCanBeDeletedAndOtherCompaniesCannotUseThem() throws Exception {
        String a = register(), b = register(); long pa = project(a);
        String today = LocalDate.now().toString();
        // company B cannot log against company A's project
        assertThat(postJson(b, "/api/time/entries", Map.of("projectId", pa, "date", today, "minutes", 30)).getStatus()).isEqualTo(400);
        assertThat(postJson(a, "/api/time/entries", Map.of("projectId", pa, "date", today, "minutes", 30)).getStatus()).isEqualTo(201);
        long id = getJson(a, "/api/time/week?start=" + today).get(0).get("id").asLong();
        assertThat(send(delete("/api/time/entries/" + id).header("Authorization", "Bearer " + b)).getStatus()).isEqualTo(400);
        assertThat(send(delete("/api/time/entries/" + id).header("Authorization", "Bearer " + a)).getStatus()).isEqualTo(200);
        assertThat(getJson(a, "/api/time/week?start=" + today).size()).isEqualTo(0);
    }

    @Test
    void csvExportNeutralisesFormulasAndWorkloadAndRoadmapRespond() throws Exception {
        String t = register(); long pid = project(t); issue(t, pid);
        String today = LocalDate.now().toString();
        assertThat(postJson(t, "/api/time/entries", Map.of("projectId", pid, "date", today, "minutes", 60, "note", "=HYPERLINK(\"x\")")).getStatus()).isEqualTo(201);
        MockHttpServletResponse csv = getRaw(t, "/api/time/export?from=" + LocalDate.now().minusDays(1) + "&to=" + today);
        assertThat(csv.getStatus()).isEqualTo(200);
        assertThat(csv.getContentAsString()).contains("\"'=HYPERLINK").contains("1.00");
        assertThat(getJson(t, "/api/time/workload").get("openTotal").asInt()).isEqualTo(1);
        assertThat(getJson(t, "/api/time/roadmap").size()).isEqualTo(1);
    }
}
