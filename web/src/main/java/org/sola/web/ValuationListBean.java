package org.sola.web;

import jakarta.ejb.EJB;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import java.io.IOException;
import java.util.Comparator;
import java.util.List;
import org.sola.common.RolesConstants;
import org.sola.services.ejb.administrative.repository.entities.Valuation;
import org.sola.services.ejb.application.businesslogic.ValuationEJBLocal;

/** The valuations under a task: valuation-list.xhtml?task=... */
@Named
@ViewScoped
public class ValuationListBean extends TaskPage {

    @EJB
    private transient ValuationEJBLocal valuations;
    private List<Valuation> items;
    private ValuationTypes types;

    public ValuationListBean() {
        super(RolesConstants.SERVICE_START_VALUATION);
    }

    public void load() throws IOException {
        if (open() != null) {
            types = new ValuationTypes(valuations.getTypes(Labels.LANGUAGE));
            items = valuations.getValuations(getTask()).stream().sorted(Comparator.comparing(ValuationListBean::property).thenComparing(Valuation::getNr)).toList();
        }
    }

    /** A property the user may not see is not loaded. */
    static String property(Valuation valuation) {
        return valuation.getBaUnitBasic() == null ? "Restricted" : Labels.propertyName(valuation.getBaUnitBasic());
    }

    public String propertyOf(Valuation valuation) {
        return property(valuation);
    }

    public String remove(String valuationId) {
        return attempt(() -> {
            valuations.removeValuation(getTask(), valuationId);
            return page("valuation-list");
        });
    }

    public List<Valuation> getItems() {
        return items;
    }

    public ValuationTypes getTypes() {
        return types;
    }
}
