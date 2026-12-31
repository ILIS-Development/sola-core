package org.sola.web;

import jakarta.ejb.EJB;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.Serializable;
import java.util.List;
import org.sola.common.RolesConstants;
import org.sola.services.common.repository.entities.AbstractCodeEntity;
import org.sola.services.ejb.application.businesslogic.CodeList;
import org.sola.services.ejb.application.businesslogic.CodeListEJBLocal;
import org.sola.services.ejb.application.repository.entities.ObjectionPeriod;
import org.sola.services.ejb.application.repository.entities.ObjectionPeriodType;

/** Looking after code lists, for users with the role Web Admin asks for: code-lists.xhtml?list=... */
@Named
@ViewScoped
public class CodeListsBean implements Serializable {

    @EJB
    private transient CodeListEJBLocal lists;

    private CodeList list = CodeList.NOTICE_MEANS;
    private List<? extends AbstractCodeEntity> entries;
    private boolean changing;
    private String code;
    private String name;
    private String description;
    private boolean active = true;
    private Integer length;
    private String unit = ObjectionPeriod.DAY;

    public void load() throws IOException {
        if (!TaskPage.external().isUserInRole(RolesConstants.ADMIN_MANAGE_REFDATA)) {
            TaskPage.refuse(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        list = list == null ? CodeList.NOTICE_MEANS : list;
        entries = lists.getEntries(list, Labels.LANGUAGE);
    }

    public String show() {
        return "/code-lists.xhtml?faces-redirect=true&list=" + list;
    }

    public void edit(AbstractCodeEntity entry) {
        changing = true;
        code = entry.getCode();
        name = entry.getDisplayValue();
        description = entry.getDescription();
        active = "c".equals(entry.getStatus());
        if (entry instanceof ObjectionPeriodType type) {
            length = type.getPeriodLength();
            unit = type.getLengthUnit();
        }
    }

    public String save() {
        return TaskPage.attempt(() -> {
            lists.saveEntry(list, !changing, code, name, description, active, length, unit, Labels.LANGUAGE);
            TaskPage.tell("Saved.");
            return show();
        });
    }

    public boolean isPeriods() {
        return list == CodeList.OBJECTION_PERIOD;
    }

    public CodeList[] getLists() {
        return CodeList.values();
    }

    public List<? extends AbstractCodeEntity> getEntries() {
        return entries;
    }

    public boolean isChanging() {
        return changing;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public CodeList getList() {
        return list;
    }

    public void setList(CodeList list) {
        this.list = list;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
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
}
