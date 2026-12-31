package org.sola.services.ejb.application.repository.entities;

import jakarta.persistence.Cacheable;
import jakarta.persistence.Column;
import jakarta.persistence.Table;
import org.sola.services.common.repository.DefaultSorter;
import org.sola.services.common.repository.entities.AbstractCodeEntity;

/** Code list: the processes that allow objections, each with its usual period. */
@Cacheable(false) // read fresh each time, so that a change in Web Admin counts at once
@Table(name = "objection_period_type", schema = "application")
@DefaultSorter(sortString = "display_value")
public class ObjectionPeriodType extends AbstractCodeEntity {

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
