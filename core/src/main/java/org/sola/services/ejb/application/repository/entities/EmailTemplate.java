package org.sola.services.ejb.application.repository.entities;

import jakarta.persistence.Cacheable;
import jakarta.persistence.Column;
import jakarta.persistence.Table;
import org.sola.services.common.repository.DefaultSorter;

/** A standard text for emails, kept as a code list. */
@Cacheable(false) // read fresh each time, so that a change in Web Admin counts at once
@Table(name = "email_template", schema = "application")
@DefaultSorter(sortString = "display_value")
public class EmailTemplate extends AbstractProtectedCode {

    /** One of org.sola.services.ejb.application.businesslogic.TemplateUse. */
    @Column(name = "use_code")
    private String useCode;
    @Column(name = "subject")
    private String subject;
    @Column(name = "body")
    private String body;

    public String getUseCode() {
        return useCode;
    }

    public void setUseCode(String useCode) {
        this.useCode = useCode;
    }

    public String getSubject() {
        return subject;
    }

    public void setSubject(String subject) {
        this.subject = subject;
    }

    public String getBody() {
        return body;
    }

    public void setBody(String body) {
        this.body = body;
    }
}
