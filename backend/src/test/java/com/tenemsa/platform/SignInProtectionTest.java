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

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Phase 12: with the human check, emailed codes and lockout switched ON (the test profile turns them off for the
 * older tests), anonymous requests must be stopped before they reach any account or create anything.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:signin-protection-test;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.two-factor.enabled=true",
        "app.captcha.enabled=true",
        "app.login-lockout.enabled=true"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SignInProtectionTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private MockHttpServletResponse send(org.springframework.test.web.servlet.RequestBuilder rb) throws Exception {
        return mvc.perform(rb).andReturn().getResponse();
    }

    @Test
    void captchaEndpointIssuesAnImagePuzzleWithoutTheAnswer() throws Exception {
        MockHttpServletResponse res = send(get("/api/auth/captcha"));
        assertThat(res.getStatus()).isEqualTo(200);
        assertThat(res.getHeader("Cache-Control")).contains("no-store");
        JsonNode n = json.readTree(res.getContentAsString());
        assertThat(n.get("enabled").asBoolean()).isTrue();
        assertThat(n.get("id").asText()).isNotBlank();
        assertThat(n.get("image").asText()).startsWith("data:image/png;base64,");
        assertThat(res.getContentAsString()).doesNotContain("answer");
    }

    @Test
    void signInWithoutTheHumanCheckIsRefusedBeforeThePasswordIsLookedAt() throws Exception {
        MockHttpServletResponse res = send(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", "nobody@example.com", "password", "Passw0rd!Test"))));
        assertThat(res.getStatus()).isEqualTo(400);
        assertThat(res.getContentAsString()).contains("humanCheck");
    }

    @Test
    void aWrongPuzzleAnswerIsRefusedAndThePuzzleCannotBeReused() throws Exception {
        String id = json.readTree(send(get("/api/auth/captcha")).getContentAsString()).get("id").asText();
        Map<String, Object> body = Map.of("email", "nobody@example.com", "password", "Passw0rd!Test",
                "captcha", Map.of("id", id, "answer", "ZZZZZ"));
        assertThat(send(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))).getStatus()).isEqualTo(400);
        MockHttpServletResponse again = send(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
        assertThat(again.getStatus()).isEqualTo(400);
        assertThat(again.getContentAsString()).contains("humanCheck");
    }

    @Test
    void creatingACompanyNeedsTheHumanCheckAndTheEmailedCode() throws Exception {
        Map<String, Object> body = Map.of("companyName", "Bot Co", "ownerName", "Bot", "email", "bot@example.com", "password", "Passw0rd!Test");
        // The one-step endpoint is closed while emailed codes are on.
        assertThat(send(post("/api/companies/register").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))).getStatus()).isEqualTo(400);
        // The first step of the two-step flow needs a solved puzzle.
        MockHttpServletResponse start = send(post("/api/companies/register/start").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
        assertThat(start.getStatus()).isEqualTo(400);
        assertThat(start.getContentAsString()).contains("humanCheck");
    }

    @Test
    void companyBrandAndProfileNeedASignIn_butTheWorkspaceFinderIsPublic() throws Exception {
        assertThat(send(get("/api/companies/brand")).getStatus()).isIn(401, 403);
        assertThat(send(get("/api/companies/me/profile")).getStatus()).isIn(401, 403);
        MockHttpServletResponse search = send(get("/api/companies/search").param("q", "zzzz-not-a-company"));
        assertThat(search.getStatus()).isEqualTo(200);
        assertThat(json.readTree(search.getContentAsString()).isArray()).isTrue();
    }

    @Test
    void securityHeadersAreSentOnEveryResponse() throws Exception {
        MockHttpServletResponse res = send(get("/api/auth/captcha"));
        assertThat(res.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(res.getHeader("Content-Security-Policy")).contains("frame-ancestors 'none'");
        assertThat(res.getHeader("Referrer-Policy")).isNotBlank();
    }
}
