package org.sola.services.ejb.application.businesslogic;

import java.io.Serializable;
import java.util.Date;
import java.util.Set;

/**
 * What a user fills in about one objection. The id is empty for a new one, which can be given its objectors at once. An objection is about one
 * property, and the objector acts for all its owners.
 */
public record ObjectionDetails(String id, int rowVersion, String nr, String statusCode, Date lodgedDate, String description, Date resolutionDate,
        String resolution, String authorityCode, String lateDecision, String lateReason, String propertyId, Set<String> documentIds,
        Set<String> objectorIds) implements Serializable {
}
