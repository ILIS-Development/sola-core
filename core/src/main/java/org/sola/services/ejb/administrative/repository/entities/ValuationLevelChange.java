package org.sola.services.ejb.administrative.repository.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Date;
import org.sola.services.common.repository.AccessFunctions;
import org.sola.services.common.repository.entities.AbstractVersionedEntity;

/** One change of who may see a valuation, its amount and its documents, with the reason. */
@Table(name = "valuation_level_change", schema = "administrative")
public class ValuationLevelChange extends AbstractVersionedEntity {

    @Id
    @Column(name = "id")
    private String id;
    @Column(name = "valuation_id")
    private String valuationId;
    @Column(name = "from_code")
    private String fromCode;
    @Column(name = "from_redact_code")
    private String fromRedactCode;
    @Column(name = "to_code")
    private String toCode;
    @Column(name = "reason")
    private String reason;
    @Column(name = "documents_changed")
    private int documentsChanged;
    @Column(name = "documents_kept")
    private int documentsKept;
    @Column(name = "change_time", insertable = false, updatable = false)
    private Date changeTime;
    @Column(insertable = false, updatable = false, name = "person")
    @AccessFunctions(onSelect = "(SELECT concat_ws(' ', u.first_name, u.last_name) FROM system.appuser u WHERE u.username = administrative.valuation_level_change.change_user)")
    private String person;

    public Date getChangeTime() {
        return changeTime;
    }

    public void setChangeTime(Date changeTime) {
        this.changeTime = changeTime;
    }

    /** Who made the change. */
    public String getPerson() {
        return person == null || person.isBlank() ? getChangeUser() : person;
    }

    public void setPerson(String person) {
        this.person = person;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getValuationId() {
        return valuationId;
    }

    public void setValuationId(String valuationId) {
        this.valuationId = valuationId;
    }

    public String getFromCode() {
        return fromCode;
    }

    public void setFromCode(String fromCode) {
        this.fromCode = fromCode;
    }

    public String getFromRedactCode() {
        return fromRedactCode;
    }

    public void setFromRedactCode(String fromRedactCode) {
        this.fromRedactCode = fromRedactCode;
    }

    public String getToCode() {
        return toCode;
    }

    public void setToCode(String toCode) {
        this.toCode = toCode;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public int getDocumentsChanged() {
        return documentsChanged;
    }

    public void setDocumentsChanged(int documentsChanged) {
        this.documentsChanged = documentsChanged;
    }

    public int getDocumentsKept() {
        return documentsKept;
    }

    public void setDocumentsKept(int documentsKept) {
        this.documentsKept = documentsKept;
    }
}
