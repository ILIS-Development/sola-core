package org.sola.web;

import java.util.List;
import org.sola.services.ejb.application.businesslogic.LetterDetails;
import org.sola.services.ejb.application.businesslogic.TemplateUse;
import org.sola.services.ejb.application.repository.entities.EmailTemplate;

/** Writing a letter: the same as an email, and who gets one. Shown by WEB-INF/letter.xhtml. */
public class LetterForm extends EmailForm {

    private boolean everyone;
    private boolean withoutAddress;

    LetterForm(List<EmailTemplate> templates) {
        super(TemplateUse.LETTER, templates);
    }

    LetterDetails details() {
        return new LetterDetails(getSubject(), getMessage(), withoutAddress);
    }

    public boolean isEveryone() {
        return everyone;
    }

    public void setEveryone(boolean everyone) {
        this.everyone = everyone;
    }

    public boolean isWithoutAddress() {
        return withoutAddress;
    }

    public void setWithoutAddress(boolean withoutAddress) {
        this.withoutAddress = withoutAddress;
    }
}
