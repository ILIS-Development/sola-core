package org.sola.services.ejb.application.repository.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import org.sola.services.common.repository.AccessFunctions;
import org.sola.services.common.repository.ChildEntity;
import org.sola.services.common.repository.ExternalEJB;
import org.sola.services.common.repository.entities.AbstractVersionedEntity;
import org.sola.services.ejb.party.businesslogic.PartyEJBLocal;
import org.sola.services.ejb.party.repository.entities.Party;

/** One person asked for information or corrections, about an objection or, without one, about the job itself. */
@Table(name = "info_request", schema = "application")
public class InfoRequest extends AbstractVersionedEntity {

    public static final String WAITING = "waiting";
    public static final String ANSWERED = "answered";
    public static final String LAPSED = "lapsed";
    public static final String CANCELLED = "cancelled";

    @Id
    @Column(name = "id")
    private String id;
    @Column(name = "application_id")
    private String applicationId;
    @Column(name = "objection_id")
    private String objectionId;
    @Column(name = "party_id")
    private String partyId;
    @Column(name = "type_code")
    private String typeCode;
    @Column(name = "method_code")
    private String methodCode;
    @Column(name = "asked_date")
    private Date askedDate;
    @Column(name = "address_used")
    private String addressUsed;
    @Column(name = "request")
    private String request;
    @Column(name = "reply_by")
    private Date replyBy;
    @Column(name = "status_code")
    private String statusCode;
    @Column(name = "closed_date")
    private Date closedDate;
    @Column(name = "reply")
    private String reply;
    @Column(name = "message")
    private String message;
    @Column(name = "email_id")
    private String emailId;
    @Column(name = "email_result")
    private String emailResult;
    @Column(name = "email_error")
    private String emailError;
    @Column(name = "previous_status")
    private String previousStatus;
    @Column(insertable = false, updatable = false, name = "job_nr")
    @AccessFunctions(onSelect = "(SELECT a.nr FROM application.application a WHERE a.id = application.info_request.application_id)")
    private String jobNr;
    @Column(insertable = false, updatable = false, name = "objection_nr")
    @AccessFunctions(onSelect = "(SELECT o.nr FROM application.objection o WHERE o.id = application.info_request.objection_id)")
    private String objectionNr;
    @Column(insertable = false, updatable = false, name = "task_id")
    @AccessFunctions(onSelect = "(SELECT o.service_id FROM application.objection o WHERE o.id = application.info_request.objection_id)")
    private String taskId;
    @ExternalEJB(ejbLocalClass = PartyEJBLocal.class, loadMethod = "getParty", saveMethod = "saveParty")
    @ChildEntity(childIdField = "partyId")
    private Party party;

    public boolean isWaiting() {
        return WAITING.equals(statusCode);
    }

    /** Whole days until the last day to reply; negative once it has passed. */
    public long getDaysLeft() {
        return ChronoUnit.DAYS.between(LocalDate.now(ZoneId.systemDefault()), new Date(replyBy.getTime()).toInstant().atZone(ZoneId.systemDefault()).toLocalDate());
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getApplicationId() {
        return applicationId;
    }

    public void setApplicationId(String applicationId) {
        this.applicationId = applicationId;
    }

    public String getObjectionId() {
        return objectionId;
    }

    public void setObjectionId(String objectionId) {
        this.objectionId = objectionId;
    }

    public String getPartyId() {
        return partyId;
    }

    public void setPartyId(String partyId) {
        this.partyId = partyId;
    }

    public String getTypeCode() {
        return typeCode;
    }

    public void setTypeCode(String typeCode) {
        this.typeCode = typeCode;
    }

    public String getMethodCode() {
        return methodCode;
    }

    public void setMethodCode(String methodCode) {
        this.methodCode = methodCode;
    }

    public Date getAskedDate() {
        return askedDate;
    }

    public void setAskedDate(Date askedDate) {
        this.askedDate = askedDate;
    }

    public String getAddressUsed() {
        return addressUsed;
    }

    public void setAddressUsed(String addressUsed) {
        this.addressUsed = addressUsed;
    }

    public String getRequest() {
        return request;
    }

    public void setRequest(String request) {
        this.request = request;
    }

    public Date getReplyBy() {
        return replyBy;
    }

    public void setReplyBy(Date replyBy) {
        this.replyBy = replyBy;
    }

    public String getStatusCode() {
        return statusCode;
    }

    public void setStatusCode(String statusCode) {
        this.statusCode = statusCode;
    }

    public Date getClosedDate() {
        return closedDate;
    }

    public void setClosedDate(Date closedDate) {
        this.closedDate = closedDate;
    }

    public String getReply() {
        return reply;
    }

    public void setReply(String reply) {
        this.reply = reply;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getEmailId() {
        return emailId;
    }

    public void setEmailId(String emailId) {
        this.emailId = emailId;
    }

    public String getEmailResult() {
        return emailResult;
    }

    public void setEmailResult(String emailResult) {
        this.emailResult = emailResult;
    }

    public String getEmailError() {
        return emailError;
    }

    public void setEmailError(String emailError) {
        this.emailError = emailError;
    }

    public String getPreviousStatus() {
        return previousStatus;
    }

    public void setPreviousStatus(String previousStatus) {
        this.previousStatus = previousStatus;
    }

    public String getJobNr() {
        return jobNr;
    }

    public void setJobNr(String jobNr) {
        this.jobNr = jobNr;
    }

    public String getObjectionNr() {
        return objectionNr;
    }

    public void setObjectionNr(String objectionNr) {
        this.objectionNr = objectionNr;
    }

    public String getTaskId() {
        return taskId;
    }

    public void setTaskId(String taskId) {
        this.taskId = taskId;
    }

    public Party getParty() {
        return party;
    }

    public void setParty(Party party) {
        this.party = party;
    }
}
