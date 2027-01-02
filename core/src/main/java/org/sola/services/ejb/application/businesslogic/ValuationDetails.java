package org.sola.services.ejb.application.businesslogic;

import java.math.BigDecimal;
import java.util.Date;
import java.util.Set;

/** What a user filled in about one valuation. The id is empty for a new one; the property counts only then. */
public record ValuationDetails(String id, int rowVersion, String propertyId, String nr, BigDecimal amount, Date valuationDate, String typeCode,
        String valuer, String description, String classificationCode, Set<String> documentIds) {
}
