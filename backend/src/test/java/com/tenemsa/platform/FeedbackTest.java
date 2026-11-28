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

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Phase 12: feedback goes to the platform inbox (database), is validated, rate limited and private to its sender. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:feedback-test;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FeedbackTest {

    private static final String PASSWORD = "Passw0rd!Test";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private MockHttpServletResponse send(RequestBuilder rb) throws Exception { return mvc.perform(rb).andReturn().getResponse(); }

    private String register() throws Exception {
        String id = UUID.randomUUID().toString().substring(0, 8);
        MockHttpServletResponse res = send(post("/api/companies/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("companyName", "Fb " + id, "ownerName", "Fb Owner", "email", "fb" + id + "@example.com", "password", PASSWORD))));
        assertThat(res.getStatus()).isEqualTo(201);
        return json.readTree(res.getContentAsString()).get("token").asText();
    }

    private MockHttpServletResponse give(String token, Map<String, Object> body) throws Exception {
        return send(post("/api/feedback").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private Map<String, Object> good() {
        return new java.util.HashMap<>(Map.of("rating", 4, "category", "IDEA", "area", "LEAVE",
                "message", "Please add a holiday calendar to leave.", "wantedFeatures", "Holiday calendar", "pagePath", "/admin/leaves"));
    }

    @Test
    void feedbackRequiresASignIn() throws Exception {
        assertThat(send(post("/api/feedback").contentType(MediaType.APPLICATION_JSON).content("{}")).getStatus()).isIn(401, 403);
        assertThat(send(get("/api/feedback/mine")).getStatus()).isIn(401, 403);
    }

    @Test
    void validFeedbackIsStoredAndListedForItsSenderOnly() throws Exception {
        String a = register(), b = register();
        assertThat(give(a, good()).getStatus()).isEqualTo(201);
        JsonNode mineA = json.readTree(send(get("/api/feedback/mine").header("Authorization", "Bearer " + a)).getContentAsString());
        assertThat(mineA.size()).isEqualTo(1);
        assertThat(mineA.get(0).get("status").asText()).isEqualTo("NEW");
        assertThat(mineA.get(0).get("rating").asInt()).isEqualTo(4);
        assertThat(json.readTree(send(get("/api/feedback/mine").header("Authorization", "Bearer " + b)).getContentAsString()).size()).isEqualTo(0);
    }

    @Test
    void badRatingCategoryAndShortMessageAreRefusedWithAClearReason() throws Exception {
        String t = register();
        Map<String, Object> b = good(); b.put("rating", 6);
        assertThat(give(t, b).getStatus()).isEqualTo(400);
        b = good(); b.put("category", "SPAM");
        assertThat(give(t, b).getStatus()).isEqualTo(400);
        b = good(); b.put("message", "short");
        MockHttpServletResponse r = give(t, b);
        assertThat(r.getStatus()).isEqualTo(400);
        assertThat(r.getContentAsString()).contains("10 characters");
    }

    @Test
    void sendingTooManyInAnHourIsStopped() throws Exception {
        String t = register();
        for (int i = 0; i < 5; i++) assertThat(give(t, good()).getStatus()).isEqualTo(201);
        assertThat(give(t, good()).getStatus()).isEqualTo(400);
    }

    @Test
    void queryStringsAreNotKeptWithThePagePath() throws Exception {
        String t = register();
        Map<String, Object> b = good(); b.put("pagePath", "/admin/leaves?token=secret");
        assertThat(give(t, b).getStatus()).isEqualTo(201);
        // Stored without the path at all; the inbox never sees a query string.
        assertThat(json.readTree(send(get("/api/feedback/mine").header("Authorization", "Bearer " + t)).getContentAsString()).toString()).doesNotContain("secret");
    }
}
