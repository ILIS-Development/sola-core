package org.sola.web;

import jakarta.annotation.PostConstruct;
import jakarta.ejb.EJB;
import jakarta.faces.context.ExternalContext;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import java.io.Serializable;
import java.util.Date;
import java.util.List;
import org.sola.common.DateUtility;
import org.sola.common.RolesConstants;
import org.sola.services.ejb.search.businesslogic.SearchEJBLocal;
import org.sola.services.ejb.search.repository.entities.ApplicationSearchParams;
import org.sola.services.ejb.search.repository.entities.ApplicationSearchResult;

/** The first page after login: the jobs assigned to the user, and the job search. The server checks every permission again itself. */
@Named
@ViewScoped
public class JobsBean implements Serializable {

    @EJB
    private transient SearchEJBLocal search;

    private String nr;
    private String contactPerson;
    private String agent;
    private String description;
    private Date fromDate;
    private Date toDate;
    private List<ApplicationSearchResult> assigned;
    private List<ApplicationSearchResult> found;
    private boolean canSearch;
    private boolean canCreate;

    @PostConstruct
    void load() {
        ExternalContext external = FacesContext.getCurrentInstance().getExternalContext();
        canCreate = external.isUserInRole(RolesConstants.APPLICATION_CREATE_APPS);
        canSearch = external.isUserInRole(RolesConstants.APPLICATION_VIEW_APPS);
        if (external.isUserInRole(RolesConstants.DASHBOARD_VIEW_ASSIGNED_APPS)) {
            assigned = search.getAssignedJobs(Labels.LANGUAGE);
        }
    }

    public void find() {
        ApplicationSearchParams params = new ApplicationSearchParams();
        params.setLocale(Labels.LANGUAGE);
        params.setNr(nr);
        params.setContactPerson(contactPerson);
        params.setAgent(agent);
        params.setDescription(description);
        params.setFromDate(fromDate);
        params.setToDate(toDate == null ? null : DateUtility.maximizeDate(toDate));
        found = search.searchApplications(params);
    }

    public boolean isCanCreate() {
        return canCreate;
    }

    public boolean isCanSearch() {
        return canSearch;
    }

    public List<ApplicationSearchResult> getAssigned() {
        return assigned;
    }

    public List<ApplicationSearchResult> getFound() {
        return found;
    }

    public String getNr() {
        return nr;
    }

    public void setNr(String nr) {
        this.nr = nr;
    }

    public String getContactPerson() {
        return contactPerson;
    }

    public void setContactPerson(String contactPerson) {
        this.contactPerson = contactPerson;
    }

    public String getAgent() {
        return agent;
    }

    public void setAgent(String agent) {
        this.agent = agent;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Date getFromDate() {
        return fromDate;
    }

    public void setFromDate(Date fromDate) {
        this.fromDate = fromDate;
    }

    public Date getToDate() {
        return toDate;
    }

    public void setToDate(Date toDate) {
        this.toDate = toDate;
    }
}
