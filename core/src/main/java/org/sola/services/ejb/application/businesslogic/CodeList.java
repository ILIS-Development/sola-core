package org.sola.services.ejb.application.businesslogic;

import org.sola.services.ejb.administrative.repository.entities.ValuationType;
import org.sola.services.ejb.application.repository.entities.AbstractProtectedCode;
import org.sola.services.ejb.application.repository.entities.EmailTemplate;
import org.sola.services.ejb.application.repository.entities.InfoRequestType;
import org.sola.services.ejb.application.repository.entities.NotifyMethod;
import org.sola.services.ejb.application.repository.entities.NotifyProof;
import org.sola.services.ejb.application.repository.entities.ObjectionPeriodType;
import org.sola.services.ejb.application.repository.entities.PublicDisplayItemType;

/** The code lists that can be edited on screen. */
public enum CodeList {

    NOTICE_MEANS("Means of serving a notice", NotifyMethod.class),
    NOTICE_PROOF("Proof of service", NotifyProof.class),
    OBJECTION_PERIOD("Objection periods, by process", ObjectionPeriodType.class),
    INFO_REQUEST("Requests for information, with the time to reply", InfoRequestType.class),
    EMAIL_TEMPLATE("Standard texts for emails and letters", EmailTemplate.class),
    DISPLAY_TYPE("Public display, kinds", PublicDisplayItemType.class),
    VALUATION_TYPE("Valuations, types", ValuationType.class);

    private final String label;
    private final Class<? extends AbstractProtectedCode> type;

    CodeList(String label, Class<? extends AbstractProtectedCode> type) {
        this.label = label;
        this.type = type;
    }

    public String getLabel() {
        return label;
    }

    Class<? extends AbstractProtectedCode> getType() {
        return type;
    }
}
