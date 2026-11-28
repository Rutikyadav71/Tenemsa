package com.tenemsa.platform.profile.service;

import java.net.URI;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The rules for every profile field, in one place. Each method returns the cleaned value to store
 * (null when the field is cleared) or throws IllegalArgumentException with a message the screen can show as it is.
 */
final class ProfileRules {
    private ProfileRules() {}

    static final Set<String> WORK_MODES = Set.of("OFFICE", "HYBRID", "REMOTE");
    static final Set<String> GENDERS = Set.of("FEMALE", "MALE", "NON_BINARY", "PREFER_NOT_TO_SAY");
    static final Set<String> BLOOD_GROUPS = Set.of("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-");
    static final Set<String> EMPLOYMENT_TYPES = Set.of("FULL_TIME", "PART_TIME", "CONTRACT", "INTERN");
    private static final Pattern PHONE = Pattern.compile("^\\+?[0-9][0-9 ()\\-]{5,19}$");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]{1,100}@[^@\\s]+\\.[^@\\s]{2,}$");
    private static final Pattern CONTROL = Pattern.compile("[\\p{Cntrl}&&[^\\n]]");

    /** Trims, removes control characters and checks the length. Blank means "clear". */
    static String text(String label, String value, int max, boolean allowNewlines) {
        if (value == null) return null;
        String v = CONTROL.matcher(value).replaceAll("");
        if (!allowNewlines) v = v.replace("\n", " ");
        v = v.strip();
        if (v.isEmpty()) return null;
        if (v.length() > max) throw new IllegalArgumentException(label + " can be at most " + max + " characters.");
        return v;
    }

    static String phone(String label, String value) {
        String v = text(label, value, 20, false);
        if (v != null && !PHONE.matcher(v).matches()) throw new IllegalArgumentException(label + " should be a phone number, for example +91 98765 43210.");
        return v;
    }

    static String email(String label, String value) {
        String v = text(label, value, 200, false);
        if (v != null && !EMAIL.matcher(v).matches()) throw new IllegalArgumentException(label + " is not a valid email address.");
        return v;
    }

    static String choice(String label, String value, Set<String> allowed) {
        String v = text(label, value, 30, false);
        if (v == null) return null;
        String up = v.toUpperCase();
        if (!allowed.contains(up)) throw new IllegalArgumentException(label + " is not one of the allowed choices.");
        return up;
    }

    /** Links must be https. "linkedin.com/in/me" is accepted and completed. host (when given) must be that site or a subdomain of it. */
    static String url(String label, String value, String host) {
        String v = text(label, value, 200, false);
        if (v == null) return null;
        if (!v.toLowerCase().startsWith("http")) v = "https://" + v;
        if (!v.toLowerCase().startsWith("https://")) throw new IllegalArgumentException(label + " must start with https://");
        try {
            URI u = URI.create(v);
            String h = u.getHost();
            if (h == null || !h.contains(".") || v.contains(" ")) throw new IllegalArgumentException(label + " is not a valid link.");
            if (host != null && !(h.equalsIgnoreCase(host) || h.toLowerCase().endsWith("." + host))) {
                throw new IllegalArgumentException(label + " should be a link on " + host + ".");
            }
        } catch (IllegalArgumentException e) {
            if (e.getMessage() != null && e.getMessage().startsWith(label)) throw e;
            throw new IllegalArgumentException(label + " is not a valid link.");
        }
        return v;
    }

    static String timezone(String value) {
        String v = text("Time zone", value, 50, false);
        if (v == null) return null;
        if (!ZoneId.getAvailableZoneIds().contains(v)) throw new IllegalArgumentException("Time zone is not recognised. Pick one from the list, for example Asia/Kolkata.");
        return v;
    }

    static LocalDate birthDate(String value) {
        String v = text("Date of birth", value, 10, false);
        if (v == null) return null;
        try {
            LocalDate d = LocalDate.parse(v);
            if (d.isAfter(LocalDate.now().minusYears(14)) || d.isBefore(LocalDate.of(1920, 1, 1))) throw new IllegalArgumentException("Date of birth does not look right.");
            return d;
        } catch (DateTimeParseException e) { throw new IllegalArgumentException("Date of birth should be a date like 1998-07-21."); }
    }

    static LocalDate joinDate(String value) {
        String v = text("Joining date", value, 10, false);
        if (v == null) return null;
        try {
            LocalDate d = LocalDate.parse(v);
            if (d.isAfter(LocalDate.now().plusYears(1)) || d.isBefore(LocalDate.of(1970, 1, 1))) throw new IllegalArgumentException("Joining date does not look right.");
            return d;
        } catch (DateTimeParseException e) { throw new IllegalArgumentException("Joining date should be a date like 2024-04-01."); }
    }

    /** Up to 15 skills of up to 30 characters, no repeats (ignoring case). Stored comma separated, so commas are not allowed inside one. */
    static String skills(List<String> values) {
        if (values == null) return null;
        Set<String> seen = new LinkedHashSet<>();
        List<String> out = new ArrayList<>();
        for (String raw : values) {
            String s = text("A skill", raw, 30, false);
            if (s == null) continue;
            if (s.contains(",")) throw new IllegalArgumentException("A skill cannot contain a comma. Add them one at a time.");
            if (seen.add(s.toLowerCase())) out.add(s);
        }
        if (out.size() > 15) throw new IllegalArgumentException("You can list up to 15 skills.");
        return out.isEmpty() ? null : String.join(",", out);
    }

    static List<String> splitSkills(String stored) {
        if (stored == null || stored.isBlank()) return List.of();
        return List.of(stored.split(","));
    }
}
