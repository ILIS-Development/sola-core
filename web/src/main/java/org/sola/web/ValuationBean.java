package org.sola.web;

import jakarta.ejb.EJB;
import jakarta.faces.model.SelectItem;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.sola.common.RolesConstants;
import org.sola.services.ejb.administrative.repository.entities.Valuation;
import org.sola.services.ejb.application.businesslogic.PropertyFinderEJBLocal;
import org.sola.services.ejb.application.businesslogic.ValuationDetails;
import org.sola.services.ejb.application.businesslogic.ValuationEJBLocal;
import org.sola.services.ejb.application.repository.entities.Application;
import org.sola.services.ejb.application.repository.entities.Holding;
import org.sola.services.ejb.source.repository.entities.Source;

/** One valuation: valuation.xhtml?task=...&id=..., or a new one without the id. */
@Named
@ViewScoped
public class ValuationBean extends TaskPage {

    @EJB
    private transient ValuationEJBLocal valuations;
    @EJB
    private transient PropertyFinderEJBLocal finder;
    @Inject
    private Labels labels;
    private boolean loaded;
    private int version;
    private List<SelectItem> types;
    private List<SelectItem> documentItems;
    private Map<String, String> classifications;
    private final Map<String, SelectItem> propertyItems = new LinkedHashMap<>();
    private boolean manyProperties;
    private String propertySearch;
    private String searchResult;
    private String property;
    private String propertyName;
    private String nr;
    private String amount;
    private boolean amountHidden;
    private Date date;
    private String type;
    private String valuer;
    private String description;
    private String classification;
    private String[] documents = {};

    public ValuationBean() {
        super(RolesConstants.SERVICE_START_VALUATION);
    }

    public void load() throws IOException {
        Application job = loaded ? null : open();
        if (job == null) {
            return;
        }
        Valuation valuation = getId() == null ? null : valuations.getValuation(getTask(), getId());
        if (getId() != null && valuation == null) {
            refuse(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        if (valuation == null && !isWorkable()) {
            refuse(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        List<Source> attached = valuation == null ? null : valuation.getSourceList();
        documentItems = documentItems(job, attached, labels);
        classifications = DocumentAddBean.classificationsFor(external());
        if (valuation == null) {
            loadProperties();
        } else {
            version = valuation.getRowVersion();
            property = valuation.getBaUnitBasic() == null ? null : valuation.getBaUnitId();
            propertyName = ValuationListBean.property(valuation);
            nr = valuation.getNr();
            amount = valuation.getAmount() == null ? null : new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.ENGLISH)).format(valuation.getAmount());
            amountHidden = valuation.isRedacted();
            date = valuation.getValuationDate();
            type = valuation.getTypeCode();
            valuer = valuation.getSource();
            description = valuation.getDescription();
            classification = valuation.getClassificationCode();
            if (classification != null && !classifications.isEmpty() && !classifications.containsValue(classification)) {
                classifications.put("As it is now", classification); // a special level, set elsewhere
            }
            documents = attached == null ? documents : attached.stream().filter(source -> !source.isRedacted()).map(Source::getId).toArray(String[]::new);
        }
        types = new ValuationTypes(valuations.getTypes(Labels.LANGUAGE)).choices(type);
        loaded = true;
    }

    /** The properties of the job to choose from, unless there are too many; the only one is chosen. */
    private void loadProperties() {
        List<SelectItem> all = propertyItems(null);
        manyProperties = all.size() > LONG_LIST;
        if (!manyProperties) {
            all.forEach(item -> propertyItems.put((String) item.getValue(), item));
        }
        if (propertyItems.size() == 1) {
            property = propertyItems.keySet().iterator().next();
        }
    }

    /** Adds what was found to the properties to choose from, and chooses it if it is the only one. */
    public void findProperty() {
        List<Holding> found = finder.search(propertySearch);
        found.stream().limit(PropertyFinderEJBLocal.LIMIT).forEach(item -> propertyItems.put(item.getPropertyId(), new SelectItem(item.getPropertyId(), item.getProperty()
                + (item.getPerson() == null ? "" : ", " + item.getPerson() + (item.getOthers() == 0 ? "" : " and " + item.getOthers() + " more")))));
        searchResult = found.isEmpty() ? "Nothing found. Type at least two letters or digits." : found.size() == 1 ? "1 property found, and chosen." : found.size() > PropertyFinderEJBLocal.LIMIT
                ? "The first " + PropertyFinderEJBLocal.LIMIT + " found are added to the list of properties. Choose one, or type more of the reference or name."
                : found.size() + " found and added to the list of properties. Choose one.";
        if (found.size() == 1) {
            property = found.get(0).getPropertyId();
        }
    }

    /** Read strictly, as Java's own number format would take "310abc" for 310. Gives null for what is not an amount; the server then says what is needed. */
    static BigDecimal number(String text) {
        String typed = text == null ? "" : text.trim();
        return typed.matches("(\\d{1,15}|\\d{1,3}(,\\d{3}){1,4})(\\.\\d{1,2})?") ? new BigDecimal(typed.replace(",", "")) : null;
    }

    public String save() {
        return attempt(() -> {
            valuations.saveValuation(getTask(), new ValuationDetails(getId(), version, property, nr, number(amount), date, type, valuer, description, classification, ticked(documents)));
            tell("Saved.");
            return page("valuation-list");
        });
    }

    public List<SelectItem> getTypes() {
        return types;
    }

    public List<SelectItem> getDocumentItems() {
        return documentItems;
    }

    public Map<String, String> getClassifications() {
        return classifications;
    }

    public List<SelectItem> getPropertyItems() {
        return List.copyOf(propertyItems.values());
    }

    public boolean isManyProperties() {
        return manyProperties;
    }

    public String getSearchResult() {
        return searchResult;
    }

    public String getPropertyName() {
        return propertyName;
    }

    /** The amount is there, but not for this user. */
    public boolean isAmountHidden() {
        return amountHidden;
    }

    public String getPropertySearch() {
        return propertySearch;
    }

    public void setPropertySearch(String propertySearch) {
        this.propertySearch = propertySearch;
    }

    public String getProperty() {
        return property;
    }

    public void setProperty(String property) {
        this.property = property;
    }

    public String getNr() {
        return nr;
    }

    public void setNr(String nr) {
        this.nr = nr;
    }

    public String getAmount() {
        return amount;
    }

    public void setAmount(String amount) {
        this.amount = amount;
    }

    public Date getDate() {
        return date;
    }

    public void setDate(Date date) {
        this.date = date;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getValuer() {
        return valuer;
    }

    public void setValuer(String valuer) {
        this.valuer = valuer;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getClassification() {
        return classification;
    }

    public void setClassification(String classification) {
        this.classification = classification;
    }

    public String[] getDocuments() {
        return documents;
    }

    public void setDocuments(String[] documents) {
        this.documents = documents;
    }
}
