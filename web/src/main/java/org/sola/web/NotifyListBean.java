package org.sola.web;

import jakarta.ejb.EJB;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.ExternalContext;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;
import org.sola.common.RolesConstants;
import org.sola.common.SOLAException;
import org.sola.common.messaging.ClientMessage;
import org.sola.services.ejb.application.businesslogic.EmailDetails;
import org.sola.services.ejb.application.businesslogic.EmailOutcome;
import org.sola.services.ejb.application.businesslogic.LetterEJBLocal;
import org.sola.services.ejb.application.businesslogic.LetterOutcome;
import org.sola.services.ejb.application.businesslogic.TemplateUse;
import org.sola.services.ejb.application.repository.entities.Application;
import org.sola.services.ejb.application.repository.entities.Notify;
import org.sola.services.ejb.application.repository.entities.NotifyAttempt;

/** The people to notify under a task: notify-list.xhtml?task=... */
@Named
@ViewScoped
public class NotifyListBean extends TaskPage {

    private static final int PAGE = 50;

    /** More names than this do not help on the screen. */
    private static final int NAMES = 20;

    @EJB
    private transient LetterEJBLocal letters;
    @Inject
    private Labels labels;

    private List<Notify> people;
    private int from;
    private String name;
    private int total;
    private int served;
    private Map<String, List<NotifyAttempt>> attempts = Map.of();
    private Map<String, Boolean> ticks = new HashMap<>();
    private AttemptForm attempt;
    private boolean emailOn;
    private EmailForm email;
    private LetterForm letter;

    public NotifyListBean() {
        super(RolesConstants.SERVICE_START_NOTIFY);
    }

    public void load() throws IOException {
        Application job = open();
        if (job != null) {
            total = workflow.countPeopleToNotify(getTask(), name);
            people = workflow.getPeopleToNotify(getTask(), name, from, PAGE);
            served = workflow.countPeopleServed(getTask());
            attempts = workflow.getAttempts(getTask(), people.stream().map(Notify::getId).toList());
            emailOn = workflow.isEmailOn();
            email = new EmailForm(TemplateUse.NOTICE, workflow.getEmailTemplates(TemplateUse.NOTICE, Labels.LANGUAGE));
            letter = new LetterForm(workflow.getEmailTemplates(TemplateUse.LETTER, Labels.LANGUAGE));
            letter.useOnlyOne();
            attempt = new AttemptForm(true, workflow, documentItems(job, null, labels));
        }
    }

    public String find() {
        return attempt(() -> {
            int added = workflow.findPeopleToNotify(getTask());
            tell(added == 0 ? "Nobody new was found on the job's properties." : added == 1 ? "1 person added." : added + " people added.");
            return page("notify-list");
        });
    }

    public String remove(String notifyId) {
        return attempt(() -> {
            workflow.removeNotify(getTask(), notifyId);
            return filter();
        });
    }

    /** Records the same service for everyone ticked on this page of the list. */
    public String record() {
        return attempt(() -> {
            Set<String> ids = ticked();
            if (!ids.isEmpty() && attempt.getContact() == null) {
                throw new SOLAException(ClientMessage.CHECK_NOTICE_CONTACT);
            }
            int without = workflow.recordAttempts(getTask(), ids, attempt.getContact(), attempt.details());
            tell("Service recorded for " + (ids.size() == 1 ? "1 person." : ids.size() + " people."));
            if (without > 0) {
                tell(FacesMessage.SEVERITY_WARN, "For " + without + " of them the " + attempt.getContact().getLabel().toLowerCase(Locale.ENGLISH)
                        + " is not in their record, so it was left empty.");
            }
            return filter() + (from == 0 ? "" : "&from=" + from);
        });
    }

    /** Sends an email to everyone ticked on this page of the list. */
    public String send() {
        return attempt(() -> {
            EmailOutcome outcome = workflow.sendEmails(getTask(), ticked(), new EmailDetails(email.getSubject(), email.getMessage(), email.getAttachment()));
            int queued = outcome.queued().size();
            if (queued > 0) {
                tell(queued == 1 ? "1 email will be sent shortly." : queued + " emails will be sent shortly.");
            }
            if (!outcome.withoutAddress().isEmpty()) {
                tell(FacesMessage.SEVERITY_WARN, "No email for these people, as their record has no valid email address: " + names(outcome.withoutAddress()) + ".");
            }
            if (!outcome.alreadyWaiting().isEmpty()) {
                tell(FacesMessage.SEVERITY_WARN, "No second email for these people, as one is still waiting to be sent: " + names(outcome.alreadyWaiting()) + ".");
            }
            return filter() + (from == 0 ? "" : "&from=" + from);
        });
    }

    /** Tells what producing the letters would give. Nothing is kept. */
    public String checkLetters() {
        return attempt(() -> {
            LetterOutcome outcome = letters.checkLetters(getTask(), forLetters(), letter.details());
            say(FacesMessage.SEVERITY_INFO, count(outcome.letters()) + " would be produced. Nothing is kept yet.");
            explain(outcome, TaskPage::say);
            return null;
        });
    }

    /** Opens the first letter, in a new window as the page asks for that. */
    public String sampleLetter() {
        return attempt(() -> {
            byte[] sample = letters.getSample(getTask(), forLetters(), letter.details());
            ExternalContext external = external();
            external.responseReset();
            external.setResponseContentType("application/pdf");
            external.setResponseContentLength(sample.length);
            external.setResponseHeader("Content-Disposition", "inline; filename=\"sample-letter.pdf\"");
            try {
                external.getResponseOutputStream().write(sample);
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
            FacesContext.getCurrentInstance().responseComplete();
            return null;
        });
    }

    public String produceLetters() {
        return attempt(() -> {
            LetterOutcome outcome = letters.produceLetters(getTask(), forLetters(), letter.details());
            tell(count(outcome.letters()) + " produced, in one PDF under Documents on the job. Record service once they are posted or delivered.");
            explain(outcome, TaskPage::tell);
            return filter() + (from == 0 ? "" : "&from=" + from);
        });
    }

    /** Null for everyone. */
    private Set<String> forLetters() {
        Set<String> ids = letter.isEveryone() ? null : ticked();
        if (ids != null && ids.isEmpty()) {
            throw new SOLAException(ClientMessage.CHECK_NOTICE_PEOPLE);
        }
        return ids;
    }

    private void explain(LetterOutcome outcome, BiConsumer<FacesMessage.Severity, String> say) {
        List<String> without = outcome.withoutAddress();
        if (!without.isEmpty()) {
            say.accept(FacesMessage.SEVERITY_WARN, (without.size() == 1 ? "1 person has" : without.size() + " people have") + " no postal address in their record, "
                    + (letter.isWithoutAddress() ? "so their letters are for delivery by hand: " : "so there is no letter for them: ") + without.stream().limit(NAMES).collect(Collectors.joining(", "))
                    + (without.size() > NAMES ? " and " + (without.size() - NAMES) + " more." : "."));
        }
        int leftOut = outcome.leftOut().size();
        if (leftOut > 0) {
            List<String> known = outcome.leftOut().stream().filter(Objects::nonNull).toList();
            say.accept(FacesMessage.SEVERITY_WARN, (leftOut == 1 ? "1 person is" : leftOut + " people are")
                    + " left out, as they or their property are protected and everyone who can see the job could read the letters. Write to them separately"
                    + (known.isEmpty() ? "." : ": " + known.stream().limit(NAMES).collect(Collectors.joining(", ")) + (known.size() < leftOut || known.size() > NAMES ? " and others." : ".")));
        }
        List<String> noTitle = outcome.withoutOfficeHolder();
        if (!noTitle.isEmpty()) {
            say.accept(FacesMessage.SEVERITY_WARN, (noTitle.size() == 1 ? "1 letter is" : noTitle.size() + " letters are") + " addressed to an organisation, not to an office holder such as the Permanent Secretary: "
                    + noTitle.stream().limit(NAMES).collect(Collectors.joining(", ")) + (noTitle.size() > NAMES ? " and " + (noTitle.size() - NAMES) + " more." : ".") + " If one is needed, fill it in on the organisation's page here.");
        }
        if (outcome.allProperties() > 0) {
            say.accept(FacesMessage.SEVERITY_WARN, count(outcome.allProperties()) + " naming all properties of the job, as none is ticked for the person. Tick them on the person's page first.");
        }
    }

    private static String count(int letters) {
        return letters == 1 ? "1 letter" : letters + " letters";
    }

    public LetterForm getLetter() {
        return letter;
    }

    /** In the order of the list. */
    private Set<String> ticked() {
        return people.stream().map(Notify::getId).filter(id -> Boolean.TRUE.equals(ticks.get(id))).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private String names(Set<String> ids) {
        return people.stream().filter(person -> ids.contains(person.getId())).map(person -> labels.person(person.getParty())).collect(Collectors.joining(", "));
    }

    public boolean isEmailOn() {
        return emailOn;
    }

    public EmailForm getEmail() {
        return email;
    }

    /** The latest attempt for a person, in a few words. */
    public String service(String notifyId) {
        List<NotifyAttempt> all = attempts.get(notifyId);
        if (all == null) {
            return "Not yet";
        }
        NotifyAttempt last = all.get(all.size() - 1);
        return labels.result(last.getResultCode()) + ": " + labels.means(last.getMethodCode()) + ", " + day(last.getServedDate())
                + (all.size() == 1 ? "" : " (" + all.size() + " attempts)");
    }

    public AttemptForm getAttempt() {
        return attempt;
    }

    public Map<String, Boolean> getTicks() {
        return ticks;
    }

    public int getServed() {
        return served;
    }

    public List<Notify> getPeople() {
        return people;
    }

    /** Shows the list again, filtered by the name typed. */
    public String filter() {
        return page("notify-list") + (name == null ? "" : "&name=" + URLEncoder.encode(name, StandardCharsets.UTF_8));
    }

    public int getFrom() {
        return from;
    }

    public void setFrom(int from) {
        this.from = Math.max(from, 0);
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getTotal() {
        return total;
    }

    public int getPrevious() {
        return Math.max(from - PAGE, 0);
    }

    public int getNext() {
        return from + PAGE;
    }
}
