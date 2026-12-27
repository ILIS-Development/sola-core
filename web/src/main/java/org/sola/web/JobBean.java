package org.sola.web;

import jakarta.ejb.EJB;
import jakarta.enterprise.context.RequestScoped;
import jakarta.faces.context.FacesContext;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.sola.services.ejb.application.businesslogic.ApplicationEJBLocal;
import org.sola.common.RolesConstants;
import org.sola.services.ejb.application.repository.entities.Application;
import org.sola.services.ejb.application.repository.entities.ApplicationStatusType;
import org.sola.services.ejb.system.businesslogic.SystemEJBLocal;

/** One job, opened from its address: job.xhtml?id=... */
@Named
@RequestScoped
public class JobBean {

    @EJB
    private ApplicationEJBLocal applications;

    @EJB
    private SystemEJBLocal system;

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

    /** Only Registry charges fees. */
    public boolean isFeesShown() {
        return !system.isStateLand();
    }

    public Application getJob() {
        return job;
    }
}
