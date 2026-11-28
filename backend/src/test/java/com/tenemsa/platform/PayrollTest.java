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

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Phase 12: Indian payroll settings, salary structures, draft and finalised runs, and own-only payslips. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:payroll-test;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PayrollTest {

    private static final String PASSWORD = "Passw0rd!Test";
    private record Tenant(String token, String slug) {}
    private record Person(String token, int empId, long userId) {}

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private MockHttpServletResponse send(RequestBuilder rb) throws Exception { return mvc.perform(rb).andReturn().getResponse(); }

    private Tenant tenant() throws Exception {
        String id = UUID.randomUUID().toString().substring(0, 8);
        MockHttpServletResponse res = send(post("/api/companies/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("companyName", "Pay " + id, "ownerName", "Pay Owner", "email", "pay" + id + "@example.com", "password", PASSWORD))));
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

    private static final Map<String, Object> PAY = Map.of("basic", 40000, "hra", 16000, "special", 24000, "regime", "NEW");

    @Test
    void payrollIsForCompanyManagersOnly() throws Exception {
        Tenant t = tenant();
        Person ann = person(t, "ann", "EMPLOYEE");
        assertThat(call("GET", "/api/payroll/settings", ann.token(), null).getStatus()).isEqualTo(403);
        assertThat(call("GET", "/api/payroll/runs", ann.token(), null).getStatus()).isEqualTo(403);
        assertThat(call("PUT", "/api/payroll/structures/" + ann.empId(), ann.token(), PAY).getStatus()).isEqualTo(403);
        assertThat(ok(call("GET", "/api/payroll/my", ann.token(), null), 200)).isEmpty();
    }

    @Test
    void defaultsFollowIndianRulesAndBadValuesAreRefused() throws Exception {
        Tenant t = tenant();
        JsonNode s = ok(call("GET", "/api/payroll/settings", t.token(), null), 200);
        assertThat(s.get("pfCeiling").asDouble()).isEqualTo(25000.0);
        assertThat(s.get("pfRate").asDouble()).isEqualTo(12.0);
        assertThat(s.get("esiLimit").asDouble()).isEqualTo(21000.0);
        assertThat(call("PUT", "/api/payroll/settings", t.token(), Map.of("pfRate", 99)).getStatus()).isEqualTo(400);
        assertThat(call("PUT", "/api/payroll/settings", t.token(), Map.of("ptMode", "MARS")).getStatus()).isEqualTo(400);
        assertThat(ok(call("PUT", "/api/payroll/settings", t.token(), Map.of("ptMode", "MAHARASHTRA")), 200).get("ptMode").asText()).isEqualTo("MAHARASHTRA");
    }

    @Test
    void aStructureShowsAPreviewAndNeedsValidValues() throws Exception {
        Tenant t = tenant();
        Person ann = person(t, "ann", "EMPLOYEE");
        assertThat(call("PUT", "/api/payroll/structures/" + ann.empId(), t.token(), Map.of("basic", 0)).getStatus()).isEqualTo(400);
        assertThat(call("PUT", "/api/payroll/structures/" + ann.empId(), t.token(), Map.of("basic", 40000, "regime", "WEIRD")).getStatus()).isEqualTo(400);
        assertThat(call("PUT", "/api/payroll/structures/999", t.token(), PAY).getStatus()).isEqualTo(400);
        JsonNode saved = ok(call("PUT", "/api/payroll/structures/" + ann.empId(), t.token(), PAY), 200);
        assertThat(saved.get("preview").get("gross").asDouble()).isEqualTo(80000.0);
        assertThat(saved.get("preview").get("pfEmployee").asDouble()).isEqualTo(3000.0);
        assertThat(call("POST", "/api/payroll/runs", t.token(), Map.of("period", "2026-13")).getStatus()).isEqualTo(400);
    }

    @Test
    void aRunIsDraftThenFinalisedAndEmployeesSeeOnlyTheirOwnPublishedPayslip() throws Exception {
        Tenant t = tenant();
        Person ann = person(t, "ann", "EMPLOYEE"), bob = person(t, "bob", "EMPLOYEE");
        ok(call("PUT", "/api/payroll/structures/" + ann.empId(), t.token(), PAY), 200);
        ok(call("PUT", "/api/payroll/structures/" + bob.empId(), t.token(), PAY), 200);
        String period = YearMonth.now().toString();
        long run = ok(call("POST", "/api/payroll/runs", t.token(), Map.of("period", period)), 201).get("id").asLong();
        assertThat(call("POST", "/api/payroll/runs", t.token(), Map.of("period", period)).getStatus()).isEqualTo(400);

        JsonNode detail = ok(call("GET", "/api/payroll/runs/" + run, t.token(), null), 200);
        assertThat(detail.get("status").asText()).isEqualTo("DRAFT");
        assertThat(detail.get("payslips")).hasSize(2);
        assertThat(ok(call("GET", "/api/payroll/my", ann.token(), null), 200)).isEmpty();

        long annSlip = 0;
        for (JsonNode p : detail.get("payslips")) if (p.get("empId").asInt() == ann.empId()) annSlip = p.get("id").asLong();
        JsonNode after = ok(call("PUT", "/api/payroll/runs/" + run + "/payslips/" + annSlip, t.token(), Map.of("lopDays", 0)), 200);
        for (JsonNode p : after.get("payslips")) if (p.get("id").asLong() == annSlip) { assertThat(p.get("gross").asDouble()).isEqualTo(80000.0); assertThat(p.get("netPay").asDouble()).isEqualTo(77000.0); }
        assertThat(call("PUT", "/api/payroll/runs/" + run + "/payslips/" + annSlip, t.token(), Map.of("lopDays", 99)).getStatus()).isEqualTo(400);
        JsonNode half = ok(call("PUT", "/api/payroll/runs/" + run + "/payslips/" + annSlip, t.token(), Map.of("lopDays", YearMonth.now().lengthOfMonth() / 2.0)), 200);
        for (JsonNode p : half.get("payslips")) if (p.get("id").asLong() == annSlip) assertThat(p.get("gross").asDouble()).isLessThan(80000.0);
        ok(call("PUT", "/api/payroll/runs/" + run + "/payslips/" + annSlip, t.token(), Map.of("lopDays", 0)), 200);

        ok(call("POST", "/api/payroll/runs/" + run + "/finalise", t.token(), null), 200);
        assertThat(call("POST", "/api/payroll/runs/" + run + "/finalise", t.token(), null).getStatus()).isEqualTo(400);
        assertThat(call("PUT", "/api/payroll/runs/" + run + "/payslips/" + annSlip, t.token(), Map.of("lopDays", 1)).getStatus()).isEqualTo(400);
        assertThat(call("DELETE", "/api/payroll/runs/" + run, t.token(), null).getStatus()).isEqualTo(400);

        JsonNode mine = ok(call("GET", "/api/payroll/my", ann.token(), null), 200);
        assertThat(mine).hasSize(1);
        assertThat(mine.get(0).get("netPay").asDouble()).isEqualTo(77000.0);
        assertThat(ok(call("GET", "/api/payroll/my/" + annSlip, ann.token(), null), 200).get("period").asText()).isEqualTo(period);
        assertThat(call("GET", "/api/payroll/my/" + annSlip, bob.token(), null).getStatus()).isEqualTo(403);
    }

    @Test
    void aDraftCanBeDeletedTheRegisterDownloadsAndOtherCompaniesSeeNothing() throws Exception {
        Tenant a = tenant(), b = tenant();
        Person ann = person(a, "ann", "EMPLOYEE");
        ok(call("PUT", "/api/payroll/structures/" + ann.empId(), a.token(), PAY), 200);
        long run = ok(call("POST", "/api/payroll/runs", a.token(), Map.of("period", YearMonth.now().toString())), 201).get("id").asLong();
        MockHttpServletResponse csv = call("GET", "/api/payroll/runs/" + run + "/csv", a.token(), null);
        assertThat(csv.getStatus()).isEqualTo(200);
        assertThat(csv.getContentAsString()).contains("Net pay").contains("Employer cost");
        assertThat(call("GET", "/api/payroll/runs/" + run, b.token(), null).getStatus()).isEqualTo(400);
        assertThat(ok(call("GET", "/api/payroll/runs", b.token(), null), 200)).isEmpty();
        assertThat(call("POST", "/api/payroll/runs", b.token(), Map.of("period", YearMonth.now().toString())).getStatus()).isEqualTo(400);
        ok(call("DELETE", "/api/payroll/runs/" + run, a.token(), null), 200);
        assertThat(ok(call("GET", "/api/payroll/runs", a.token(), null), 200)).isEmpty();
    }
}
