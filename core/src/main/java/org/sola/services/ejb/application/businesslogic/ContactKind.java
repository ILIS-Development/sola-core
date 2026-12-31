package org.sola.services.ejb.application.businesslogic;

import java.util.function.Function;
import org.sola.services.ejb.party.repository.entities.Party;

/** Which detail of a person's own record a notice went to, for recording service on several people at once. */
public enum ContactKind {

    ADDRESS("Address", person -> person.getAddress() == null ? null : person.getAddress().getDescription()),
    EMAIL("Email", Party::getEmail),
    MOBILE("Mobile", Party::getMobile),
    PHONE("Phone", Party::getPhone),
    FAX("Fax", Party::getFax),
    NONE("Do not record", person -> null);

    private final String label;
    private final Function<Party, String> detail;

    ContactKind(String label, Function<Party, String> detail) {
        this.label = label;
        this.detail = detail;
    }

    public String getLabel() {
        return label;
    }

    String of(Party person) {
        return detail.apply(person);
    }
}
