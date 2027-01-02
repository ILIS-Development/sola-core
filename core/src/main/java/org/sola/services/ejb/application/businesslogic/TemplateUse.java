package org.sola.services.ejb.application.businesslogic;

import java.util.List;
import java.util.stream.Stream;

/** Where an email or letter is written, and the fields that can be filled in there. */
public enum TemplateUse {

    NOTICE("Emails to people to notify", NoticeText.CLOSING_DATE),
    LETTER("Letters to people to notify", NoticeText.CLOSING_DATE),
    OBJECTION("Asking an objector for information", NoticeText.OBJECTION, NoticeText.OBJECTION_TEXT, NoticeText.REQUEST, NoticeText.REPLY_BY),
    JOB("Asking the contact of a job", NoticeText.REQUEST, NoticeText.REPLY_BY);

    private final String label;
    private final List<String> fields;

    TemplateUse(String label, String... own) {
        this.label = label;
        fields = Stream.concat(Stream.of(NoticeText.NAME, NoticeText.ADDRESSEE, NoticeText.JOB, NoticeText.PROPERTY, NoticeText.OFFICE, NoticeText.OFFICE_CONTACT), Stream.of(own)).toList();
    }

    public String getLabel() {
        return label;
    }

    public List<String> getFields() {
        return fields;
    }
}
