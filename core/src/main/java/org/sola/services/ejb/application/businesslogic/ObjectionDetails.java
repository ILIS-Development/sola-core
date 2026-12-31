package org.sola.services.ejb.application.businesslogic;

import java.io.Serializable;
import java.util.Date;
import java.util.Set;

/** What a user fills in about one objection. The id is empty for a new one. */
public record ObjectionDetails(String id, int rowVersion, String nr, String statusCode, Date lodgedDate, String description, Date resolutionDate,
        String resolution, String authorityCode, String lateDecision, String lateReason, Set<String> propertyIds, Set<String> documentIds) implements Serializable {
}
