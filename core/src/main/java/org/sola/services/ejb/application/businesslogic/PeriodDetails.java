package org.sola.services.ejb.application.businesslogic;

import java.io.Serializable;
import java.util.Date;

/** The objection period as a user fills it in: a start date and a length in days or months, or a closing date. All empty means no period. */
public record PeriodDetails(int rowVersion, String typeCode, Date startDate, Integer length, String unit, Date closingDate) implements Serializable {
}
