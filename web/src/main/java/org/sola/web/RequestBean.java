package org.sola.web;

import jakarta.ejb.EJB;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.model.SelectItem;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import org.sola.common.RolesConstants;
import org.sola.services.ejb.application.businesslogic.ApplicationEJBLocal;
import org.sola.services.ejb.application.businesslogic.EmailDetails;
import org.sola.services.ejb.application.businesslogic.InfoRequestDetails;
import org.sola.services.ejb.application.businesslogic.InfoRequestEJBLocal;
import org.sola.services.ejb.application.businesslogic.TemplateUse;
import org.sola.services.ejb.application.businesslogic.WorkflowEJBLocal;
import org.sola.services.ejb.application.repository.entities.Application;
import org.sola.services.ejb.application.repository.entities.InfoRequest;
import org.sola.services.ejb.application.repository.entities.InfoRequestType;
import org.sola.services.ejb.application.repository.entities.NotifyMethod;
import org.sola.services.ejb.application.repository.entities.Objection;
import org.sola.services.ejb.application.repository.entities.ObjectionPeriod;
import org.sola.services.ejb.party.repository.entities.Party;

/** Asking for information: request.xhtml?job=... about a job, or ?task=...&amp;objection=... about an objection. With ?id=... one that was asked. */
@Named
@ViewScoped
public class RequestBean implements Serializable {

    @EJB
    private transient InfoRequestEJBLocal requests;
    @EJB
    private transient WorkflowEJBLocal workflow;
    @EJB
    private transient ApplicationEJBLocal applications;
    @Inject
    private Labels labels;

    private String job;
    private String task;
    private String objection;
    private String id;
    private String jobNr;
    private String objectionNr;
    private InfoRequest request;
    private boolean workable;
    private boolean lapsable;
    private List<SelectItem> people;
    private List<InfoRequestType> types;
    private List<SelectItem> means;
    private List<SelectItem> documents;
    private boolean emailOn;
    private EmailForm email;
    private String person;
    private String type;
    private String method;
    private String address;
    private String text;
    private Date replyBy;
    private String reply;

    public void load() throws IOException {
        if (id != null) {
            request = requests.getRequest(id);
            if (request == null) {
                TaskPage.refuse(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            job = request.getApplicationId();
            task = request.getTaskId();
            objection = request.getObjectionId();
            jobNr = request.getJobNr();
            objectionNr = request.getObjectionNr();
            workable = requests.isWorkable(request);
            lapsable = requests.isLapsable(request);
            replyBy = request.getReplyBy();
            return;
        }
        Application about = objection == null ? applications.getApplication(job) : workflow.getJobOfTask(task, RolesConstants.SERVICE_START_OBJECTIONS);
        Objection one = objection == null || about == null ? null : workflow.getObjection(task, objection);
        if (about == null || objection != null && one == null) {
            TaskPage.refuse(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        if (objection == null ? !requests.isJobAskable(job) : !workflow.isWorkable(about, task)) {
            TaskPage.refuse(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        job = about.getId();
        jobNr = about.getNr();
        objectionNr = one == null ? null : one.getNr();
        List<Party> all = requests.getPeople(job, task, objection);
        people = all.stream().map(item -> new SelectItem(item.getId(), labels.person(item) + (item.getEmail() == null ? ", no email address" : ", " + item.getEmail()))).toList();
        person = all.size() == 1 ? all.get(0).getId() : null;
        types = requests.getTypes(Labels.LANGUAGE).stream().filter(item -> "c".equals(item.getStatus())).toList();
        emailOn = workflow.isEmailOn();
        means = workflow.getNoticeMeans(Labels.LANGUAGE).stream().filter(item -> "c".equals(item.getStatus()))
                .map(item -> new SelectItem(item.getCode(), item.getDisplayValue() + (emailOn && NotifyMethod.EMAIL.equals(item.getCode()) ? ", sent from here" : ""))).toList();
        method = emailOn ? NotifyMethod.EMAIL : null;
        documents = TaskPage.documentItems(about, null, labels);
        TemplateUse use = objection == null ? TemplateUse.JOB : TemplateUse.OBJECTION;
        email = new EmailForm(use, workflow.getEmailTemplates(use, Labels.LANGUAGE));
        email.useOnlyOne();
    }

    /** Fills in the usual time to reply of the kind of request, if it has one. */
    public void typeChosen() {
        types.stream().filter(item -> item.getCode().equals(type) && item.getPeriodLength() != null).findFirst().ifPresent(item -> {
            LocalDate today = LocalDate.now(ZoneId.systemDefault());
            LocalDate last = ObjectionPeriod.MONTH.equals(item.getLengthUnit()) ? today.plusMonths(item.getPeriodLength()) : today.plusDays(item.getPeriodLength());
            replyBy = Date.from(last.atStartOfDay(ZoneId.systemDefault()).toInstant());
        });
    }

    public String ask() {
        return TaskPage.attempt(() -> {
            if (replyBy == null) {
                typeChosen();
            }
            boolean sent = emailOn && NotifyMethod.EMAIL.equals(method);
            requests.ask(new InfoRequestDetails(job, task, objection, person, type, method, address, text, replyBy,
                    new EmailDetails(email.getSubject(), email.getMessage(), email.getAttachment())), Labels.LANGUAGE);
            TaskPage.tell((sent ? "The email will be sent shortly. " : "The request is recorded. ")
                    + (objection == null ? "The job is on hold" : "The objection is waiting") + " for the reply, until " + TaskPage.day(replyBy) + ".");
            return back();
        });
    }

    public String answer() {
        return TaskPage.attempt(() -> {
            requests.answer(id, request.getRowVersion(), reply, Labels.LANGUAGE);
            TaskPage.tell("The reply is recorded." + (objection == null ? " The job goes on: documents can be added now." : ""));
            return back();
        });
    }

    public String cancel() {
        return TaskPage.attempt(() -> {
            requests.cancel(id, request.getRowVersion(), Labels.LANGUAGE);
            TaskPage.tell("The request is cancelled." + (objection == null ? " The job goes on." : ""));
            return back();
        });
    }

    public String changeReplyBy() {
        return TaskPage.attempt(() -> {
            requests.changeReplyBy(id, request.getRowVersion(), replyBy);
            TaskPage.tell("The last day to reply is now " + TaskPage.day(replyBy) + ". The person is not told from here.");
            return "/request.xhtml?faces-redirect=true&id=" + id;
        });
    }

    public String lapse() {
        return TaskPage.attempt(() -> {
            requests.lapse(id, request.getRowVersion(), Labels.LANGUAGE).forEach(warning -> TaskPage.tell(FacesMessage.SEVERITY_WARN, warning));
            TaskPage.tell(objection == null ? "The job has lapsed." : "The objection has lapsed.");
            return back();
        });
    }

    private String back() {
        return objection == null ? "/job.xhtml?faces-redirect=true&id=" + job : "/objection.xhtml?faces-redirect=true&task=" + task + "&id=" + objection;
    }

    public boolean isEmailOn() {
        return emailOn;
    }

    public boolean isWorkable() {
        return workable;
    }

    public boolean isLapsable() {
        return lapsable;
    }

    public InfoRequest getRequest() {
        return request;
    }

    public EmailForm getEmail() {
        return email;
    }

    public List<SelectItem> getPeople() {
        return people;
    }

    public List<InfoRequestType> getTypes() {
        return types;
    }

    public List<SelectItem> getMeans() {
        return means;
    }

    public List<SelectItem> getDocuments() {
        return documents;
    }

    public String getJobNr() {
        return jobNr;
    }

    public String getObjectionNr() {
        return objectionNr == null || objectionNr.isBlank() ? "without reference" : objectionNr;
    }

    public String getJob() {
        return job;
    }

    public void setJob(String job) {
        this.job = job;
    }

    public String getTask() {
        return task;
    }

    public void setTask(String task) {
        this.task = task;
    }

    public String getObjection() {
        return objection;
    }

    public void setObjection(String objection) {
        this.objection = objection;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getPerson() {
        return person;
    }

    public void setPerson(String person) {
        this.person = person;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getMethod() {
        return method;
    }

    public void setMethod(String method) {
        this.method = method;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public Date getReplyBy() {
        return replyBy;
    }

    public void setReplyBy(Date replyBy) {
        this.replyBy = replyBy;
    }

    public String getReply() {
        return reply;
    }

    public void setReply(String reply) {
        this.reply = reply;
    }
}
