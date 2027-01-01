package org.sola.services.ejb.application.businesslogic;

import java.io.Serializable;

/** An email to people to notify. The subject and message can hold the fields of {@link NoticeText}; the document is one of the job, or null. */
public record EmailDetails(String subject, String message, String documentId) implements Serializable {
}
