package com.tenemsa.platform.connections.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.tenemsa.platform.connections.service.ConnectionException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Zoom (OAuth, authorization code with PKCE). Tenemsa creates the meeting on the connected Zoom account. Zoom does not
 * email guests for API-created meetings, so Tenemsa sends the join link itself. The meeting scopes are set on the Zoom app.
 */
@Component
public class ZoomProvider implements ConnectorProvider, MeetingCapable {

    @Value("${connections.zoom.client-id:}") private String clientId;
    @Value("${connections.zoom.client-secret:}") private String clientSecret;
    private final ConnectorHttp http;

    public ZoomProvider(ConnectorHttp http) { this.http = http; }

    @Override public String code() { return "zoom"; }
    @Override public String label() { return "Zoom"; }
    @Override public String description() { return "Create Zoom meetings for interviews and meetings."; }
    @Override public String access() { return "Create and cancel meetings that Tenemsa schedules on your Zoom account."; }
    @Override public boolean configured() { return !clientId.isBlank() && !clientSecret.isBlank(); }

    @Override
    public String authorizeUrl(String redirectUri, String state, String pkceChallenge) {
        return "https://zoom.us/oauth/authorize?response_type=code&client_id=" + enc(clientId) + "&redirect_uri=" + enc(redirectUri)
                + "&code_challenge=" + enc(pkceChallenge) + "&code_challenge_method=S256&state=" + enc(state);
    }

    @Override
    public Tokens exchange(String code, String redirectUri, String pkceVerifier) {
        JsonNode n = http.postFormBasic("https://zoom.us/oauth/token", Map.of("grant_type", "authorization_code", "code", code,
                "redirect_uri", redirectUri, "code_verifier", pkceVerifier), clientId, clientSecret);
        return parse(n, null);
    }

    @Override
    public Tokens refresh(String refreshToken) {
        JsonNode n = http.postFormBasic("https://zoom.us/oauth/token", Map.of("grant_type", "refresh_token", "refresh_token", refreshToken), clientId, clientSecret);
        return parse(n, refreshToken);
    }

    private Tokens parse(JsonNode n, String keepRefresh) {
        String access = n.path("access_token").asText("");
        if (access.isBlank()) throw new ConnectionException(400, "Zoom did not accept the sign-in. Please try again.");
        // Zoom rotates refresh tokens: keep the newest.
        String refresh = n.path("refresh_token").asText(keepRefresh == null ? "" : keepRefresh);
        return new Tokens(access, refresh.isBlank() ? null : refresh, n.path("expires_in").asLong(3600), n.path("scope").asText(""));
    }

    @Override
    public String accountLabel(String token) { return http.get("https://api.zoom.us/v2/users/me", token).path("email").asText("Zoom account"); }

    @Override
    public List<Item> preview(String token) {
        List<Item> out = new ArrayList<>();
        for (JsonNode m : http.get("https://api.zoom.us/v2/users/me/meetings?type=upcoming&page_size=8", token).path("meetings")) {
            out.add(new Item(m.path("topic").asText("(no topic)"), m.path("start_time").asText(""), m.path("join_url").asText("")));
        }
        return out;
    }

    @Override
    public MeetingLink createMeeting(String token, MeetingRequest r) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("topic", r.title());
        body.put("type", 2);
        body.put("start_time", r.start().toString().replaceAll("\\.\\d+Z$", "Z"));
        body.put("duration", r.durationMinutes());
        body.put("timezone", "UTC");
        if (r.description() != null) body.put("agenda", r.description());
        body.put("settings", Map.of("join_before_host", false, "waiting_room", true));
        JsonNode n = http.postJson("https://api.zoom.us/v2/users/me/meetings", token, body);
        String url = n.path("join_url").asText("");
        if (url.isBlank()) throw new ConnectionException(502, "Zoom created the meeting but gave no join link. Try again.");
        return new MeetingLink(url, n.path("id").asText(""));
    }

    @Override
    public void cancelMeeting(String token, String externalId) { http.delete("https://api.zoom.us/v2/meetings/" + enc(externalId), token); }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
}
