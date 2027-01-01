package org.sola.services.ejb.application.businesslogic;

import java.io.Serializable;
import java.util.Date;

/** What a user fills in to ask someone for information: about a job, or with a task and objection about that objection. The email is used if that is how they ask. */
public record InfoRequestDetails(String jobId, String taskId, String objectionId, String partyId, String typeCode, String methodCode, String addressUsed, String request,
        Date replyBy, EmailDetails email) implements Serializable {
}
