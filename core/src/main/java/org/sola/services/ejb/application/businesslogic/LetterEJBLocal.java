package org.sola.services.ejb.application.businesslogic;

import jakarta.ejb.Local;
import java.util.Set;
import org.sola.services.common.ejbs.AbstractEJBLocal;

/** Letters to the people to notify: one for each person, about all their properties on the job. Without ids they are for everyone on the list. */
@Local
public interface LetterEJBLocal extends AbstractEJBLocal {

    /** Fills in all letters without keeping them, and tells what there is to know before producing them. */
    LetterOutcome checkLetters(String taskId, Set<String> notifyIds, LetterDetails details);

    /** The first of the letters, as a PDF. */
    byte[] getSample(String taskId, Set<String> notifyIds, LetterDetails details);

    /** Makes one PDF and adds it to the documents of the job. This does not count as serving the notice. */
    LetterOutcome produceLetters(String taskId, Set<String> notifyIds, LetterDetails details);
}
