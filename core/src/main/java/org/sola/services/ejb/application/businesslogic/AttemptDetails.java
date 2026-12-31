package org.sola.services.ejb.application.businesslogic;

import java.io.Serializable;
import java.util.Date;

/** What a user fills in about one attempt at serving a notice. The id is empty for a new one. */
public record AttemptDetails(String id, int rowVersion, String methodCode, Date servedDate, String addressUsed, String servedBy, String resultCode,
        String proofCode, String documentId, String notes) implements Serializable {
}
