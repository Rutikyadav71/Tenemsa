package com.tenemsa.platform.connections.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.tenemsa.platform.connections.service.ConnectionException;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;

/** Google Meet, through Google Calendar: Tenemsa creates a calendar event with a Meet link and Google invites the guests. */
@Component
public class GoogleMeetProvider extends GoogleProvider implements MeetingCapable {

    public GoogleMeetProvider(ConnectorHttp http) { super(http); }

    @Override public String code() { return "google_meet"; }
    @Override public String label() { return "Google Meet"; }
    @Override public String description() { return "Create Meet links for interviews and meetings."; }
    @Override public String access() { return "Create and cancel calendar events that Tenemsa schedules. It does not read your other events."; }
    @Override protected String scope() { return "https://www.googleapis.com/auth/calendar.events"; }

    @Override
    public MeetingLink createMeeting(String token, MeetingRequest r) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("summary", r.title());
        if (r.description() != null) body.put("description", r.description());
        body.put("start", Map.of("dateTime", r.start().toString(), "timeZone", "UTC"));
        body.put("end", Map.of("dateTime", r.start().plusSeconds(r.durationMinutes() * 60L).toString(), "timeZone", "UTC"));
        List<Map<String, String>> guests = new ArrayList<>();
        for (String e : r.attendeeEmails()) guests.add(Map.of("email", e));
        body.put("attendees", guests);
        body.put("conferenceData", Map.of("createRequest", Map.of("requestId", UUID.randomUUID().toString(), "conferenceSolutionKey", Map.of("type", "hangoutsMeet"))));
        JsonNode n = http.postJson("https://www.googleapis.com/calendar/v3/calendars/primary/events?conferenceDataVersion=1&sendUpdates=all", token, body);
        String url = n.path("hangoutLink").asText("");
        if (url.isBlank()) throw new ConnectionException(502, "Google created the event but gave no Meet link. Try again.");
        return new MeetingLink(url, n.path("id").asText(""));
    }

    @Override
    public void cancelMeeting(String token, String externalId) {
        http.delete("https://www.googleapis.com/calendar/v3/calendars/primary/events/" + enc(externalId) + "?sendUpdates=all", token);
    }

    /** These apps are only for scheduling meetings: "Ask my apps" must not read the calendar through them. */
    @Override public List<Item> context(String token) { return List.of(); }
    @Override public List<Item> context(String token, QueryHints hints) { return List.of(); }

    @Override
    public List<Item> preview(String token) {
        String url = "https://www.googleapis.com/calendar/v3/calendars/primary/events?maxResults=5&singleEvents=true&orderBy=startTime&timeMin=" + enc(Instant.now().toString());
        List<Item> out = new ArrayList<>();
        for (JsonNode e : http.get(url, token).path("items")) {
            out.add(new Item(e.path("summary").asText("(no title)"), e.path("start").path("dateTime").asText(e.path("start").path("date").asText("")), e.path("htmlLink").asText("")));
        }
        return out;
    }
}
