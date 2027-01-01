package org.sola.web;

import jakarta.ejb.EJB;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.Serializable;
import java.util.Comparator;
import java.util.List;
import org.sola.common.RolesConstants;
import org.sola.services.ejb.application.businesslogic.ApplicationEJBLocal;
import org.sola.services.ejb.application.repository.entities.Application;
import org.sola.services.ejb.application.repository.entities.ApplicationStatusType;
import org.sola.services.ejb.application.repository.entities.RequestType;
import org.sola.services.ejb.party.businesslogic.PartyEJBLocal;
import org.sola.services.ejb.party.repository.entities.GenderType;
import org.sola.services.ejb.party.repository.entities.Party;
import org.sola.services.ejb.system.businesslogic.SystemEJBLocal;

/** Creates a job (job-edit.xhtml) or changes one (job-edit.xhtml?id=...). The rules are in the server code; this page only shows the answers. */
@Named
@ViewScoped
public class JobEditBean implements Serializable {

    @EJB
    private transient ApplicationEJBLocal applications;
    @EJB
    private transient PartyEJBLocal parties;
    @EJB
    private transient SystemEJBLocal system;

    private String id;
    private JobForm form;
    private boolean registry;
    private List<RequestType> taskTypes;
    private List<Party> agents;
    private List<GenderType> genders;
    private JobForm.Line newTask = new JobForm.Line();
    private JobForm.Line newProperty = new JobForm.Line();
    private String propertySearch;

    public void load() throws IOException {
        FacesContext faces = FacesContext.getCurrentInstance();
        if (form != null) {
            return;
        }
        if (!faces.getExternalContext().isUserInRole(id == null ? RolesConstants.APPLICATION_CREATE_APPS : RolesConstants.APPLICATION_EDIT_APPS)) {
            refuse(faces, HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        Application job = id == null ? new Application() : applications.getApplication(id);
        if (job == null) {
            refuse(faces, HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        if (id != null && !ApplicationStatusType.LODGED.equals(job.getStatusCode())) {
            refuse(faces, HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        form = JobForm.of(job);
        registry = !system.isStateLand();
        taskTypes = applications.getRequestTypes(Labels.LANGUAGE).stream().filter(type -> "c".equals(type.getStatus())).toList();
        agents = parties.getAgents();
        genders = parties.getGenderTypes(Labels.LANGUAGE);
    }

    private static void refuse(FacesContext faces, int status) throws IOException {
        faces.getExternalContext().responseSendError(status, null);
        faces.responseComplete();
    }

    public void addTask() {
        if (newTask.getTask() == null) {
            problem("Choose a task first.");
            return;
        }
        form.getTasks().add(newTask);
        newTask = new JobForm.Line();
    }

    public void removeTask(JobForm.Line line) {
        if (!line.isSaved()) {
            form.getTasks().remove(line);
        }
    }

    public void addProperty() {
        if (newProperty.getFirstPart() == null || newProperty.getLastPart() == null) {
            problem("Fill in both parts of the property name.");
            return;
        }
        form.getProperties().add(newProperty);
        newProperty = new JobForm.Line();
    }

    public void removeProperty(JobForm.Line line) {
        form.getProperties().remove(line);
    }

    public String save() {
        // A task or property that is filled in but not added yet belongs to the job too
        if (newTask.getTask() != null) {
            addTask();
        }
        if (newProperty.getFirstPart() != null || newProperty.getLastPart() != null) {
            addProperty();
            if (newProperty.getFirstPart() != null || newProperty.getLastPart() != null) {
                return null;
            }
        }
        try {
            Application job = id == null ? new Application() : applications.getApplication(id);
            if (job == null || id != null && form.isOutOfDate(job)) {
                problem(Problems.CHANGED);
                return null;
            }
            form.copyTo(job);
            job = id == null ? applications.createApplication(job, Labels.LANGUAGE) : applications.saveApplication(job, Labels.LANGUAGE);
            return "/job.xhtml?faces-redirect=true&id=" + job.getId();
        } catch (RuntimeException ex) {
            problem(Problems.explain(ex));
            return null;
        }
    }

    private static void problem(String text) {
        FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(FacesMessage.SEVERITY_ERROR, text, null));
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    /** The properties to show. In a long list those not saved yet come first, as they would otherwise be out of sight on the last page. */
    public List<JobForm.Line> getProperties() {
        if (!isManyProperties()) {
            return form.getProperties();
        }
        return form.getProperties().stream().filter(line -> !line.isSaved() || TaskPage.matches(Labels.fullName(line.getFirstPart(), line.getLastPart()), propertySearch))
                .sorted(Comparator.comparing(JobForm.Line::isSaved)).toList();
    }

    public boolean isManyProperties() {
        return form != null && form.getProperties().size() > TaskPage.LONG_LIST;
    }

    public String getPropertySearch() {
        return propertySearch;
    }

    public void setPropertySearch(String propertySearch) {
        this.propertySearch = propertySearch;
    }

    public JobForm getForm() {
        return form;
    }

    public boolean isRegistry() {
        return registry;
    }

    public List<RequestType> getTaskTypes() {
        return taskTypes;
    }

    public List<Party> getAgents() {
        return agents;
    }

    public List<GenderType> getGenders() {
        return genders;
    }

    public JobForm.Line getNewTask() {
        return newTask;
    }

    public JobForm.Line getNewProperty() {
        return newProperty;
    }
}
