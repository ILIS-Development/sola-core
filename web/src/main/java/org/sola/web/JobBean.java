package org.sola.web;

import jakarta.faces.application.FacesMessage;
import jakarta.ejb.EJB;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.Serializable;
import java.util.List;
import java.util.Map;
import org.sola.services.ejb.application.businesslogic.ApplicationEJBLocal;
import org.sola.services.ejb.application.businesslogic.InfoRequestEJBLocal;
import org.sola.services.ejb.application.businesslogic.PropertyFinderEJBLocal;
import org.sola.services.ejb.application.businesslogic.WorkflowEJBLocal;
import org.sola.common.RolesConstants;
import org.sola.services.ejb.application.repository.entities.Application;
import org.sola.services.ejb.application.repository.entities.ApplicationProperty;
import org.sola.services.ejb.application.repository.entities.ApplicationStatusType;
import org.sola.services.ejb.application.repository.entities.InfoRequest;
import org.sola.services.ejb.application.repository.entities.Service;
import org.sola.services.ejb.system.businesslogic.SystemEJBLocal;

/** One job, opened from its address: job.xhtml?id=... */
@Named
@ViewScoped
public class JobBean implements Serializable {

    @EJB
    private transient ApplicationEJBLocal applications;

    @EJB
    private transient InfoRequestEJBLocal requests;

    @EJB
    private transient SystemEJBLocal system;

    @EJB
    private transient WorkflowEJBLocal workflow;

    @EJB
    private transient PropertyFinderEJBLocal finder;

    /** The tasks that have a page here, and that page. */
    private static final Map<String, String> PAGES = Map.of(RolesConstants.SERVICE_START_NOTIFY, "/notify-list",
            RolesConstants.SERVICE_START_OBJECTIONS, "/objection-list", RolesConstants.SERVICE_START_PUBLIC_DISPLAY, "/display-list",
            RolesConstants.SERVICE_START_VALUATION, "/valuation-list");

    private String id;
    private Application job;
    private List<InfoRequest> requestList;
    private String propertySearch;
    private Map<String, String> propertyIds = Map.of();

    public void load() throws IOException {
        job = applications.getApplication(id);
        if (job == null) {
            // The same answer whether the job does not exist or the user is not cleared to see it
            FacesContext faces = FacesContext.getCurrentInstance();
            faces.getExternalContext().responseSendError(HttpServletResponse.SC_NOT_FOUND, "Job not found");
            faces.responseComplete();
            return;
        }
        requestList = requests.getRequests(id);
        propertyIds = PropertyValuationsBean.mayLook() ? finder.getPropertiesOfLines(id) : Map.of();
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

    public String pageOf(Service task) {
        return PAGES.get(task.getRequestTypeCode());
    }

    /** What may be done with a task, as in the desktop screens. The server checks it again. */
    private boolean isActionable(Service task, String role, String... statuses) {
        return pageOf(task) != null && ApplicationStatusType.LODGED.equals(job.getStatusCode()) && job.getAssigneeId() != null
                && List.of(statuses).contains(task.getStatusCode()) && TaskPage.external().isUserInRole(role);
    }

    public boolean isStartable(Service task) {
        return isActionable(task, RolesConstants.APPLICATION_SERVICE_START, "lodged") && TaskPage.external().isUserInRole(task.getRequestTypeCode());
    }

    public boolean isCompletable(Service task) {
        return isActionable(task, RolesConstants.APPLICATION_SERVICE_COMPLETE, "pending");
    }

    public boolean isReopenable(Service task) {
        return isActionable(task, RolesConstants.APPLICATION_SERVICE_REVERT, "completed");
    }

    public boolean isAssignable() {
        return job != null && job.getAssigneeId() == null && ApplicationStatusType.LODGED.equals(job.getStatusCode())
                && TaskPage.external().isUserInRole(RolesConstants.APPLICATION_ASSIGN_TO_YOURSELF);
    }

    public String assignToMe() {
        return act(() -> workflow.assignToMe(id, Labels.LANGUAGE));
    }

    public String start(Service task) {
        return TaskPage.attempt(() -> {
            warn(workflow.startTask(id, task.getId(), Labels.LANGUAGE));
            return pageOf(task) + ".xhtml?faces-redirect=true&task=" + task.getId();
        });
    }

    public String complete(Service task) {
        return act(() -> warn(workflow.completeTask(id, task.getId(), Labels.LANGUAGE)));
    }

    public String reopen(Service task) {
        return act(() -> warn(workflow.reopenTask(id, task.getId(), Labels.LANGUAGE)));
    }

    /** Business rules that were not met, but did not stop the action. */
    private static void warn(List<String> warnings) {
        warnings.forEach(warning -> TaskPage.tell(FacesMessage.SEVERITY_WARN, warning));
    }

    private String act(Runnable action) {
        return TaskPage.attempt(() -> {
            action.run();
            return "/job.xhtml?faces-redirect=true&id=" + id;
        });
    }

    /** Only Registry charges fees. */
    public boolean isFeesShown() {
        return !system.isStateLand();
    }

    public boolean isAskable() {
        return job != null && requests.isJobAskable(id);
    }

    public List<InfoRequest> getRequests() {
        return requestList;
    }

    /** The job's properties, or only those with the text searched for in their reference. */
    public List<ApplicationProperty> getProperties() {
        return job == null ? List.of() : job.getPropertyList().stream()
                .filter(property -> TaskPage.matches(Labels.fullName(property.getNameFirstpart(), property.getNameLastpart()), propertySearch)).toList();
    }

    public boolean isManyProperties() {
        return job != null && job.getPropertyList().size() > TaskPage.LONG_LIST;
    }

    /** The property record of a line, if there is one this user may see. */
    public String propertyIdOf(ApplicationProperty line) {
        return propertyIds.get(line.getId());
    }

    public boolean isValuationsShown() {
        return PropertyValuationsBean.mayLook();
    }

    public String getPropertySearch() {
        return propertySearch;
    }

    public void setPropertySearch(String propertySearch) {
        this.propertySearch = propertySearch;
    }

    public Application getJob() {
        return job;
    }
}
