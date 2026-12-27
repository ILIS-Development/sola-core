package org.sola.web;

import jakarta.ejb.EJB;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.Serializable;
import org.sola.services.ejb.application.businesslogic.ApplicationEJBLocal;
import org.sola.common.RolesConstants;
import org.sola.services.ejb.application.repository.entities.Application;
import org.sola.services.ejb.application.repository.entities.ApplicationStatusType;
import org.sola.services.ejb.system.businesslogic.SystemEJBLocal;

/** One job, opened from its address: job.xhtml?id=... */
@Named
@ViewScoped
public class JobBean implements Serializable {

    @EJB
    private transient ApplicationEJBLocal applications;

    @EJB
    private transient SystemEJBLocal system;

    private String id;
    private Application job;

    public void load() throws IOException {
        job = applications.getApplication(id);
        if (job == null) {
            // The same answer whether the job does not exist or the user is not cleared to see it
            FacesContext faces = FacesContext.getCurrentInstance();
            faces.getExternalContext().responseSendError(HttpServletResponse.SC_NOT_FOUND, "Job not found");
            faces.responseComplete();
        }
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public boolean isEditable() {
        return job != null && ApplicationStatusType.LODGED.equals(job.getStatusCode())
                && FacesContext.getCurrentInstance().getExternalContext().isUserInRole(RolesConstants.APPLICATION_EDIT_APPS);
    }

    public boolean isDocumentsAddable() {
        return isEditable() && DocumentAddBean.mayAdd(FacesContext.getCurrentInstance().getExternalContext());
    }

    public String removeDocument(String sourceId) {
        applications.removeDocument(id, sourceId);
        return "/job.xhtml?faces-redirect=true&id=" + id;
    }

    /** Only Registry charges fees. */
    public boolean isFeesShown() {
        return !system.isStateLand();
    }

    public Application getJob() {
        return job;
    }
}
