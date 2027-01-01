package org.sola.web;

import jakarta.faces.model.SelectItem;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Date;
import java.util.List;
import org.sola.common.RolesConstants;
import org.sola.services.common.repository.entities.AbstractCodeEntity;
import org.sola.services.ejb.application.businesslogic.DisplayDetails;
import org.sola.services.ejb.application.repository.entities.Application;
import org.sola.services.ejb.application.repository.entities.PublicDisplayItem;
import org.sola.services.ejb.source.repository.entities.Source;

/** One public display: display.xhtml?task=...&id=..., or a new one without the id. */
@Named
@ViewScoped
public class DisplayBean extends TaskPage {

    @Inject
    private Labels labels;
    private boolean loaded;
    private int version;
    private List<SelectItem> types;
    private List<SelectItem> statuses;
    private List<SelectItem> documentItems;
    private String type;
    private String nr;
    private String place;
    private Date from;
    private Date to;
    private String status = "proposed";
    private String description;
    private String[] documents = {};
    private String heading = "New public display";

    public DisplayBean() {
        super(RolesConstants.SERVICE_START_PUBLIC_DISPLAY);
    }

    public void load() throws IOException {
        Application job = loaded ? null : open();
        if (job == null) {
            return;
        }
        PublicDisplayItem item = getId() == null ? null : workflow.getDisplay(getTask(), getId());
        if (getId() != null && item == null) {
            refuse(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        if (item == null && !isWorkable()) {
            refuse(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        List<Source> attached = item == null ? null : item.getSourceList();
        documentItems = documentItems(job, attached, labels);
        if (item != null) {
            version = item.getRowVersion();
            type = item.getTypeCode();
            nr = item.getReferenceNr();
            place = item.getPlace();
            from = item.getDisplayFrom();
            to = item.getDisplayTo();
            status = item.getStatusCode();
            description = item.getDescription();
            documents = attached == null ? documents : attached.stream().filter(source -> !source.isRedacted()).map(Source::getId).toArray(String[]::new);
            heading = labels.displayType(type) + (place == null ? "" : ", " + place);
        }
        types = choices(workflow.getDisplayTypes(Labels.LANGUAGE), type);
        statuses = choices(workflow.getDisplayStatuses(Labels.LANGUAGE), status);
        loaded = true;
    }

    /** The codes in use, and the one this display has already even if it was switched off since. */
    private static List<SelectItem> choices(List<? extends AbstractCodeEntity> codes, String now) {
        return codes.stream().filter(code -> "c".equals(code.getStatus()) || code.getCode().equals(now))
                .map(code -> new SelectItem(code.getCode(), code.getDisplayValue())).toList();
    }

    public String save() {
        return attempt(() -> {
            workflow.saveDisplay(getTask(), new DisplayDetails(getId(), version, type, nr, place, from, to, status, description, ticked(documents)));
            tell("Saved.");
            return page("display-list");
        });
    }

    public String getHeading() {
        return heading;
    }

    public List<SelectItem> getTypes() {
        return types;
    }

    public List<SelectItem> getStatuses() {
        return statuses;
    }

    public List<SelectItem> getDocumentItems() {
        return documentItems;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getNr() {
        return nr;
    }

    public void setNr(String nr) {
        this.nr = nr;
    }

    public String getPlace() {
        return place;
    }

    public void setPlace(String place) {
        this.place = place;
    }

    public Date getFrom() {
        return from;
    }

    public void setFrom(Date from) {
        this.from = from;
    }

    public Date getTo() {
        return to;
    }

    public void setTo(Date to) {
        this.to = to;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String[] getDocuments() {
        return documents;
    }

    public void setDocuments(String[] documents) {
        this.documents = documents;
    }
}
