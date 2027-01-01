package org.sola.web;

import java.io.Serializable;
import java.util.List;
import java.util.stream.Collectors;
import org.sola.services.ejb.application.businesslogic.TemplateUse;
import org.sola.services.ejb.application.repository.entities.EmailTemplate;

/** Writing an email, from a template or not. Shown by WEB-INF/email.xhtml. */
public class EmailForm implements Serializable {

    private final TemplateUse use;
    private final List<EmailTemplate> templates;
    private String template;
    private String subject;
    private String message;
    private String attachment;

    EmailForm(TemplateUse use, List<EmailTemplate> templates) {
        this.use = use;
        this.templates = templates;
    }

    /** With more than one the user chooses, so that the wrong one does not go out unnoticed. */
    void useOnlyOne() {
        if (templates.size() == 1) {
            template = templates.get(0).getCode();
            useTemplate();
        }
    }

    public void useTemplate() {
        templates.stream().filter(item -> item.getCode().equals(template)).findFirst().ifPresent(item -> {
            subject = item.getSubject();
            message = item.getBody();
        });
    }

    /** The fields as they are typed. Here because a page would try to work them out. */
    static String fields(TemplateUse use) {
        return use == null ? "" : use.getFields().stream().map(field -> "#{" + field + "}").collect(Collectors.joining(", "));
    }

    public String getFields() {
        return fields(use);
    }

    public List<EmailTemplate> getTemplates() {
        return templates;
    }

    public String getTemplate() {
        return template;
    }

    public void setTemplate(String template) {
        this.template = template;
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

    public String getAttachment() {
        return attachment;
    }

    public void setAttachment(String attachment) {
        this.attachment = attachment;
    }
}
