package org.sola.web;

import jakarta.ejb.EJB;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.ExternalContext;
import jakarta.faces.context.FacesContext;
import jakarta.faces.model.SelectItem;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.Serializable;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.sola.services.ejb.administrative.repository.entities.BaUnitBasic;
import org.sola.services.ejb.application.businesslogic.WorkflowEJBLocal;
import org.sola.services.ejb.application.repository.entities.Application;
import org.sola.services.ejb.application.repository.entities.ObjectionPeriod;
import org.sola.services.ejb.source.repository.entities.Source;

/** What the pages of a task share. They are opened as page.xhtml?task=(task), and with &amp;id= for one record of it. */
public abstract class TaskPage implements Serializable {

    @EJB
    protected transient WorkflowEJBLocal workflow;

    /** With more properties than this, lists come in pages with a search, and only the chosen ones are offered to tick. */
    static final int LONG_LIST = 50;
    /** How many a search adds at most. */
    static final int FOUND = 20;

    private final String type;
    private String task;
    private String id;
    private String jobId;
    private String jobNr;
    private boolean workable;
    private PeriodForm period;

    TaskPage(String type) {
        this.type = type;
    }

    /** Loads the job. Gives null, after sending "not found", if the user may not see it. */
    Application open() throws IOException {
        Application job = workflow.getJobOfTask(task, type);
        if (job == null) {
            refuse(HttpServletResponse.SC_NOT_FOUND);
            return null;
        }
        jobId = job.getId();
        jobNr = job.getNr();
        workable = workflow.isWorkable(job, task);
        period = new PeriodForm(workflow.getObjectionPeriod(task, type), workflow.getObjectionPeriodTypes(Labels.LANGUAGE));
        return job;
    }

    /** The same answer whether something does not exist or the user is not cleared to see it. */
    static void refuse(int status) throws IOException {
        FacesContext faces = FacesContext.getCurrentInstance();
        faces.getExternalContext().responseSendError(status, null);
        faces.responseComplete();
    }

    static ExternalContext external() {
        return FacesContext.getCurrentInstance().getExternalContext();
    }

    /** Runs an action and goes to the page it gives; if a rule stops it, stays here and says why. */
    static String attempt(java.util.function.Supplier<String> action) {
        try {
            return action.get();
        } catch (RuntimeException ex) {
            FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(FacesMessage.SEVERITY_ERROR, Problems.explain(ex), null));
            return null;
        }
    }

    static void tell(String text) {
        tell(FacesMessage.SEVERITY_INFO, text);
    }

    static void tell(FacesMessage.Severity severity, String text) {
        external().getFlash().setKeepMessages(true);
        FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(severity, text, null));
    }

    /** For a message on this page only, when it is not left. */
    static void say(FacesMessage.Severity severity, String text) {
        FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(severity, text, null));
    }

    /** A date as the pages show it. */
    static String day(Date date) {
        return DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH).format(Instant.ofEpochMilli(date.getTime()).atZone(ZoneId.systemDefault()));
    }

    /** Saves the objection period and shows the page again. */
    public String savePeriod() {
        return attempt(() -> {
            ObjectionPeriod saved = workflow.saveObjectionPeriod(task, type, period.details());
            tell(saved == null ? "The job has no objection period now." : "Objections can be lodged up to and including " + day(saved.getClosingDate()) + ".");
            return page(FacesContext.getCurrentInstance().getViewRoot().getViewId().replaceAll("^/|\\.xhtml$", ""));
        });
    }

    public PeriodForm getPeriod() {
        return period;
    }

    String page(String name) {
        return "/" + name + ".xhtml?faces-redirect=true&task=" + task;
    }

    /** The properties to tick: those of the job, and any linked already. */
    List<SelectItem> propertyItems(List<BaUnitBasic> linked) {
        Map<String, SelectItem> items = new LinkedHashMap<>();
        List<BaUnitBasic> all = new ArrayList<>(linked == null ? List.of() : linked);
        all.addAll(workflow.getJobProperties(jobId));
        all.forEach(property -> items.put(property.getId(), new SelectItem(property.getId(), Labels.propertyName(property))));
        return items.values().stream().sorted((a, b) -> a.getLabel().compareTo(b.getLabel())).toList();
    }

    /** Whether a reference has the text in it; spaces and capitals make no difference at the ends. */
    static boolean matches(String reference, String text) {
        return text == null || reference.toLowerCase(Locale.ENGLISH).contains(text.trim().toLowerCase(Locale.ENGLISH));
    }

    /** The documents to tick: those of the job, and any linked already. */
    static List<SelectItem> documentItems(Application job, List<Source> linked, Labels labels) {
        Map<String, SelectItem> items = new LinkedHashMap<>();
        List<Source> all = new ArrayList<>(linked == null ? List.of() : linked);
        all.addAll(job.getSourceList() == null ? List.of() : job.getSourceList());
        all.stream().filter(document -> !document.isRedacted()).forEach(document -> items.put(document.getId(), new SelectItem(document.getId(),
                labels.document(document.getTypeCode()) + " " + document.getLaNr() + (document.getDescription() == null ? "" : ", " + document.getDescription()))));
        return List.copyOf(items.values());
    }

    static Set<String> ticked(String[] ids) {
        return ids == null ? Set.of() : Arrays.stream(ids).collect(Collectors.toSet());
    }

    public String getTask() {
        return task;
    }

    public void setTask(String task) {
        this.task = task;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getJobId() {
        return jobId;
    }

    public String getJobNr() {
        return jobNr;
    }

    public boolean isWorkable() {
        return workable;
    }
}
