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

/**
 * Profiles: what a person can change about themselves, what only HR and the owner can change, who can see the
 * private details, and that one company can never see another's people.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:profile-test;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProfileTest {

    private static final String PASSWORD = "Passw0rd!Test";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    record Tenant(String token, String slug) {}
    record Person(String token, int empId, long userId) {}

    private MockHttpServletResponse send(RequestBuilder rb) throws Exception { return mvc.perform(rb).andReturn().getResponse(); }

    private Tenant newTenant(String label) throws Exception {
        String id = UUID.randomUUID().toString().substring(0, 8);
        MockHttpServletResponse res = send(post("/api/companies/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("companyName", label + " " + id, "ownerName", label + " Owner",
                        "email", label.toLowerCase() + id + "@example.com", "password", PASSWORD))));
        assertThat(res.getStatus()).isEqualTo(201);
        JsonNode b = json.readTree(res.getContentAsString());
        return new Tenant(b.get("token").asText(), b.get("companySlug").asText());
    }

    private MockHttpServletResponse call(String method, String url, String token, Object body) throws Exception {
        var rb = switch (method) {
            case "POST" -> post(url);
            case "PUT" -> put(url);
            case "PATCH" -> org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(url);
            case "DELETE" -> delete(url);
            default -> get(url);
        };
        rb.header("Authorization", "Bearer " + token);
        if (body != null) rb.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        return send(rb);
    }

    private JsonNode ok(MockHttpServletResponse res, int expected) throws Exception {
        assertThat(res.getStatus()).as(res.getContentAsString()).isEqualTo(expected);
        String body = res.getContentAsString();
        return body.isEmpty() ? null : json.readTree(body);
    }

    private Person person(Tenant owner, String label, String role) throws Exception {
        String email = label + owner.slug() + "@example.com";
        Map<String, Object> emp = new LinkedHashMap<>();
        emp.put("name", label); emp.put("email", email); emp.put("password", PASSWORD); emp.put("role", role);
        JsonNode created = ok(call("POST", "/api/employees", owner.token(), emp), 200);
        JsonNode login = ok(send(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", PASSWORD, "workspace", owner.slug())))), 200);
        String token = login.get("token").asText();
        long userId = ok(call("GET", "/api/profile/me", token, null), 200).get("userId").asLong();
        return new Person(token, created.get("empId").asInt(), userId);
    }

    private JsonNode me(String token) throws Exception { return ok(call("GET", "/api/profile/me", token, null), 200); }
    private JsonNode patch(String token, Map<String, Object> body) throws Exception { return ok(call("PATCH", "/api/profile/me", token, body), 200); }
    private void rejected(String token, Map<String, Object> body, String messagePart) throws Exception {
        MockHttpServletResponse res = call("PATCH", "/api/profile/me", token, body);
        assertThat(res.getStatus()).as(res.getContentAsString()).isEqualTo(400);
        assertThat(res.getContentAsString()).contains(messagePart);
    }

    @Test
    void aNewProfileIsEmptyAndGrowsAsFieldsAreFilled() throws Exception {
        Tenant t = newTenant("Grow");
        JsonNode before = me(t.token());
        assertThat(before.get("self").asBoolean()).isTrue();
        assertThat(before.get("completeness").get("percent").asInt()).isZero();
        assertThat(before.get("completeness").get("missing")).hasSize(10);

        JsonNode after = patch(t.token(), Map.of("headline", "Builds things", "bio", "Hello there", "skills", List.of("Java", "React", "SQL"),
                "city", "Pune", "workMode", "hybrid", "linkedinUrl", "linkedin.com/in/someone"));
        assertThat(after.at("/about/headline").asText()).isEqualTo("Builds things");
        assertThat(after.at("/about/skills")).hasSize(3);
        assertThat(after.at("/about/linkedinUrl").asText()).isEqualTo("https://linkedin.com/in/someone");
        assertThat(after.at("/contact/workMode").asText()).isEqualTo("HYBRID");
        // headline 10 + bio 15 + skills 10 + link 5 + city 10 + work mode 5
        assertThat(after.at("/completeness/percent").asInt()).isEqualTo(55);
    }

    @Test
    void badValuesAreRefusedWithAClearMessage() throws Exception {
        Tenant t = newTenant("Bad");
        rejected(t.token(), Map.of("phone", "call me"), "phone number");
        rejected(t.token(), Map.of("linkedinUrl", "https://example.com/me"), "linkedin.com");
        rejected(t.token(), Map.of("websiteUrl", "http://insecure.example.com"), "https");
        rejected(t.token(), Map.of("timezone", "Mars/Olympus"), "Time zone");
        rejected(t.token(), Map.of("dateOfBirth", LocalDate.now().minusYears(5).toString()), "Date of birth");
        rejected(t.token(), Map.of("workMode", "SOMETIMES"), "Work mode");
        rejected(t.token(), Map.of("bio", "x".repeat(601)), "600");
        rejected(t.token(), Map.of("skills", List.of("a", "b", "c", "d", "e", "f", "g", "h", "i", "j", "k", "l", "m", "n", "o", "p")), "15 skills");
        rejected(t.token(), Map.of("skills", List.of("a,b")), "comma");
        rejected(t.token(), Map.of("emergencyPhone", "+91 98765 43210"), "emergency contact's name");
        rejected(t.token(), Map.of("name", " "), "Name");
        // nothing was saved by the refused requests
        assertThat(me(t.token()).at("/contact/workMode").isNull()).isTrue();
    }

    @Test
    void anEmptyStringClearsAFieldAndAMissingFieldStaysAsItWas() throws Exception {
        Tenant t = newTenant("Clear");
        patch(t.token(), Map.of("headline", "Temporary", "city", "Delhi"));
        JsonNode next = patch(t.token(), Map.of("headline", ""));
        assertThat(next.at("/about/headline").isNull()).isTrue();
        assertThat(next.at("/contact/city").asText()).isEqualTo("Delhi");
    }

    @Test
    void privateDetailsAreForThePersonTheOwnerAndHrOnly() throws Exception {
        Tenant t = newTenant("Priv");
        Person ana = person(t, "Ana", "EMPLOYEE");
        Person ben = person(t, "Ben", "EMPLOYEE");
        Person hr = person(t, "Hana", "HR");
        patch(ana.token(), Map.of("dateOfBirth", "1996-03-14", "personalPhone", "+91 90000 11111", "gender", "female",
                "emergencyName", "Mother", "emergencyPhone", "+91 98888 22222", "city", "Mumbai"));

        JsonNode mine = ok(call("GET", "/api/profile/" + ana.userId(), ana.token(), null), 200);
        assertThat(mine.at("/personal/personalPhone").asText()).isEqualTo("+91 90000 11111");
        assertThat(mine.at("/emergency/name").asText()).isEqualTo("Mother");

        JsonNode seenByColleague = ok(call("GET", "/api/profile/" + ana.userId(), ben.token(), null), 200);
        assertThat(seenByColleague.get("canSeePrivate").asBoolean()).isFalse();
        assertThat(seenByColleague.get("personal").isNull()).isTrue();
        assertThat(seenByColleague.get("emergency").isNull()).isTrue();
        assertThat(seenByColleague.get("birthday").isNull()).isTrue();
        assertThat(seenByColleague.at("/contact/city").asText()).isEqualTo("Mumbai");
        assertThat(seenByColleague.get("completeness").isNull()).isTrue();

        assertThat(ok(call("GET", "/api/profile/" + ana.userId(), hr.token(), null), 200).at("/emergency/phone").asText()).isEqualTo("+91 98888 22222");
        assertThat(ok(call("GET", "/api/profile/" + ana.userId(), t.token(), null), 200).at("/personal/gender").asText()).isEqualTo("FEMALE");

        // once she chooses to show her birthday, colleagues see the day and month, never the year
        patch(ana.token(), Map.of("showBirthday", true));
        JsonNode now = ok(call("GET", "/api/profile/" + ana.userId(), ben.token(), null), 200);
        assertThat(now.get("birthday").asText()).isEqualTo("03-14");
        assertThat(now.get("personal").isNull()).isTrue();
    }

    @Test
    void workDetailsCanOnlyBeSetByThoseAllowedToUpdateUsers() throws Exception {
        Tenant t = newTenant("Work");
        Person ana = person(t, "Ana", "EMPLOYEE");
        Person lead = person(t, "Lena", "MANAGER");

        // the person cannot set them, not even by sneaking them into their own update
        MockHttpServletResponse own = call("PUT", "/api/profile/" + ana.userId() + "/work", ana.token(), Map.of("jobTitle", "CEO"));
        assertThat(own.getStatus()).isEqualTo(403);
        patch(ana.token(), Map.of("jobTitle", "CEO", "city", "Goa"));
        assertThat(me(ana.token()).at("/work/jobTitle").isNull()).isTrue();

        Map<String, Object> work = new LinkedHashMap<>();
        work.put("jobTitle", "Backend developer"); work.put("employmentType", "full_time");
        work.put("dateOfJoining", "2023-04-01"); work.put("reportsToUserId", lead.userId());
        JsonNode set = ok(call("PUT", "/api/profile/" + ana.userId() + "/work", t.token(), work), 200);
        assertThat(set.at("/work/employmentType").asText()).isEqualTo("FULL_TIME");
        assertThat(set.at("/work/reportsTo/name").asText()).isEqualTo("Lena");

        work.put("reportsToUserId", ana.userId());
        assertThat(call("PUT", "/api/profile/" + ana.userId() + "/work", t.token(), work).getStatus()).isEqualTo(400);

        // and it shows on her own profile
        assertThat(me(ana.token()).at("/work/jobTitle").asText()).isEqualTo("Backend developer");
    }

    @Test
    void oneCompanyCannotSeeAnotherCompaniesPeople() throws Exception {
        Tenant a = newTenant("Alpha");
        Tenant b = newTenant("Beta");
        Person inB = person(b, "Zed", "EMPLOYEE");
        assertThat(call("GET", "/api/profile/" + inB.userId(), a.token(), null).getStatus()).isEqualTo(404);
        assertThat(call("PUT", "/api/profile/" + inB.userId() + "/work", a.token(), Map.of("jobTitle", "Hijacked")).getStatus()).isEqualTo(404);
        patch(inB.token(), Map.of("headline", "Quietly in Beta", "skills", List.of("Rustacean")));
        JsonNode found = ok(call("GET", "/api/profile/directory?q=rustacean", a.token(), null), 200);
        assertThat(found.get("total").asLong()).isZero();
    }

    @Test
    void theDirectoryFindsPeopleBySkillAndCelebrationsRespectPrivacy() throws Exception {
        Tenant t = newTenant("Dir");
        Person ana = person(t, "Ana", "EMPLOYEE");
        Person ben = person(t, "Ben", "EMPLOYEE");
        LocalDate soon = LocalDate.now().plusDays(3);
        patch(ana.token(), Map.of("skills", List.of("Kubernetes"), "dateOfBirth", LocalDate.of(1995, soon.getMonthValue(), soon.getDayOfMonth()).toString()));
        Map<String, Object> work = new LinkedHashMap<>();
        work.put("jobTitle", "Platform engineer"); work.put("dateOfJoining", soon.minusYears(2).toString());
        ok(call("PUT", "/api/profile/" + ana.userId() + "/work", t.token(), work), 200);

        JsonNode bySkill = ok(call("GET", "/api/profile/directory?q=kubernetes", ben.token(), null), 200);
        assertThat(bySkill.get("total").asLong()).isEqualTo(1);
        assertThat(bySkill.at("/items/0/name").asText()).isEqualTo("Ana");
        assertThat(bySkill.at("/items/0/jobTitle").asText()).isEqualTo("Platform engineer");

        // her birthday is hidden until she chooses to show it; the work anniversary is public
        JsonNode first = ok(call("GET", "/api/profile/celebrations?days=10", ben.token(), null), 200);
        assertThat(first).hasSize(1);
        assertThat(first.get(0).get("type").asText()).isEqualTo("ANNIVERSARY");
        assertThat(first.get(0).get("years").asInt()).isEqualTo(2);

        patch(ana.token(), Map.of("showBirthday", true));
        JsonNode second = ok(call("GET", "/api/profile/celebrations?days=10", ben.token(), null), 200);
        assertThat(second).hasSize(2);
    }

    @Test
    void removingAPersonRemovesTheirProfile() throws Exception {
        Tenant t = newTenant("Gone");
        Person ana = person(t, "Ana", "EMPLOYEE");
        Person lead = person(t, "Lena", "MANAGER");
        patch(ana.token(), Map.of("headline", "About to leave"));
        Map<String, Object> work = new LinkedHashMap<>();
        work.put("reportsToUserId", ana.userId());
        ok(call("PUT", "/api/profile/" + lead.userId() + "/work", t.token(), work), 200);

        assertThat(call("DELETE", "/api/employees/" + ana.empId(), t.token(), null).getStatus()).isIn(200, 204);
        assertThat(call("GET", "/api/profile/" + ana.userId(), t.token(), null).getStatus()).isEqualTo(404);
        // the manager who reported to her is left with nobody set
        assertThat(me(lead.token()).at("/work/reportsTo").isNull()).isTrue();
    }
}
