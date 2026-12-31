package org.sola.services.ejb.application.repository.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Date;
import org.sola.services.common.repository.entities.AbstractVersionedEntity;

/** One attempt at serving a notice on a person to notify. */
@Table(name = "notify_attempt", schema = "application")
public class NotifyAttempt extends AbstractVersionedEntity {

    @Id
    @Column(name = "id")
    private String id;
    @Column(name = "notify_id")
    private String notifyId;
    @Column(name = "method_code")
    private String methodCode;
    @Column(name = "served_date")
    private Date servedDate;
    @Column(name = "address_used")
    private String addressUsed;
    @Column(name = "served_by")
    private String servedBy;
    @Column(name = "result_code")
    private String resultCode;
    @Column(name = "proof_code")
    private String proofCode;
    @Column(name = "source_id")
    private String sourceId;
    @Column(name = "notes")
    private String notes;
    @Column(name = "email_id")
    private String emailId;

    /** The only result that counts as served here. The others are sent (not known yet), returned, refused and notFound. */
    public static final String SERVED = "served";
    public static final String SENT = "sent";
    /** An email the system has still to send. */
    public static final String WAITING = "waiting";
    public static final String NOT_SENT = "notSent";

    public String getEmailId() {
        return emailId;
    }

    public void setEmailId(String emailId) {
        this.emailId = emailId;
    }

    public boolean isWaiting() {
        return WAITING.equals(resultCode);
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getNotifyId() {
        return notifyId;
    }

    public void setNotifyId(String notifyId) {
        this.notifyId = notifyId;
    }

    public String getMethodCode() {
        return methodCode;
    }

    public void setMethodCode(String methodCode) {
        this.methodCode = methodCode;
    }

    public Date getServedDate() {
        return servedDate;
    }

    public void setServedDate(Date servedDate) {
        this.servedDate = servedDate;
    }

    public String getAddressUsed() {
        return addressUsed;
    }

    public void setAddressUsed(String addressUsed) {
        this.addressUsed = addressUsed;
    }

    public String getServedBy() {
        return servedBy;
    }

    public void setServedBy(String servedBy) {
        this.servedBy = servedBy;
    }

    public String getResultCode() {
        return resultCode;
    }

    public void setResultCode(String resultCode) {
        this.resultCode = resultCode;
    }

    public String getProofCode() {
        return proofCode;
    }

    public void setProofCode(String proofCode) {
        this.proofCode = proofCode;
    }

    public String getSourceId() {
        return sourceId;
    }

    public void setSourceId(String sourceId) {
        this.sourceId = sourceId;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}
