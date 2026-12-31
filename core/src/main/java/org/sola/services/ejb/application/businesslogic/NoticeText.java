package org.sola.services.ejb.application.businesslogic;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.sola.common.SOLAException;
import org.sola.common.messaging.ClientMessage;

/** Fills in the fields of a notice, written as SOLA writes them in its other emails: #{name}. */
public final class NoticeText {

    public static final String NAME = "name";
    public static final String JOB = "job";
    public static final String CLOSING_DATE = "closingDate";

    private static final Pattern FIELD = Pattern.compile("#\\{([^}]*)}");

    private NoticeText() {
    }

    /** A field that is unknown, or has no value, is an error: a notice must not go out with a gap in it. */
    static String fill(String text, Map<String, String> values) {
        Matcher field = FIELD.matcher(text);
        StringBuilder filled = new StringBuilder();
        while (field.find()) {
            String value = values.get(field.group(1).trim());
            if (value == null || value.isBlank()) {
                throw new SOLAException(ClientMessage.CHECK_EMAIL_FIELD);
            }
            field.appendReplacement(filled, Matcher.quoteReplacement(value));
        }
        return field.appendTail(filled).toString();
    }

    static String toHtml(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replaceAll("\r\n|\r|\n", "<br/>\r\n");
    }
}
