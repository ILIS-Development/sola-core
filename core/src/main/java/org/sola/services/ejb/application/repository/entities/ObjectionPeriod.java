package org.sola.services.ejb.application.repository.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import org.sola.services.common.repository.entities.AbstractVersionedEntity;

/** The period in which objections can be lodged on a job. */
@Table(name = "objection_period", schema = "application")
public class ObjectionPeriod extends AbstractVersionedEntity {

    public static final String DAY = "day";
    public static final String MONTH = "month";

    @Id
    @Column(name = "application_id")
    private String applicationId;
    @Column(name = "type_code")
    private String typeCode;
    @Column(name = "start_date")
    private Date startDate;
    @Column(name = "period_length")
    private Integer periodLength;
    @Column(name = "length_unit")
    private String lengthUnit;
    @Column(name = "closing_date")
    private Date closingDate;

    /** The closing date itself is still in time. */
    public boolean isLate(Date lodged) {
        return lodged != null && day(lodged).isAfter(day(closingDate));
    }

    private static LocalDate day(Date date) {
        return LocalDate.ofInstant(Instant.ofEpochMilli(date.getTime()), ZoneId.systemDefault());
    }

    public String getApplicationId() {
        return applicationId;
    }

    public void setApplicationId(String applicationId) {
        this.applicationId = applicationId;
    }

    public Date getStartDate() {
        return startDate;
    }

    public void setStartDate(Date startDate) {
        this.startDate = startDate;
    }

    public Integer getPeriodLength() {
        return periodLength;
    }

    public void setPeriodLength(Integer periodLength) {
        this.periodLength = periodLength;
    }

    public Date getClosingDate() {
        return closingDate;
    }

    public void setClosingDate(Date closingDate) {
        this.closingDate = closingDate;
    }

    public String getTypeCode() {
        return typeCode;
    }

    public void setTypeCode(String typeCode) {
        this.typeCode = typeCode;
    }

    public String getLengthUnit() {
        return lengthUnit;
    }

    public void setLengthUnit(String lengthUnit) {
        this.lengthUnit = lengthUnit;
    }
}
