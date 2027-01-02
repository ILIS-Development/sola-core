package org.sola.services.ejb.application.businesslogic;

import java.util.List;

/**
 * What producing letters gives, or would give: how many letters, the names of the people without a postal address, those of the people left out because
 * they or their property are protected (null for someone this user may not see), and how many letters name all properties of the job, as none is linked to the person. Last, the names of the organisations whose letter is not addressed to an office holder.
 */
public record LetterOutcome(int letters, List<String> withoutAddress, List<String> leftOut, int allProperties, List<String> withoutOfficeHolder) {
}
