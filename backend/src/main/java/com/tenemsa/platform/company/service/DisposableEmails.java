package com.tenemsa.platform.company.service;

import java.util.Locale;
import java.util.Set;

/**
 * Throw-away mailbox services. Nobody runs a company from one, but scripts that create hundreds of workspaces do,
 * because the mailbox costs nothing. Extra domains can be added with app.signup.blocked-email-domains.
 */
final class DisposableEmails {
    private DisposableEmails() {}

    private static final Set<String> BUILT_IN = Set.of(
            "mailinator.com", "guerrillamail.com", "guerrillamail.net", "guerrillamail.org", "sharklasers.com", "grr.la",
            "10minutemail.com", "10minutemail.net", "temp-mail.org", "tempmail.com", "tempmail.net", "tempail.com",
            "yopmail.com", "yopmail.net", "trashmail.com", "trashmail.net", "getnada.com", "nada.email", "dispostable.com",
            "maildrop.cc", "throwawaymail.com", "fakeinbox.com", "mohmal.com", "emailondeck.com", "mintemail.com",
            "spamgourmet.com", "moakt.com", "tmpmail.org", "tmpmail.net", "burnermail.io", "mailnesia.com", "harakirimail.com",
            "inboxkitten.com", "anonbox.net", "mytemp.email", "tempinbox.com", "emailfake.com", "fakemail.net", "mailcatch.com",
            "mailforspam.com", "spambox.us", "trbvm.com", "dropmail.me", "33mail.com", "guerrillamailblock.com", "tempr.email",
            "temporary-mail.net", "discard.email", "mail.tm", "1secmail.com", "1secmail.net", "1secmail.org", "owlymail.com");

    static boolean isBlocked(String email, String extraCsv) {
        if (email == null) return false;
        int at = email.lastIndexOf('@');
        if (at < 0) return false;
        String domain = email.substring(at + 1).trim().toLowerCase(Locale.ROOT);
        if (BUILT_IN.contains(domain)) return true;
        if (extraCsv == null || extraCsv.isBlank()) return false;
        for (String d : extraCsv.split(",")) {
            if (!d.isBlank() && d.trim().toLowerCase(Locale.ROOT).equals(domain)) return true;
        }
        return false;
    }
}
