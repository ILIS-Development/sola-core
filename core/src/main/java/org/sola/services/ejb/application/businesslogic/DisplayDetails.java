package org.sola.services.ejb.application.businesslogic;

import java.util.Date;
import java.util.Set;

/** What a user filled in about one public display. The id is empty for a new one. */
public record DisplayDetails(String id, int rowVersion, String typeCode, String nr, String place, Date displayFrom, Date displayTo, String statusCode,
        String description, Set<String> documentIds) {
}
