package org.sola.services.ejb.application.repository.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Id;
import org.sola.services.common.repository.entities.AbstractReadOnlyEntity;

/** A person's right in a property, as found by PropertySqlProvider; not a table. In a search for properties the person is the first owner. */
public class Holding extends AbstractReadOnlyEntity {

    @Id
    @Column(name = "id")
    private String id;
    @Column(name = "party_id")
    private String partyId;
    @Column(name = "person")
    private String person;
    @Column(name = "address")
    private String address;
    @Column(name = "ba_unit_id")
    private String propertyId;
    @Column(name = "property")
    private String property;
    @Column(name = "right_name")
    private String right;
    @Column(name = "share")
    private String share;
    @Column(name = "others")
    private int others;
    @Column(name = "same_record")
    private boolean sameRecord;
    @Column(name = "objection_id")
    private String objectionId;
    @Column(name = "objection_nr")
    private String objectionNr;

    public String getId() {
        return id;
    }

    /** Empty for someone whose details this user may not see. */
    public String getPartyId() {
        return partyId;
    }

    public String getPerson() {
        return person;
    }

    public String getAddress() {
        return address;
    }

    public String getPropertyId() {
        return propertyId;
    }

    public String getProperty() {
        return property;
    }

    public String getRight() {
        return right;
    }

    public String getShare() {
        return share;
    }

    /** How many more owners the property has. */
    public int getOthers() {
        return others;
    }

    /** False if only the name is the same, so that it may be someone else. */
    public boolean isSameRecord() {
        return sameRecord;
    }

    /** An objection about the property in the same task. */
    public String getObjectionId() {
        return objectionId;
    }

    public String getObjectionNr() {
        return objectionNr;
    }

    public void setId(String id) {
        this.id = id;
    }

    public void setPartyId(String partyId) {
        this.partyId = partyId;
    }

    public void setPerson(String person) {
        this.person = person;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public void setPropertyId(String propertyId) {
        this.propertyId = propertyId;
    }

    public void setProperty(String property) {
        this.property = property;
    }

    public void setRight(String right) {
        this.right = right;
    }

    public void setShare(String share) {
        this.share = share;
    }

    public void setOthers(int others) {
        this.others = others;
    }

    public void setSameRecord(boolean sameRecord) {
        this.sameRecord = sameRecord;
    }

    public void setObjectionId(String objectionId) {
        this.objectionId = objectionId;
    }

    public void setObjectionNr(String objectionNr) {
        this.objectionNr = objectionNr;
    }
}
