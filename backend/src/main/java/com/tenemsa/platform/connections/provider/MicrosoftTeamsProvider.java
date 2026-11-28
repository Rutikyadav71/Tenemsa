package com.tenemsa.platform.connections.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.tenemsa.platform.connections.service.ConnectionException;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;

/** Microsoft Teams, through Outlook: Tenemsa creates an event with a Teams meeting and Outlook invites the guests. */
@Component
public class MicrosoftTeamsProvider extends MicrosoftProvider implements MeetingCapable {

    public MicrosoftTeamsProvider(ConnectorHttp http) { super(http); }

    @Override public String code() { return "microsoft_teams"; }
    @Override public String label() { return "Microsoft Teams"; }
    @Override public String description() { return "Create Teams meetings for interviews and meetings."; }
    @Override public String access() { return "Create and cancel calendar events that Tenemsa schedules. It does not read your other events."; }
    @Override protected String scope() { return "Calendars.ReadWrite"; }

    @Override
    public MeetingLink createMeeting(String token, MeetingRequest r) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("subject", r.title());
        body.put("body", Map.of("contentType", "text", "content", r.description() == null ? "" : r.description()));
        body.put("start", Map.of("dateTime", r.start().toString().replace("Z", ""), "timeZone", "UTC"));
        body.put("end", Map.of("dateTime", r.start().plusSeconds(r.durationMinutes() * 60L).toString().replace("Z", ""), "timeZone", "UTC"));
        List<Map<String, Object>> guests = new ArrayList<>();
        for (String e : r.attendeeEmails()) guests.add(Map.of("emailAddress", Map.of("address", e), "type", "required"));
        body.put("attendees", guests);
        body.put("isOnlineMeeting", true);
        body.put("onlineMeetingProvider", "teamsForBusiness");
        JsonNode n = http.postJson("https://graph.microsoft.com/v1.0/me/events", token, body);
        String url = n.path("onlineMeeting").path("joinUrl").asText("");
        if (url.isBlank()) throw new ConnectionException(502, "Microsoft created the event but gave no Teams link. Teams meetings need a work or school account with Teams.");
        return new MeetingLink(url, n.path("id").asText(""));
    }

    @Override
    public void cancelMeeting(String token, String externalId) {
        http.delete("https://graph.microsoft.com/v1.0/me/events/" + enc(externalId), token);
    }

    /** These apps are only for scheduling meetings: "Ask my apps" must not read the calendar through them. */
    @Override public List<Item> context(String token) { return List.of(); }
    @Override public List<Item> context(String token, QueryHints hints) { return List.of(); }

    @Override
    public List<Item> preview(String token) {
        String url = "https://graph.microsoft.com/v1.0/me/calendarView?startDateTime=" + enc(Instant.now().toString()) + "&endDateTime=" + enc(Instant.now().plusSeconds(14 * 86400L).toString())
                + "&$top=5&$select=" + enc("subject,start,webLink");
        List<Item> out = new ArrayList<>();
        for (JsonNode e : http.get(url, token).path("value")) out.add(new Item(e.path("subject").asText("(no title)"), e.path("start").path("dateTime").asText(""), e.path("webLink").asText("")));
        return out;
    }
}
