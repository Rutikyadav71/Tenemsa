package com.tenemsa.platform.connections.provider;

import java.time.Instant;
import java.util.List;

/** An app that can create an online meeting (Google Meet, Zoom, Microsoft Teams). Implemented next to {@link ConnectorProvider}. */
public interface MeetingCapable {

    record MeetingRequest(String title, String description, Instant start, int durationMinutes, List<String> attendeeEmails) {}
    /** {@code url} is the join link; {@code externalId} lets Tenemsa cancel the meeting later. */
    record MeetingLink(String url, String externalId) {}

    MeetingLink createMeeting(String accessToken, MeetingRequest request);
    void cancelMeeting(String accessToken, String externalId);
}
