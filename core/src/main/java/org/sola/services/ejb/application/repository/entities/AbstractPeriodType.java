package org.sola.services.ejb.application.repository.entities;

import jakarta.persistence.Column;

/** An entry of a code list that has a usual length of time. */
public abstract class AbstractPeriodType extends AbstractProtectedCode {

    @Column(name = "period_length")
    private Integer periodLength;
    @Column(name = "length_unit")
    private String lengthUnit = ObjectionPeriod.DAY;

    public Integer getPeriodLength() {
        return periodLength;
    }

    public void setPeriodLength(Integer periodLength) {
        this.periodLength = periodLength;
    }

    public String getLengthUnit() {
        return lengthUnit;
    }

    public void setLengthUnit(String lengthUnit) {
        this.lengthUnit = lengthUnit;
    }
}
