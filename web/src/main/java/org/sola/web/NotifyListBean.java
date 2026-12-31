package org.sola.web;

import jakarta.faces.application.FacesMessage;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.sola.common.RolesConstants;
import org.sola.common.SOLAException;
import org.sola.common.messaging.ClientMessage;
import org.sola.services.ejb.application.businesslogic.EmailDetails;
import org.sola.services.ejb.application.businesslogic.EmailOutcome;
import org.sola.services.ejb.application.businesslogic.NoticeText;
import org.sola.services.ejb.application.repository.entities.Application;
import org.sola.services.ejb.application.repository.entities.Notify;
import org.sola.services.ejb.application.repository.entities.NotifyAttempt;

/** The people to notify under a task: notify-list.xhtml?task=... */
@Named
@ViewScoped
public class NotifyListBean extends TaskPage {

    private static final int PAGE = 50;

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
    private String subject;
    private String message;
    private String attachment;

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
            EmailOutcome outcome = workflow.sendEmails(getTask(), ticked(), new EmailDetails(subject, message, attachment));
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

    private Set<String> ticked() {
        return people.stream().map(Notify::getId).filter(id -> Boolean.TRUE.equals(ticks.get(id))).collect(Collectors.toSet());
    }

    private String names(Set<String> ids) {
        return people.stream().filter(person -> ids.contains(person.getId())).map(person -> labels.person(person.getParty())).collect(Collectors.joining(", "));
    }

    /** The fields an email can have, as they are typed. Here because a page would try to work them out. */
    public String getFields() {
        return Stream.of(NoticeText.NAME, NoticeText.JOB, NoticeText.CLOSING_DATE).map(field -> "#{" + field + "}").collect(Collectors.joining(", "));
    }

    public boolean isEmailOn() {
        return emailOn;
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
