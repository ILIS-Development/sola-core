package org.sola.services.ejb.application.businesslogic;

import java.io.Serializable;

/** What a user fills in about one entry of a code list. The length and unit are only for lists with a usual length; the use, subject and message only for email templates. */
public record CodeEntry(boolean isNew, String code, String name, String description, boolean active, boolean locked, Integer length, String unit, TemplateUse use, String subject,
        String message) implements Serializable {
}
