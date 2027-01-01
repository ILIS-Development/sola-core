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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.sola.common.RolesConstants;
import org.sola.services.ejb.administrative.repository.entities.BaUnitBasic;
import org.sola.services.ejb.application.businesslogic.InfoRequestEJBLocal;
import org.sola.services.ejb.application.businesslogic.ObjectionDetails;
import org.sola.services.ejb.application.businesslogic.PropertyFinderEJBLocal;
import org.sola.services.ejb.application.businesslogic.WorkflowEJB;
import org.sola.services.ejb.application.repository.entities.Application;
import org.sola.services.ejb.application.repository.entities.Authority;
import org.sola.services.ejb.application.repository.entities.Holding;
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
    @EJB
    private transient PropertyFinderEJBLocal finder;
    @Inject
    private Labels labels;

    private boolean loaded;
    private int version;
    private PersonChoice person;
    private List<ObjectionStatus> statuses;
    private List<Authority> authorities;
    private final Map<String, SelectItem> propertyItems = new LinkedHashMap<>();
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
    private String property;
    private String savedProperty;
    private String severalProperties;
    private boolean manyProperties;
    private String propertySearch;
    private String searchResult;
    private String from;
    private String startProperty;
    private String objector;
    private List<Party> fromObjectors = List.of();
    private List<Holding> rightHolders = List.of();
    private Map<String, List<Holding>> otherProperties = Map.of();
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
        List<SelectItem> all = propertyItems(linked);
        manyProperties = all.size() > LONG_LIST;
        Set<String> chosen = linked == null ? Set.of() : linked.stream().map(BaUnitBasic::getId).collect(Collectors.toSet());
        all.stream().filter(item -> !manyProperties || item.getValue().equals(startProperty) || chosen.contains((String) item.getValue()))
                .forEach(item -> propertyItems.put((String) item.getValue(), item));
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
            if (linked != null && linked.size() > 1) {
                // Recorded in SOLA before, where an objection could be about several
                severalProperties = labels.properties(linked);
            } else if (linked != null && !linked.isEmpty()) {
                property = savedProperty = linked.get(0).getId();
            }
            documents = attached == null ? documents : attached.stream().filter(item -> !item.isRedacted()).map(Source::getId).toArray(String[]::new);
            objectors = objection.getPartyList() == null ? List.of() : objection.getPartyList();
            comments = objection.getCommentList() == null ? List.of()
                    : objection.getCommentList().stream().sorted(Comparator.comparing(ObjectionComment::getCommentDate)).toList();
        }
        if (objection == null) {
            loadNew();
        }
        loadRightHolders();
        loadOtherProperties();
        loaded = true;
    }

    /** A new objection starts with the property it was opened for, or the job's only one. It can take its objectors from another objection. */
    private void loadNew() {
        if (from != null) {
            Objection other = workflow.getObjection(getTask(), from);
            List<Party> people = other == null || other.getPartyList() == null ? List.of() : other.getPartyList();
            fromObjectors = people.stream().filter(item -> !item.isRedacted()).toList();
        }
        property = startProperty;
        if (property != null && !propertyItems.containsKey(property)) {
            List<Holding> known = fromObjectors.stream().flatMap(item -> finder.getHoldings(item.getId(), getTask(), Labels.LANGUAGE).stream())
                    .filter(item -> item.getPropertyId().equals(property)).toList();
            if (known.isEmpty()) {
                property = null;
            } else {
                propertyItems.put(property, new SelectItem(property, known.get(0).getProperty()));
            }
        }
        if (property == null && !manyProperties && propertyItems.size() == 1) {
            property = propertyItems.keySet().iterator().next();
        }
    }

    /** Who owns a property, and what else people have, is only for those who work on objections or may search properties. */
    public boolean isLooking() {
        return external().isUserInRole(RolesConstants.SERVICE_START_OBJECTIONS) || external().isUserInRole(RolesConstants.ADMINISTRATIVE_BA_UNIT_SEARCH);
    }

    private void loadRightHolders() {
        rightHolders = property == null || !isLooking() ? List.of() : finder.getRightHolders(property, Labels.LANGUAGE);
    }

    private void loadOtherProperties() {
        if (getId() == null || !isLooking()) {
            return;
        }
        Map<String, List<Holding>> others = new LinkedHashMap<>();
        objectors.stream().filter(item -> !item.isRedacted()).forEach(item -> others.put(labels.person(item), finder.getHoldings(item.getId(), getTask(), Labels.LANGUAGE).stream()
                .filter(holding -> !holding.getPropertyId().equals(savedProperty)).toList()));
        otherProperties = others;
    }

    /** Shows the right holders of the property just chosen. */
    public void chooseProperty() {
        objector = null;
        loadRightHolders();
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
            chooseProperty();
        }
    }

    public String save() {
        return attempt(() -> {
            String saved = workflow.saveObjection(getTask(), new ObjectionDetails(getId(), version, nr, status, lodged, description, resolved,
                    resolution, authority, lateDecision, lateReason, property, ticked(documents), newObjectors()));
            warnOfOthers(saved);
            ObjectionPeriod now = workflow.getObjectionPeriod(getTask(), RolesConstants.SERVICE_START_OBJECTIONS);
            if (now != null && now.isLate(lodged) && lateDecision == null) {
                tell(FacesMessage.SEVERITY_WARN, "This objection is late: objections closed on " + day(now.getClosingDate())
                        + ". It is saved. Under Late objection, accept or decline it and give the reason.");
            }
            return here(saved);
        });
    }

    private Set<String> newObjectors() {
        Set<String> people = fromObjectors.stream().map(Party::getId).collect(Collectors.toCollection(HashSet::new));
        if (objector != null) {
            people.add(objector);
        }
        return people;
    }

    /** More than one objection about a property is possible, as of an owner and a tenant, but may be a mistake. */
    private void warnOfOthers(String saved) {
        List<String> others = property == null || property.equals(savedProperty) ? List.of() : finder.getOtherObjections(getTask(), property, saved);
        if (!others.isEmpty()) {
            tell(FacesMessage.SEVERITY_WARN, "There is another objection about this property: "
                    + others.stream().map(nr -> nr.isEmpty() ? "one without reference" : nr).collect(Collectors.joining(", ")) + ". Both are kept.");
        }
    }

    public String addRightHolder(String partyId) {
        return attempt(() -> {
            workflow.addObjector(getTask(), getId(), partyId, null);
            return here(getId());
        });
    }

    /** Whether this right holder can be made an objector with one press. */
    public boolean isAddable(Holding holder) {
        return isWorkable() && getId() != null && property != null && property.equals(savedProperty) && holder.getPartyId() != null
                && objectors.stream().noneMatch(item -> item.getId().equals(holder.getPartyId()));
    }

    private String here(String objectionId) {
        return page("objection") + "&id=" + objectionId;
    }

    /** The job has too many properties to choose from a list, so they are searched for. */
    public boolean isManyProperties() {
        return manyProperties;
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
        return List.copyOf(propertyItems.values());
    }

    /** The right holders to choose the objector of a new objection from. */
    public List<SelectItem> getObjectorItems() {
        Map<String, SelectItem> items = new LinkedHashMap<>();
        rightHolders.stream().filter(item -> item.getPartyId() != null).forEach(item -> items.putIfAbsent(item.getPartyId(), new SelectItem(item.getPartyId(), item.getPerson() + ", " + item.getRight())));
        return List.copyOf(items.values());
    }

    public String getFromNames() {
        return fromObjectors.isEmpty() ? null : labels.people(fromObjectors);
    }

    public List<Holding> getRightHolders() {
        return rightHolders;
    }

    public List<Map.Entry<String, List<Holding>>> getOtherProperties() {
        return List.copyOf(otherProperties.entrySet());
    }

    public String getSeveralProperties() {
        return severalProperties;
    }

    public String getSearchResult() {
        return searchResult;
    }

    public String getPropertySearch() {
        return propertySearch;
    }

    public void setPropertySearch(String propertySearch) {
        this.propertySearch = propertySearch;
    }

    public String getFrom() {
        return from;
    }

    public void setFrom(String from) {
        this.from = from;
    }

    public String getStartProperty() {
        return startProperty;
    }

    public void setStartProperty(String startProperty) {
        this.startProperty = startProperty;
    }

    public String getObjector() {
        return objector;
    }

    public void setObjector(String objector) {
        this.objector = objector;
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

    public String getProperty() {
        return property;
    }

    public void setProperty(String property) {
        this.property = property;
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
