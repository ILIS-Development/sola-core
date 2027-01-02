package org.sola.services.ejb.application.businesslogic;

import java.io.Serializable;
import java.util.Set;
import org.sola.services.ejb.party.repository.entities.Party;

/**
 * What a user fills in about one person to notify. The person is either one already in the system (partyId) or a new one (newParty); once saved the
 * person cannot be swapped for another. The id is empty for a new record.
 * For an organisation already on the list, the addressee is the office holder for this notice only; the organisation is null if the user may not change that record.
 */
public record NotifyDetails(String id, int rowVersion, String relationshipCode, String description, String partyId, Party newParty,
        Set<String> propertyIds, Set<String> documentIds, String addressee, Organisation organisation) implements Serializable {

    /** To whom all notices of the organisation are addressed, as the user left it. */
    public record Organisation(int rowVersion, String addressee) implements Serializable {
    }
}
