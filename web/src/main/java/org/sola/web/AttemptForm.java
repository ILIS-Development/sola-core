package org.sola.web;

import jakarta.faces.model.SelectItem;
import java.io.Serializable;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.sola.services.common.repository.entities.AbstractCodeEntity;
import org.sola.services.ejb.application.businesslogic.AttemptDetails;
import org.sola.services.ejb.application.businesslogic.ContactKind;
import org.sola.services.ejb.application.businesslogic.WorkflowEJBLocal;
import org.sola.services.ejb.application.repository.entities.NotifyAttempt;

/** Filling in one attempt at serving a notice, for one person or for several at once. Shown by WEB-INF/attempt.xhtml. */
public class AttemptForm implements Serializable {

    /** Fixed, not a code list, because the system acts on them. */
    static final Map<String, String> RESULTS = Map.of("sent", "Sent, result not known yet", "served", "Served", "returned", "Returned",
            "refused", "Refused", "notFound", "Person not found", "waiting", "Waiting to be sent", "notSent", "Not sent");
    private static final List<SelectItem> RESULT_ITEMS = Stream.of("sent", "served", "returned", "refused", "notFound", "notSent")
            .map(code -> new SelectItem(code, RESULTS.get(code))).toList();

    private final boolean several;
    private final List<? extends AbstractCodeEntity> means;
    private final List<? extends AbstractCodeEntity> proofs;
    private final List<SelectItem> documents;
    private String id;
    private int version;
    private String oldMethod;
    private String oldProof;
    private String method;
    private Date date = new Date();
    private String address;
    private ContactKind contact;
    private String servedBy;
    private String result = "sent";
    private String proof;
    private String document;
    private String notes;

    AttemptForm(boolean several, WorkflowEJBLocal workflow, List<SelectItem> documents) {
        this.several = several;
        this.documents = documents;
        means = workflow.getNoticeMeans(Labels.LANGUAGE);
        proofs = workflow.getNoticeProofs(Labels.LANGUAGE);
    }

    void edit(NotifyAttempt attempt) {
        id = attempt.getId();
        version = attempt.getRowVersion();
        method = oldMethod = attempt.getMethodCode();
        date = attempt.getServedDate();
        address = attempt.getAddressUsed();
        servedBy = attempt.getServedBy();
        result = attempt.getResultCode();
        proof = oldProof = attempt.getProofCode();
        document = attempt.getSourceId();
        notes = attempt.getNotes();
    }

    AttemptDetails details() {
        return new AttemptDetails(id, version, method, date, address, servedBy, result, proof, document, notes);
    }

    /** The codes in use, and the one this attempt has already even if it was switched off since. */
    private static List<SelectItem> items(List<? extends AbstractCodeEntity> codes, String old) {
        return codes.stream().filter(code -> "c".equals(code.getStatus()) || code.getCode().equals(old))
                .map(code -> new SelectItem(code.getCode(), code.getDisplayValue())).toList();
    }

    public List<SelectItem> getMeans() {
        return items(means, oldMethod);
    }

    public List<SelectItem> getProofs() {
        return items(proofs, oldProof);
    }

    public List<SelectItem> getResults() {
        return RESULT_ITEMS;
    }

    public List<SelectItem> getDocuments() {
        return documents;
    }

    public ContactKind[] getContacts() {
        return ContactKind.values();
    }

    public boolean isSeveral() {
        return several;
    }

    public String getId() {
        return id;
    }

    public String getMethod() {
        return method;
    }

    public void setMethod(String method) {
        this.method = method;
    }

    public Date getDate() {
        return date;
    }

    public void setDate(Date date) {
        this.date = date;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public ContactKind getContact() {
        return contact;
    }

    public void setContact(ContactKind contact) {
        this.contact = contact;
    }

    public String getServedBy() {
        return servedBy;
    }

    public void setServedBy(String servedBy) {
        this.servedBy = servedBy;
    }

    public String getResult() {
        return result;
    }

    public void setResult(String result) {
        this.result = result;
    }

    public String getProof() {
        return proof;
    }

    public void setProof(String proof) {
        this.proof = proof;
    }

    public String getDocument() {
        return document;
    }

    public void setDocument(String document) {
        this.document = document;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}
