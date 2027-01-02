package org.sola.services.ejb.application.businesslogic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.sola.services.ejb.party.repository.entities.Party;

class OfficeHolderTest {

    private static Party party(String type, String usual) {
        Party party = new Party();
        party.setTypeCode(type);
        party.setName("Ministry of Housing");
        party.setAddressee(usual);
        return party;
    }

    @Test
    void theOneForThisNoticeComesFirst() {
        Party ministry = party(Party.TYPE_CODE_NON_NATURAL_PERSON, " The Permanent Secretary ");
        assertEquals("The Permanent Secretary", EmailWriter.officeHolder(ministry, null));
        assertEquals("The Permanent Secretary", EmailWriter.officeHolder(ministry, " "));
        assertEquals("Commissioner of Lands", EmailWriter.officeHolder(ministry, "Commissioner of Lands"));
        assertNull(EmailWriter.officeHolder(party(Party.TYPE_CODE_NON_NATURAL_PERSON, null), null));
        assertNull(EmailWriter.officeHolder(party(Party.TYPE_CODE_NATURAL_PERSON, "The Registrar"), "The Registrar"));
    }

    @Test
    void theGreetingLeavesOutThe() {
        Party ministry = party(Party.TYPE_CODE_NON_NATURAL_PERSON, null);
        assertEquals("Permanent Secretary", EmailWriter.greeting(ministry, "The Permanent Secretary"));
        assertEquals("Theatre Director", EmailWriter.greeting(ministry, "Theatre Director"));
        assertEquals("The", EmailWriter.greeting(ministry, "The"));
        assertEquals("Ministry of Housing", EmailWriter.greeting(ministry, null));
    }
}
