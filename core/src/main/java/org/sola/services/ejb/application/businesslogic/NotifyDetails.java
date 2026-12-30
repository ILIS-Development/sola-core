package org.sola.services.ejb.application.businesslogic;

import java.io.Serializable;
import java.util.Set;
import org.sola.services.ejb.party.repository.entities.Party;

/**
 * What a user fills in about one person to notify. The person is either one already in the system (partyId) or a new one (newParty); once saved the
 * person cannot be swapped for another. The id is empty for a new record.
 */
public record NotifyDetails(String id, int rowVersion, String relationshipCode, String description, String partyId, Party newParty,
        Set<String> propertyIds, Set<String> documentIds) implements Serializable {
}
