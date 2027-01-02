package org.sola.services.ejb.application.businesslogic;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.sola.common.RolesConstants;
import org.sola.common.SOLAAccessException;
import org.sola.common.SOLAException;
import org.sola.common.StringUtility;
import org.sola.common.messaging.ClientMessage;
import org.sola.services.common.ejbs.AbstractEJB;
import org.sola.services.ejb.administrative.repository.entities.BaUnitBasic;
import org.sola.services.ejb.application.repository.entities.Application;
import org.sola.services.ejb.application.repository.entities.Notify;
import org.sola.services.ejb.application.repository.entities.ObjectionPeriod;
import org.sola.services.ejb.party.repository.entities.Party;
import org.sola.services.ejb.source.repository.entities.Source;
import org.sola.services.ejb.system.businesslogic.OfficeEJBLocal;
import org.sola.services.ejb.system.repository.entities.Office;
import org.sola.services.ejbs.admin.businesslogic.AdminEJBLocal;
import org.sola.services.ejbs.admin.businesslogic.repository.entities.User;
import org.sola.services.letters.Letter;
import org.sola.services.letters.LetterPrinter;

@Stateless
@EJB(name = "java:app/LetterEJBLocal", beanInterface = LetterEJBLocal.class)
public class LetterEJB extends AbstractEJB implements LetterEJBLocal {

    private static final String NOTIFY = RolesConstants.SERVICE_START_NOTIFY;
    /** SOLA's type of document for a notice. */
    private static final String DOCUMENT_TYPE = "notice";
    private static final int PAGE = 50;

    @EJB
    private WorkflowEJBLocal workflowEJB;
    @EJB
    private ApplicationEJBLocal applicationEJB;
    @EJB
    private OfficeEJBLocal officeEJB;
    @EJB
    private AdminEJBLocal adminEJB;

    @Override
    protected void postConstruct() {
        setEntityPackage(Application.class.getPackage().getName());
    }

    @Override
    @RolesAllowed(NOTIFY)
    public LetterOutcome checkLetters(String taskId, Set<String> notifyIds, LetterDetails details) {
        Writer writer = new Writer(taskId, details);
        people(taskId, notifyIds).forEach(writer::write);
        return writer.outcome();
    }

    @Override
    @RolesAllowed(NOTIFY)
    public byte[] getSample(String taskId, Set<String> notifyIds, LetterDetails details) {
        Writer writer = new Writer(taskId, details);
        if (notifyIds != null) {
            people(taskId, notifyIds).stream().takeWhile(person -> writer.letters.isEmpty()).forEach(writer::write);
        } else {
            List<Notify> some;
            for (int from = 0; writer.letters.isEmpty() && !(some = workflowEJB.getPeopleToNotify(taskId, null, from, PAGE)).isEmpty(); from += PAGE) {
                some.stream().takeWhile(person -> writer.letters.isEmpty()).forEach(writer::write);
            }
        }
        return writer.print();
    }

    @Override
    @RolesAllowed(NOTIFY)
    public LetterOutcome produceLetters(String taskId, Set<String> notifyIds, LetterDetails details) {
        require(isInRole(RolesConstants.APPLICATION_EDIT_APPS) && isInRole(RolesConstants.SOURCE_SAVE), ClientMessage.CHECK_LETTER_ROLES);
        Writer writer = new Writer(taskId, details);
        people(taskId, notifyIds).forEach(writer::write);
        byte[] file = writer.print();
        User user = adminEJB.getCurrentUser();
        int count = writer.letters.size();
        Source document = new Source();
        document.setTypeCode(DOCUMENT_TYPE);
        document.setRecordation(new Date());
        document.setDescription((count == 1 ? "1 letter" : count + " letters") + " to people to notify, produced by "
                + (StringUtility.empty(user.getFirstName()) + " " + StringUtility.empty(user.getLastName())).trim());
        applicationEJB.addDocument(writer.job.getId(), document, "letters.pdf", file);
        return writer.outcome();
    }

    private List<Notify> people(String taskId, Set<String> notifyIds) {
        if (notifyIds == null) {
            return workflowEJB.getPeopleToNotify(taskId, null, 0, Integer.MAX_VALUE);
        }
        return notifyIds.stream().map(id -> {
            Notify person = workflowEJB.getPersonToNotify(taskId, id);
            if (person == null) {
                throw new SOLAAccessException();
            }
            return person;
        }).toList();
    }

    private static void require(boolean ok, String messageCode) {
        if (!ok) {
            throw new SOLAException(messageCode);
        }
    }

    /** Everyone who may see the job can open the letters, so nothing protected goes in, even if this user is cleared to read it. */
    static boolean isProtected(Notify notify) {
        Party person = notify.getParty();
        return person == null || person.isRedacted() || Stream.of(notify.getClassificationCode(), notify.getRedactCode(), person.getClassificationCode(), person.getRedactCode()).anyMatch(LetterEJB::isLevel)
                || notify.getPropertyList() != null && notify.getPropertyList().stream().anyMatch(LetterEJB::isProtected);
    }

    private static boolean isProtected(BaUnitBasic property) {
        return property.isRedacted() || isLevel(property.getClassificationCode()) || isLevel(property.getRedactCode());
    }

    /** Whether this limits who may see something: "unrestricted" does not. */
    private static boolean isLevel(String code) {
        return !StringUtility.isEmpty(code) && !RolesConstants.CLASSIFICATION_UNRESTRICTED.equals(code);
    }

    /** Writes the letters of one batch. */
    private final class Writer {

        private final Application job;
        private final LetterDetails details;
        private final Office office;
        private final Map<String, String> shared = new HashMap<>();
        private final List<Letter> letters = new ArrayList<>();
        private final List<String> withoutAddress = new ArrayList<>();
        private final List<String> leftOut = new ArrayList<>();
        private final List<String> withoutOfficeHolder = new ArrayList<>();
        private int allProperties;
        private String jobProperties;

        Writer(String taskId, LetterDetails details) {
            job = workflowEJB.getJobOfTask(taskId, NOTIFY);
            if (job == null) {
                throw new SOLAAccessException();
            }
            require(workflowEJB.isWorkable(job, taskId), ClientMessage.CHECK_TASK_NOT_WORKABLE);
            require(!StringUtility.isEmpty(details.heading()) && !StringUtility.isEmpty(details.text()), ClientMessage.CHECK_LETTER_TEXT);
            this.details = details;
            NoticeText.check(details.heading(), TemplateUse.LETTER.getFields());
            NoticeText.check(details.text(), TemplateUse.LETTER.getFields());
            office = officeEJB.getOffice();
            require(office != null && office.getAddress() != null, ClientMessage.CHECK_OFFICE_NEEDED);
            ObjectionPeriod period = workflowEJB.getObjectionPeriod(taskId, NOTIFY);
            shared.put(NoticeText.CLOSING_DATE, period == null || period.getClosingDate() == null ? null : NoticeText.day(period.getClosingDate()));
            shared.put(NoticeText.JOB, job.getNr());
            shared.put(NoticeText.OFFICE, office.getName());
            shared.put(NoticeText.OFFICE_CONTACT, Stream.of(office.getPhone(), office.getEmail()).filter(Objects::nonNull).collect(Collectors.joining(", ")));
        }

        void write(Notify notify) {
            if (isProtected(notify)) {
                leftOut.add(notify.getParty() == null || notify.getParty().isRedacted() ? null : EmailWriter.name(notify.getParty()));
                return;
            }
            Party person = notify.getParty();
            String name = EmailWriter.name(person);
            String address = person.getAddress() == null || StringUtility.isEmpty(person.getAddress().getDescription()) ? null : person.getAddress().getDescription().strip();
            if (address == null) {
                withoutAddress.add(name);
                if (!details.withoutAddress()) {
                    return;
                }
            }
            Map<String, String> fields = new HashMap<>(shared);
            fields.put(NoticeText.NAME, name);
            String officeHolder = EmailWriter.officeHolder(person, notify.getAddressee());
            fields.put(NoticeText.ADDRESSEE, EmailWriter.greeting(person, officeHolder));
            if (officeHolder == null && Party.TYPE_CODE_NON_NATURAL_PERSON.equals(person.getTypeCode())) {
                withoutOfficeHolder.add(name);
            }
            if (notify.getPropertyList() == null || notify.getPropertyList().isEmpty()) {
                allProperties++;
                fields.put(NoticeText.PROPERTY, jobProperties());
            } else {
                fields.put(NoticeText.PROPERTY, EmailWriter.names(notify.getPropertyList()));
            }
            letters.add(new Letter(officeHolder == null ? name : officeHolder + "\n" + name, address, NoticeText.fill(details.heading(), fields).strip(), NoticeText.fill(details.text(), fields).stripTrailing()));
        }

        private String jobProperties() {
            if (jobProperties == null) {
                jobProperties = EmailWriter.names(workflowEJB.getJobProperties(job.getId()).stream().filter(property -> !isProtected(property)).toList());
            }
            return jobProperties;
        }

        byte[] print() {
            require(!letters.isEmpty(), ClientMessage.CHECK_LETTER_PEOPLE);
            return LetterPrinter.print(letters, office.getName(), office.getAddress(), office.getPhone(), office.getEmail(), office.getLogo(), job.getNr(), NoticeText.day(new Date()));
        }

        LetterOutcome outcome() {
            return new LetterOutcome(letters.size(), withoutAddress, leftOut, allProperties, withoutOfficeHolder);
        }
    }
}
