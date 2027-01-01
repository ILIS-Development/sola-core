package org.sola.web;

import jakarta.ejb.EJB;
import jakarta.faces.model.SelectItem;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Set;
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
    private String[] properties = {};
    private String[] documents = {};
    private List<NotifyAttempt> attempts = List.of();
    private AttemptForm attempt;
    private List<Holding> otherProperties;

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
        documentItems = documentItems(job, attached, labels);
        if (notify != null) {
            version = notify.getRowVersion();
            party = notify.getParty();
            relationship = notify.getRelationshipTypeCode();
            description = notify.getDescription();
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
                    ticked(properties), ticked(documents)));
            return page("notify-list");
        });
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
