package org.sola.web;

import jakarta.ejb.EJB;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.Serializable;
import java.util.List;
import org.sola.common.RolesConstants;
import org.sola.services.ejb.application.businesslogic.CodeEntry;
import org.sola.services.ejb.application.businesslogic.CodeList;
import org.sola.services.ejb.application.businesslogic.CodeListEJBLocal;
import org.sola.services.ejb.application.businesslogic.TemplateUse;
import org.sola.services.ejb.application.repository.entities.AbstractPeriodType;
import org.sola.services.ejb.application.repository.entities.AbstractProtectedCode;
import org.sola.services.ejb.application.repository.entities.EmailTemplate;
import org.sola.services.ejb.application.repository.entities.ObjectionPeriod;

/** Looking after code lists, for users with the role Web Admin asks for: code-lists.xhtml?list=... */
@Named
@ViewScoped
public class CodeListsBean implements Serializable {

    @EJB
    private transient CodeListEJBLocal lists;

    private CodeList list = CodeList.NOTICE_MEANS;
    private List<? extends AbstractProtectedCode> entries;
    private boolean changing;
    private String code;
    private String name;
    private String description;
    private boolean active = true;
    private boolean locked;
    private boolean wasLocked;
    private Integer length;
    private String unit = ObjectionPeriod.DAY;
    private TemplateUse use;
    private String subject;
    private String message;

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

    public void edit(AbstractProtectedCode entry) {
        changing = true;
        code = entry.getCode();
        name = entry.getDisplayValue();
        description = entry.getDescription();
        active = "c".equals(entry.getStatus());
        locked = wasLocked = entry.isLocked();
        if (entry instanceof AbstractPeriodType type) {
            length = type.getPeriodLength();
            unit = type.getLengthUnit();
        }
        if (entry instanceof EmailTemplate template) {
            use = TemplateUse.valueOf(template.getUseCode());
            subject = template.getSubject();
            message = template.getBody();
        }
    }

    public String save() {
        return TaskPage.attempt(() -> {
            lists.saveEntry(list, new CodeEntry(!changing, code, name, description, active, locked, length, unit, use, subject, message), Labels.LANGUAGE);
            TaskPage.tell("Saved.");
            return show();
        });
    }

    public boolean isPeriods() {
        return list == CodeList.OBJECTION_PERIOD || list == CodeList.INFO_REQUEST;
    }

    public boolean isTemplates() {
        return list == CodeList.EMAIL_TEMPLATE;
    }

    public TemplateUse[] getUses() {
        return TemplateUse.values();
    }

    public String useLabel(String useCode) {
        return TemplateUse.valueOf(useCode).getLabel();
    }

    public String fields(TemplateUse where) {
        return EmailForm.fields(where);
    }

    public TemplateUse getUse() {
        return use;
    }

    public void setUse(TemplateUse use) {
        this.use = use;
    }

    public String getSubject() {
        return subject;
    }

    public void setSubject(String subject) {
        this.subject = subject;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public CodeList[] getLists() {
        return CodeList.values();
    }

    public List<? extends AbstractProtectedCode> getEntries() {
        return entries;
    }

    public boolean isChanging() {
        return changing;
    }

    /** Only a hint for the page; the server checks it again. */
    public boolean isGuardian() {
        return TaskPage.external().isUserInRole(RolesConstants.ADMIN_MANAGE_PROTECTED);
    }

    /** Asks before a protected entry is changed. */
    public String getQuestion() {
        return wasLocked ? "if (!confirm('This entry is protected, as deadlines or the system itself depend on it. Change it all the same?')) return false;" : "";
    }

    public boolean isLocked() {
        return locked;
    }

    public void setLocked(boolean locked) {
        this.locked = locked;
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
