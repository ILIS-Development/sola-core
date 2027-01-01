package org.sola.web;

import jakarta.faces.model.SelectItem;
import java.io.Serializable;
import java.util.Date;
import java.util.List;
import org.sola.services.ejb.application.businesslogic.PeriodDetails;
import org.sola.services.ejb.application.repository.entities.ObjectionPeriod;
import org.sola.services.ejb.application.repository.entities.ObjectionPeriodType;

/** The objection period of a job, shown by WEB-INF/period.xhtml on the pages of both tasks. */
public class PeriodForm implements Serializable {

    private final int version;
    private final List<ObjectionPeriodType> types;
    private final List<SelectItem> processes;
    private String process;
    private Date start;
    private Integer length;
    private String unit = ObjectionPeriod.DAY;
    private Date closing;

    PeriodForm(ObjectionPeriod period, List<ObjectionPeriodType> types) {
        this.types = types;
        version = period == null ? 0 : period.getRowVersion();
        if (period != null) {
            process = period.getTypeCode();
            start = period.getStartDate();
            length = period.getPeriodLength();
            unit = period.getLengthUnit();
            closing = period.getClosingDate();
        }
        String old = process;
        processes = types.stream().filter(type -> "c".equals(type.getStatus()) || type.getCode().equals(old))
                .map(type -> new SelectItem(type.getCode(), type.getDisplayValue())).toList();
    }

    PeriodDetails details() {
        return new PeriodDetails(version, process, start, length, unit, closing);
    }

    /** Another process was chosen: fill in its usual length. */
    public void processChosen() {
        types.stream().filter(type -> type.getCode().equals(process) && type.getPeriodLength() != null).findFirst().ifPresent(type -> {
            length = type.getPeriodLength();
            unit = type.getLengthUnit();
            closing = null;
        });
    }

    /** Another start date was chosen: a closing date that follows from the length is worked out again on saving. */
    void startOn(Date date) {
        start = date;
        closing = length == null ? closing : null;
    }

    public List<SelectItem> getProcesses() {
        return processes;
    }

    public String getProcess() {
        return process;
    }

    public void setProcess(String process) {
        this.process = process;
    }

    public Date getStart() {
        return start;
    }

    public void setStart(Date start) {
        this.start = start;
    }

    public Integer getLength() {
        return length;
    }

    public void setLength(Integer length) {
        this.length = length;
    }

    public String getUnit() {
        return unit;
    }

    public void setUnit(String unit) {
        this.unit = unit;
    }

    public Date getClosing() {
        return closing;
    }

    public void setClosing(Date closing) {
        this.closing = closing;
    }
}
