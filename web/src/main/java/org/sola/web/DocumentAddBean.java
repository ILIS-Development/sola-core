package org.sola.web;

import jakarta.ejb.EJB;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.ExternalContext;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;
import java.io.IOException;
import java.io.InputStream;
import java.io.Serializable;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.sola.common.RolesConstants;
import org.sola.services.ejb.application.businesslogic.ApplicationEJBLocal;
import org.sola.services.ejb.application.repository.entities.Application;
import org.sola.services.ejb.application.repository.entities.ApplicationStatusType;
import org.sola.services.ejb.source.businesslogic.SourceEJBLocal;
import org.sola.services.ejb.source.repository.entities.Source;
import org.sola.services.ejb.source.repository.entities.SourceType;

/** Adds a document to a job: document-add.xhtml?id=(job). */
@Named
@ViewScoped
public class DocumentAddBean implements Serializable {

    @EJB
    private transient ApplicationEJBLocal applications;
    @EJB
    private transient SourceEJBLocal sources;

    private String id;
    private String nr;
    private List<SourceType> types;
    private Map<String, String> classifications;
    private String type;
    private Date date;
    private String reference;
    private String description;
    private String classification;
    private transient Part file;

    public void load() throws IOException {
        if (nr != null) {
            return;
        }
        FacesContext faces = FacesContext.getCurrentInstance();
        ExternalContext external = faces.getExternalContext();
        Application job = mayAdd(external) ? applications.getApplication(id) : null;
        if (job == null || !ApplicationStatusType.LODGED.equals(job.getStatusCode())) {
            external.responseSendError(mayAdd(external) && job == null ? HttpServletResponse.SC_NOT_FOUND : HttpServletResponse.SC_FORBIDDEN, null);
            faces.responseComplete();
            return;
        }
        nr = job.getNr();
        types = sources.getSourceTypes(Labels.LANGUAGE).stream().filter(item -> "c".equals(item.getStatus())).toList();
        classifications = classificationsFor(external);
    }

    static boolean mayAdd(ExternalContext external) {
        return external.isUserInRole(RolesConstants.APPLICATION_EDIT_APPS) && external.isUserInRole(RolesConstants.SOURCE_SAVE);
    }

    /** The levels the user may give: none without the role to classify, and none above their own, or they would lock themselves out. */
    private static Map<String, String> classificationsFor(ExternalContext external) {
        Map<String, String> result = new LinkedHashMap<>();
        if (!external.isUserInRole(RolesConstants.CLASSIFICATION_CHANGE_CLASS)) {
            return result;
        }
        Map<String, String> levels = new LinkedHashMap<>();
        levels.put("Top secret", RolesConstants.CLASSIFICATION_TOPSECRET);
        levels.put("Secret", RolesConstants.CLASSIFICATION_SECRET);
        levels.put("Confidential", RolesConstants.CLASSIFICATION_CONFIDENTIAL);
        levels.put("Restricted", RolesConstants.CLASSIFICATION_RESTRICTED);
        boolean cleared = false;
        for (Map.Entry<String, String> level : levels.entrySet()) {
            cleared = cleared || external.isUserInRole(level.getValue());
            if (cleared) {
                result.put(level.getKey(), level.getValue());
            }
        }
        return result;
    }

    public String save() throws IOException {
        if (classification != null && !classifications.containsValue(classification)) {
            return null;
        }
        Source source = new Source();
        source.setTypeCode(type);
        source.setRecordation(date);
        source.setReferenceNr(reference);
        source.setDescription(description);
        source.setClassificationCode(classification);
        boolean hasFile = file != null && file.getSize() > 0;
        try {
            byte[] contents = null;
            if (hasFile) {
                try (InputStream in = file.getInputStream()) {
                    contents = in.readAllBytes();
                }
            }
            applications.addDocument(id, source, hasFile ? file.getSubmittedFileName() : null, contents);
            return "/job.xhtml?faces-redirect=true&id=" + id;
        } catch (RuntimeException ex) {
            FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(FacesMessage.SEVERITY_ERROR, Problems.explain(ex), null));
            return null;
        }
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getNr() {
        return nr;
    }

    public List<SourceType> getTypes() {
        return types;
    }

    public Map<String, String> getClassifications() {
        return classifications;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public Date getDate() {
        return date;
    }

    public void setDate(Date date) {
        this.date = date;
    }

    public String getReference() {
        return reference;
    }

    public void setReference(String reference) {
        this.reference = reference;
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

    public Part getFile() {
        return file;
    }

    public void setFile(Part file) {
        this.file = file;
    }
}
