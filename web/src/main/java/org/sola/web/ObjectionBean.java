package org.sola.web;

import jakarta.ejb.EJB;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.model.SelectItem;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Set;
import org.sola.common.RolesConstants;
import org.sola.services.ejb.administrative.repository.entities.BaUnitBasic;
import org.sola.services.ejb.application.businesslogic.InfoRequestEJBLocal;
import org.sola.services.ejb.application.businesslogic.ObjectionDetails;
import org.sola.services.ejb.application.businesslogic.WorkflowEJB;
import org.sola.services.ejb.application.repository.entities.Application;
import org.sola.services.ejb.application.repository.entities.Authority;
import org.sola.services.ejb.application.repository.entities.InfoRequest;
import org.sola.services.ejb.application.repository.entities.Objection;
import org.sola.services.ejb.application.repository.entities.ObjectionComment;
import org.sola.services.ejb.application.repository.entities.ObjectionPeriod;
import org.sola.services.ejb.application.repository.entities.ObjectionStatus;
import org.sola.services.ejb.party.repository.entities.Party;
import org.sola.services.ejb.source.repository.entities.Source;

/** One objection, who made it and its timeline: objection.xhtml?task=...&id=..., or without an id to record one. */
@Named
@ViewScoped
public class ObjectionBean extends TaskPage {

    @EJB
    private transient InfoRequestEJBLocal requests;
    @Inject
    private Labels labels;

    private boolean loaded;
    private int version;
    private PersonChoice person;
    private List<ObjectionStatus> statuses;
    private List<Authority> authorities;
    private List<SelectItem> propertyItems;
    private List<SelectItem> documentItems;
    private List<Party> objectors = List.of();
    private List<ObjectionComment> comments = List.of();
    private String nr;
    private String status = "lodged";
    private Date lodged;
    private String description;
    private Date resolved;
    private String resolution;
    private String authority;
    private ObjectionPeriod objectionPeriod;
    private boolean late;
    private String lateDecision;
    private String lateReason;
    private String[] properties = {};
    private String[] documents = {};
    private String comment;
    private String commentId;
    private List<InfoRequest> requestList = List.of();

    public ObjectionBean() {
        super(RolesConstants.SERVICE_START_OBJECTIONS);
    }

    public void load() throws IOException {
        Application job = loaded ? null : open();
        if (job == null) {
            return;
        }
        Objection objection = getId() == null ? null : workflow.getObjection(getTask(), getId());
        if (getId() != null && objection == null) {
            refuse(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        if (objection == null && !isWorkable()) {
            refuse(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        // Two statuses are set by a request for information, not by hand
        String now = objection == null ? null : objection.getStatusCode();
        statuses = workflow.getObjectionStatuses(Labels.LANGUAGE).stream().filter(item -> item.getCode().equals(now) || !Set.of("infoRequested", "lapsed").contains(item.getCode())).toList();
        requestList = objection == null ? List.of() : requests.getRequests(getJobId()).stream().filter(item -> getId().equals(item.getObjectionId())).toList();
        authorities = workflow.getAuthorities(Labels.LANGUAGE);
        person = new PersonChoice(external());
        List<BaUnitBasic> linked = objection == null ? null : objection.getPropertyList();
        List<Source> attached = objection == null ? null : objection.getSourceList();
        propertyItems = propertyItems(linked);
        documentItems = documentItems(job, attached, labels);
        objectionPeriod = workflow.getObjectionPeriod(getTask(), RolesConstants.SERVICE_START_OBJECTIONS);
        if (objection != null) {
            late = objectionPeriod != null && objectionPeriod.isLate(objection.getLodgedDate());
            lateDecision = objection.getLateDecision();
            lateReason = objection.getLateReason();
            version = objection.getRowVersion();
            nr = objection.getNr();
            status = objection.getStatusCode();
            lodged = objection.getLodgedDate();
            description = objection.getDescription();
            resolved = objection.getResolutionDate();
            resolution = objection.getResolution();
            authority = objection.getAuthorityCode();
            properties = linked == null ? properties : linked.stream().map(BaUnitBasic::getId).toArray(String[]::new);
            documents = attached == null ? documents : attached.stream().filter(item -> !item.isRedacted()).map(Source::getId).toArray(String[]::new);
            objectors = objection.getPartyList() == null ? List.of() : objection.getPartyList();
            comments = objection.getCommentList() == null ? List.of()
                    : objection.getCommentList().stream().sorted(Comparator.comparing(ObjectionComment::getCommentDate)).toList();
        }
        loaded = true;
    }

    public String save() {
        return attempt(() -> {
            String saved = workflow.saveObjection(getTask(), new ObjectionDetails(getId(), version, nr, status, lodged, description, resolved,
                    resolution, authority, lateDecision, lateReason, ticked(properties), ticked(documents)));
            ObjectionPeriod now = workflow.getObjectionPeriod(getTask(), RolesConstants.SERVICE_START_OBJECTIONS);
            if (now != null && now.isLate(lodged) && lateDecision == null) {
                tell(FacesMessage.SEVERITY_WARN, "This objection is late: objections closed on " + day(now.getClosingDate())
                        + ". It is saved. Under Late objection, accept or decline it and give the reason.");
            }
            return here(saved);
        });
    }

    private String here(String objectionId) {
        return page("objection") + "&id=" + objectionId;
    }

    public void findPerson() {
        person.find(workflow);
    }

    public String addObjector() {
        return attempt(() -> {
            workflow.addObjector(getTask(), getId(), person.getPartyId(), person.newPerson());
            return here(getId());
        });
    }

    public String removeObjector(String partyId) {
        return attempt(() -> {
            workflow.removeObjector(getTask(), getId(), partyId);
            return here(getId());
        });
    }

    /** Only a hint for the page; the server checks it again. */
    public boolean isChangeable(ObjectionComment entry) {
        return isWorkable() && (external().getRemoteUser().equals(entry.getUserName())
                || external().isUserInRole(RolesConstants.WORKFLOW_EDIT_OBJECTION_COMMENT));
    }

    public void editComment(ObjectionComment entry) {
        commentId = entry.getId();
        comment = entry.getComment();
    }

    public String saveComment() {
        return attempt(() -> {
            if (commentId == null) {
                workflow.addComment(getTask(), getId(), comment);
            } else {
                workflow.changeComment(getTask(), getId(), commentId, comment);
            }
            return here(getId());
        });
    }

    public String removeComment(String entryId) {
        return attempt(() -> {
            workflow.removeComment(getTask(), getId(), entryId);
            return here(getId());
        });
    }

    public List<InfoRequest> getRequests() {
        return requestList;
    }

    public boolean isAskable() {
        return isWorkable() && getId() != null && !objectors.isEmpty() && !WorkflowEJB.SETTLED.contains(status);
    }

    public boolean isLate() {
        return late;
    }

    public String getClosed() {
        return objectionPeriod == null ? null : day(objectionPeriod.getClosingDate());
    }

    public PersonChoice getPerson() {
        return person;
    }

    public List<ObjectionStatus> getStatuses() {
        return statuses;
    }

    public List<Authority> getAuthorities() {
        return authorities;
    }

    public List<SelectItem> getPropertyItems() {
        return propertyItems;
    }

    public List<SelectItem> getDocumentItems() {
        return documentItems;
    }

    public List<Party> getObjectors() {
        return objectors;
    }

    public List<ObjectionComment> getComments() {
        return comments;
    }

    public String getCommentId() {
        return commentId;
    }

    public String getNr() {
        return nr;
    }

    public void setNr(String nr) {
        this.nr = nr;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Date getLodged() {
        return lodged;
    }

    public void setLodged(Date lodged) {
        this.lodged = lodged;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Date getResolved() {
        return resolved;
    }

    public void setResolved(Date resolved) {
        this.resolved = resolved;
    }

    public String getResolution() {
        return resolution;
    }

    public void setResolution(String resolution) {
        this.resolution = resolution;
    }

    public String getAuthority() {
        return authority;
    }

    public void setAuthority(String authority) {
        this.authority = authority;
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

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }

    public String getLateDecision() {
        return lateDecision;
    }

    public void setLateDecision(String lateDecision) {
        this.lateDecision = lateDecision;
    }

    public String getLateReason() {
        return lateReason;
    }

    public void setLateReason(String lateReason) {
        this.lateReason = lateReason;
    }
}
