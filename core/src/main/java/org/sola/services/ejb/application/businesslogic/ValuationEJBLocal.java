package org.sola.services.ejb.application.businesslogic;

import jakarta.ejb.Local;
import java.util.List;
import org.sola.services.common.ejbs.AbstractEJBLocal;
import org.sola.services.ejb.administrative.repository.entities.BaUnitBasic;
import org.sola.services.ejb.administrative.repository.entities.Valuation;
import org.sola.services.ejb.administrative.repository.entities.ValuationType;

/** The valuations task of SOLA State Land, and all valuations of one property. */
@Local
public interface ValuationEJBLocal extends AbstractEJBLocal {

    /** The valuations recorded under a task, without those the user is not cleared to see. */
    List<Valuation> getValuations(String taskId);

    /** One valuation of the task, or null if it is not there or not for this user. */
    Valuation getValuation(String taskId, String valuationId);

    /** Saves a valuation and gives its id. */
    String saveValuation(String taskId, ValuationDetails details);

    void removeValuation(String taskId, String valuationId);

    List<ValuationType> getTypes(String languageCode);

    /** The property, or null if there is none or the user may not see it. */
    BaUnitBasic getProperty(String propertyId);

    /** All valuations of a property, from every job. */
    List<Valuation> getPropertyValuations(String propertyId);

    /** The task a valuation was recorded under, or null if it has none or the user may not see that job. */
    String getTaskOf(Valuation valuation);
}
