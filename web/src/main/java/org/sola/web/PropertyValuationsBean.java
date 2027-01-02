package org.sola.web;

import jakarta.ejb.EJB;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.Serializable;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.sola.common.RolesConstants;
import org.sola.services.ejb.administrative.repository.entities.BaUnitBasic;
import org.sola.services.ejb.administrative.repository.entities.Valuation;
import org.sola.services.ejb.application.businesslogic.ValuationEJBLocal;

/** All valuations of a property, from every job, to read only: property-valuations.xhtml?id=(property). */
@Named
@ViewScoped
public class PropertyValuationsBean implements Serializable {

    @EJB
    private transient ValuationEJBLocal valuations;
    private String id;
    private BaUnitBasic property;
    private List<Valuation> items;
    private ValuationTypes types;
    private final Map<String, String> tasks = new HashMap<>();

    /** Only a hint for links to this page; the server checks it again. */
    static boolean mayLook() {
        return TaskPage.external().isUserInRole(RolesConstants.SERVICE_START_VALUATION) || TaskPage.external().isUserInRole(RolesConstants.ADMINISTRATIVE_BA_UNIT_SEARCH);
    }

    public void load() throws IOException {
        if (!mayLook()) {
            TaskPage.refuse(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        property = valuations.getProperty(id);
        if (property == null) {
            TaskPage.refuse(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        types = new ValuationTypes(valuations.getTypes(Labels.LANGUAGE));
        items = valuations.getPropertyValuations(id).stream()
                .sorted(Comparator.comparing(Valuation::getValuationDate, Comparator.nullsFirst(Comparator.naturalOrder())).reversed()).toList();
        items.forEach(item -> tasks.put(item.getId(), valuations.getTaskOf(item)));
    }

    /** The task to open a valuation in, if the user may see that job. */
    public String taskOf(Valuation valuation) {
        return tasks.get(valuation.getId());
    }

    public String getName() {
        return property == null ? "" : Labels.propertyName(property);
    }

    public BaUnitBasic getProperty() {
        return property;
    }

    public List<Valuation> getItems() {
        return items;
    }

    public ValuationTypes getTypes() {
        return types;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }
}
