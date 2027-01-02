package org.sola.web;

import jakarta.ejb.EJB;
import jakarta.faces.model.SelectItem;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.sola.common.RolesConstants;
import org.sola.services.ejb.administrative.repository.entities.BaUnitBasic;
import org.sola.services.ejb.application.businesslogic.NotifyDetails;
import org.sola.services.ejb.application.businesslogic.PropertyFinderEJBLocal;
import org.sola.services.ejb.application.repository.entities.Application;
import org.sola.services.ejb.application.repository.entities.Holding;
import org.sola.services.ejb.application.repository.entities.Notify;
import org.sola.services.ejb.application.repository.entities.NotifyAttempt;
import org.sola.services.ejb.application.repository.entities.NotifyRelationshipType;
import org.sola.services.ejb.party.repository.entities.Party;
import org.sola.services.ejb.source.repository.entities.Source;

/** One person to notify: notify.xhtml?task=...&id=..., or without an id to add one. */
@Named
@ViewScoped
public class NotifyBean extends TaskPage {

    @EJB
    private transient PropertyFinderEJBLocal finder;
    @Inject
    private Labels labels;

    private boolean loaded;
    private int version;
    private Party party;
    private PersonChoice person;
    private List<NotifyRelationshipType> relationships;
    private List<SelectItem> propertyItems;
    private List<SelectItem> documentItems;
    private String relationship = "owner";
    private String description;
    private String addressee;
    private String usualAddressee;
    private boolean usualChangeable;
    private String[] properties = {};
    private String[] documents = {};
    private List<NotifyAttempt> attempts = List.of();
    private AttemptForm attempt;
    private List<Holding> otherProperties;
    private int jobProperties;
    private String propertySearch;
    private String searchResult;

    public NotifyBean() {
        super(RolesConstants.SERVICE_START_NOTIFY);
    }

    public void load() throws IOException {
        Application job = loaded ? null : open();
        if (job == null) {
            return;
        }
        Notify notify = getId() == null ? null : workflow.getPersonToNotify(getTask(), getId());
        if (getId() != null && notify == null) {
            refuse(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        if (notify == null && !isWorkable()) {
            refuse(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        relationships = workflow.getNotifyRelationshipTypes(Labels.LANGUAGE);
        person = new PersonChoice(external());
        List<BaUnitBasic> linked = notify == null ? null : notify.getPropertyList();
        List<Source> attached = notify == null ? null : notify.getSourceList();
        propertyItems = propertyItems(linked);
        jobProperties = propertyItems.size();
        if (isManyProperties()) {
            Set<String> own = linked == null ? Set.of() : linked.stream().map(BaUnitBasic::getId).collect(Collectors.toSet());
            propertyItems = propertyItems.stream().filter(item -> own.contains((String) item.getValue())).toList();
        }
        documentItems = documentItems(job, attached, labels);
        if (notify == null && jobProperties > 0 && workflow.getJobProperties(getJobId()).stream().allMatch(property -> "stateLand".equals(property.getTypeCode()))) {
            relationship = "stateLandholder"; // state land has no owner to choose first
        }
        if (notify != null) {
            version = notify.getRowVersion();
            party = notify.getParty();
            relationship = notify.getRelationshipTypeCode();
            description = notify.getDescription();
            addressee = notify.getAddressee();
            usualAddressee = party == null ? null : party.getAddressee();
            usualChangeable = isOrganisation() && isWorkable() && workflow.canChangeOfficeHolder(party);
            properties = linked == null ? properties : linked.stream().map(BaUnitBasic::getId).toArray(String[]::new);
            documents = attached == null ? documents : attached.stream().filter(item -> !item.isRedacted()).map(Source::getId).toArray(String[]::new);
        }
        if (notify != null) {
            attempts = workflow.getAttempts(getTask(), List.of(getId())).getOrDefault(getId(), List.of());
            attempt = new AttemptForm(false, workflow, documentItems(job, null, labels));
        }
        if (party != null && !party.isRedacted() && external().isUserInRole(RolesConstants.SERVICE_START_NOTIFY)) {
            Set<String> own = ticked(properties);
            otherProperties = finder.getHoldings(party.getId(), getTask(), Labels.LANGUAGE).stream().filter(item -> !own.contains(item.getPropertyId())).toList();
        }
        loaded = true;
    }

    public boolean isManyProperties() {
        return jobProperties > LONG_LIST;
    }

    /** Offers the job's properties with this text in their reference, and ticks it if there is only one. */
    public void findProperties() {
        Set<String> offered = propertyItems.stream().map(item -> (String) item.getValue()).collect(Collectors.toSet());
        List<SelectItem> found = propertySearch == null ? List.of() : propertyItems(null).stream().filter(item -> matches(item.getLabel(), propertySearch)).toList();
        List<SelectItem> added = found.stream().filter(item -> !offered.contains((String) item.getValue())).limit(FOUND).toList();
        propertyItems = Stream.concat(propertyItems.stream(), added.stream()).sorted(Comparator.comparing(SelectItem::getLabel)).toList();
        if (found.size() == 1) {
            properties = Stream.concat(Stream.of(properties), found.stream().map(item -> (String) item.getValue())).distinct().toArray(String[]::new);
        }
        searchResult = found.isEmpty() ? "Nothing found on this job. Type part of the reference." : found.size() == 1 ? "1 property found, and ticked."
                : added.size() == FOUND ? found.size() + " found. The first " + FOUND + " not listed yet are added below. Tick them, or type more of the reference." : found.size() + " found and listed below. Tick those you need.";
    }

    public int getJobProperties() {
        return jobProperties;
    }

    public String getPropertySearch() {
        return propertySearch;
    }

    public void setPropertySearch(String propertySearch) {
        this.propertySearch = propertySearch;
    }

    public String getSearchResult() {
        return searchResult;
    }

    /** Empty if this user may not look for them. */
    public List<Holding> getOtherProperties() {
        return otherProperties;
    }

    public void findPerson() {
        person.find(workflow);
    }

    public String save() {
        return attempt(() -> {
            workflow.saveNotify(getTask(), new NotifyDetails(getId(), version, relationship, description, person.getPartyId(), person.newPerson(),
                    ticked(properties), ticked(documents), addressee, usualChangeable ? new NotifyDetails.Organisation(party.getRowVersion(), usualAddressee) : null));
            return page("notify-list");
        });
    }

    /** Notices to an organisation can be addressed to an office holder. */
    public boolean isOrganisation() {
        return !isHidden() && Party.TYPE_CODE_NON_NATURAL_PERSON.equals(party.getTypeCode());
    }

    public boolean isUsualChangeable() {
        return usualChangeable;
    }

    public String getUsualAddressee() {
        return usualAddressee;
    }

    public void setUsualAddressee(String usualAddressee) {
        this.usualAddressee = usualAddressee;
    }

    public String getAddressee() {
        return addressee;
    }

    public void setAddressee(String addressee) {
        this.addressee = addressee;
    }

    private String here() {
        return page("notify") + "&id=" + getId();
    }

    /** Someone the user may not see in full: what is recorded about them cannot be changed either. */
    public boolean isHidden() {
        return party == null || party.isRedacted();
    }

    public void editAttempt(NotifyAttempt entry) {
        attempt.edit(entry);
    }

    public String saveAttempt() {
        return attempt(() -> {
            if (attempt.getId() == null) {
                workflow.recordAttempts(getTask(), Set.of(getId()), null, attempt.details());
            } else {
                workflow.changeAttempt(getTask(), getId(), attempt.details());
            }
            return here();
        });
    }

    public String removeAttempt(NotifyAttempt entry) {
        return attempt(() -> {
            workflow.removeAttempt(getTask(), getId(), entry.getId(), entry.getRowVersion());
            return here();
        });
    }

    /** The document that proves an attempt, if it is one the user may open from this job. */
    public String proofDocument(NotifyAttempt entry) {
        return entry.getSourceId() == null ? "" : attempt.getDocuments().stream().filter(item -> item.getValue().equals(entry.getSourceId()))
                .map(SelectItem::getLabel).findFirst().orElse("A document that is not available here");
    }

    public List<NotifyAttempt> getAttempts() {
        return attempts;
    }

    public AttemptForm getAttempt() {
        return attempt;
    }

    public Party getParty() {
        return party;
    }

    public PersonChoice getPerson() {
        return person;
    }

    public List<NotifyRelationshipType> getRelationships() {
        return relationships;
    }

    public List<SelectItem> getPropertyItems() {
        return propertyItems;
    }

    public List<SelectItem> getDocumentItems() {
        return documentItems;
    }

    public String getRelationship() {
        return relationship;
    }

    public void setRelationship(String relationship) {
        this.relationship = relationship;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String[] getProperties() {
        return properties;
    }

    public void setProperties(String[] properties) {
        this.properties = properties;
    }

    public String[] getDocuments() {
        return documents;
    }

    public void setDocuments(String[] documents) {
        this.documents = documents;
    }
}
