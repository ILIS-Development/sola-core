package org.sola.services.ejb.application.businesslogic;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.sola.common.SOLAException;
import org.sola.common.messaging.ClientMessage;

/** Fills in the fields of an email or letter, written as SOLA writes them in its other emails: #{name}. */
public final class NoticeText {

    public static final String NAME = "name";
    /** Whom to greet: the office holder, or the person if there is none. */
    public static final String ADDRESSEE = "addressee";
    public static final String JOB = "job";
    public static final String PROPERTY = "property";
    public static final String OFFICE = "office";
    public static final String OFFICE_CONTACT = "officeContact";
    public static final String CLOSING_DATE = "closingDate";
    public static final String OBJECTION = "objection";
    public static final String OBJECTION_TEXT = "objectionText";
    public static final String REQUEST = "request";
    public static final String REPLY_BY = "replyBy";

    private static final Pattern FIELD = Pattern.compile("#\\{([^}]*)}");

    private NoticeText() {
    }

    /** A field that is unknown, or has no value, is an error: it must not go out with a gap in it. */
    static String fill(String text, Map<String, String> values) {
        check(text, values.keySet());
        Matcher field = FIELD.matcher(text);
        StringBuilder filled = new StringBuilder();
        while (field.find()) {
            String value = values.get(field.group(1).trim());
            if (value == null || value.isBlank()) {
                throw new SOLAException(ClientMessage.CHECK_EMAIL_FIELD_EMPTY, new Object[]{field.group(1).trim()});
            }
            field.appendReplacement(filled, Matcher.quoteReplacement(value));
        }
        return field.appendTail(filled).toString();
    }

    /** Refuses a text with a field that is not one of these. */
    static void check(String text, Collection<String> known) {
        Matcher field = FIELD.matcher(text);
        while (field.find()) {
            if (!known.contains(field.group(1).trim())) {
                throw new SOLAException(ClientMessage.CHECK_EMAIL_FIELD, new Object[]{field.group(1).trim()});
            }
        }
    }

    static String day(Date date) {
        return DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH).format(Instant.ofEpochMilli(date.getTime()).atZone(ZoneId.systemDefault()));
    }

    static String toHtml(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replaceAll("\r\n|\r|\n", "<br/>\r\n");
    }
}
