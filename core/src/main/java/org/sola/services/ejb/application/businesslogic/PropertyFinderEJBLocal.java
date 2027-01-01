package org.sola.services.ejb.application.businesslogic;

import jakarta.ejb.Local;
import java.util.List;
import org.sola.services.common.ejbs.AbstractEJBLocal;
import org.sola.services.ejb.application.repository.PropertySqlProvider;
import org.sola.services.ejb.application.repository.entities.Holding;

/** Who has rights in a property, and what else those people have. A list with more than {@link #LIMIT} entries was cut off. */
@Local
public interface PropertyFinderEJBLocal extends AbstractEJBLocal {

    int LIMIT = PropertySqlProvider.LIMIT;

    /** The owners first, then others with a right in the property. Someone the user may not see in full has no name and no id. */
    List<Holding> getRightHolders(String propertyId, String languageCode);

    /**
     * The properties this person has rights in, and those of people recorded with the same name, who may be someone else. Each has the objection
     * about it in the given task, if there is one.
     */
    List<Holding> getHoldings(String partyId, String taskId, String languageCode);

    /** Properties by part of their reference or of an owner's name; at least two letters. */
    List<Holding> search(String text);

    /** Whether there is such a property, and this user may see it. */
    boolean isVisible(String propertyId);

    /** The references of other objections about the same property in this task; an empty one has no reference. */
    List<String> getOtherObjections(String taskId, String propertyId, String objectionId);
}
