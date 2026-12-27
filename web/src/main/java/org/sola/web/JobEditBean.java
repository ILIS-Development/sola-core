package org.sola.web;

import jakarta.ejb.EJB;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.Serializable;
import java.util.List;
import org.sola.common.RolesConstants;
import org.sola.common.SOLAException;
import org.sola.common.messaging.MessageUtility;
import org.sola.services.common.faults.FaultUtility;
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

    private static final String CHANGED = "Someone else has changed this job since you opened it. Open it again to see their changes, then make yours.";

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
                problem(CHANGED);
                return null;
            }
            form.copyTo(job);
            job = id == null ? applications.createApplication(job, Labels.LANGUAGE) : applications.saveApplication(job, Labels.LANGUAGE);
            return "/job.xhtml?faces-redirect=true&id=" + job.getId();
        } catch (RuntimeException ex) {
            problem(explain(ex));
            return null;
        }
    }

    /** The message for a rule the job does not meet. Anything unexpected is passed on, to the "something went wrong" page and the log. */
    private static String explain(RuntimeException ex) {
        if (FaultUtility.isOptimisticLocking(ex, FaultUtility.getStackTraceAsString(ex))) {
            return CHANGED;
        }
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof SOLAException && cause.getMessage() != null && cause.getMessage().startsWith("clichck")) {
                return MessageUtility.getLocalizedMessageText(cause.getMessage(), Labels.LANGUAGE);
            }
        }
        throw ex;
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
