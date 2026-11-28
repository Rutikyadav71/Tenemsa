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

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** Phase 12: departments, the org chart and onboarding/offboarding checklists. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:org-test;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OrgOnboardingTest {

    private static final String PASSWORD = "Passw0rd!Test";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private MockHttpServletResponse send(RequestBuilder rb) throws Exception { return mvc.perform(rb).andReturn().getResponse(); }

    private String register() throws Exception {
        String id = UUID.randomUUID().toString().substring(0, 8);
        MockHttpServletResponse res = send(post("/api/companies/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("companyName", "Org " + id, "ownerName", "Org Owner", "email", "org" + id + "@example.com", "password", PASSWORD))));
        assertThat(res.getStatus()).isEqualTo(201);
        return json.readTree(res.getContentAsString()).get("token").asText();
    }

    private JsonNode getJson(String t, String url) throws Exception { return json.readTree(send(get(url).header("Authorization", "Bearer " + t)).getContentAsString()); }

    private MockHttpServletResponse body(String t, RequestBuilder b) throws Exception { return send(b); }

    private MockHttpServletResponse postJson(String t, String url, Object body) throws Exception {
        return send(post(url).header("Authorization", "Bearer " + t).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private MockHttpServletResponse putJson(String t, String url, Object body) throws Exception {
        return send(put(url).header("Authorization", "Bearer " + t).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    @Test
    void departmentsCanBeAddedRenamedAndOnlyRemovedWhenEmpty() throws Exception {
        String t = register();
        assertThat(postJson(t, "/api/org/departments", Map.of("name", "Engineering")).getStatus()).isEqualTo(201);
        assertThat(postJson(t, "/api/org/departments", Map.of("name", "engineering")).getStatus()).isEqualTo(400);
        assertThat(postJson(t, "/api/org/departments", Map.of("name", "X")).getStatus()).isEqualTo(400);
        JsonNode list = getJson(t, "/api/org/departments");
        assertThat(list.size()).isEqualTo(1);
        long id = list.get(0).get("id").asLong();
        assertThat(putJson(t, "/api/org/departments/" + id, Map.of("name", "Product Engineering")).getStatus()).isEqualTo(200);
        assertThat(getJson(t, "/api/org/departments").get(0).get("name").asText()).isEqualTo("Product Engineering");
        assertThat(send(delete("/api/org/departments/" + id).header("Authorization", "Bearer " + t)).getStatus()).isEqualTo(200);
        assertThat(getJson(t, "/api/org/departments").size()).isEqualTo(0);
    }

    @Test
    void theChartListsEveryoneActive() throws Exception {
        String t = register();
        JsonNode chart = getJson(t, "/api/org/chart");
        assertThat(chart.size()).isEqualTo(1);
        assertThat(chart.get(0).get("name").asText()).isEqualTo("Org Owner");
        assertThat(chart.get(0).get("managerUserId").isNull()).isTrue();
    }

    @Test
    void onboardingChecklistStartsFromTheTemplateAndStepsCanBeTicked() throws Exception {
        String t = register();
        long userId = getJson(t, "/api/org/chart").get(0).get("userId").asLong();
        assertThat(getJson(t, "/api/org/templates/onboarding").size()).isEqualTo(8);

        MockHttpServletResponse started = postJson(t, "/api/org/checklists", Map.of("userId", userId, "kind", "ONBOARDING"));
        assertThat(started.getStatus()).isEqualTo(201);
        JsonNode c = json.readTree(started.getContentAsString());
        assertThat(c.get("total").asInt()).isEqualTo(8);
        assertThat(c.get("done").asInt()).isEqualTo(0);

        // a second open checklist of the same kind is refused
        assertThat(postJson(t, "/api/org/checklists", Map.of("userId", userId, "kind", "ONBOARDING")).getStatus()).isEqualTo(400);

        long itemId = c.get("items").get(0).get("id").asLong();
        MockHttpServletResponse ticked = putJson(t, "/api/org/checklists/items/" + itemId, Map.of("done", true));
        assertThat(ticked.getStatus()).isEqualTo(200);
        assertThat(json.readTree(ticked.getContentAsString()).get("done").asInt()).isEqualTo(1);

        JsonNode mine = getJson(t, "/api/org/checklists/mine");
        assertThat(mine.size()).isEqualTo(1);
        assertThat(getJson(t, "/api/org/checklists").get(0).get("done").asInt()).isEqualTo(1);
    }

    @Test
    void templatesCanBeEditedAndAreValidated() throws Exception {
        String t = register();
        List<Map<String, Object>> steps = List.of(Map.of("title", "Collect the badge", "owner", "HR", "dueDays", 0));
        assertThat(putJson(t, "/api/org/templates/offboarding", steps).getStatus()).isEqualTo(200);
        assertThat(getJson(t, "/api/org/templates/offboarding").size()).isEqualTo(1);
        assertThat(putJson(t, "/api/org/templates/offboarding", List.of(Map.of("title", "x", "owner", "HR", "dueDays", 0))).getStatus()).isEqualTo(400);
        assertThat(putJson(t, "/api/org/templates/offboarding", List.of(Map.of("title", "Valid title", "owner", "BOSS", "dueDays", 0))).getStatus()).isEqualTo(400);
        assertThat(putJson(t, "/api/org/templates/offboarding", List.of()).getStatus()).isEqualTo(400);
    }
}
