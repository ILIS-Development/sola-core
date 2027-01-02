package org.sola.services.ejb.application.businesslogic;

import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.sola.common.ConfigConstants;
import org.sola.common.SOLAException;
import org.sola.common.StringUtility;
import org.sola.common.messaging.ClientMessage;
import org.sola.services.digitalarchive.businesslogic.FileKind;
import org.sola.services.digitalarchive.repository.entities.Document;
import org.sola.services.ejb.administrative.repository.entities.BaUnitBasic;
import org.sola.services.ejb.application.repository.entities.Application;
import org.sola.services.ejb.party.repository.entities.Party;
import org.sola.services.ejb.scheduler.businesslogic.MailAccount;
import org.sola.services.ejb.system.businesslogic.SystemEJBLocal;
import org.sola.services.ejb.system.repository.entities.EmailTask;

/** Writes the same email to one or more people about a job, and puts it in the queue. */
final class EmailWriter {

    private static final Pattern ADDRESS = Pattern.compile("[^\\s@<>(),;:\"]+@[^\\s@<>(),;:\"]+\\.[^\\s@<>(),;:\"]+");

    private final SystemEJBLocal systemEJB;
    private final Application job;
    private final EmailDetails details;
    private final Document file;
    private final boolean html;
    private final Map<String, String> office = new HashMap<>();

    /** An email in the queue, and the record of what it says, as it leaves the queue once it is sent. */
    record Written(EmailTask email, String text) {
    }

    /** The file is that of the document to attach, or null. */
    EmailWriter(SystemEJBLocal systemEJB, MailAccount account, Application job, EmailDetails details, Document file) {
        if (details == null || StringUtility.isEmpty(details.subject()) || StringUtility.isEmpty(details.message())) {
            throw new SOLAException(ClientMessage.CHECK_EMAIL_TEXT);
        }
        if (details.documentId() != null && (file == null || FileKind.of(file.getBody()) == null)) {
            throw new SOLAException(ClientMessage.CHECK_EMAIL_FILE);
        }
        this.systemEJB = systemEJB;
        this.job = job;
        this.details = details;
        this.file = file;
        html = "html".equals(systemEJB.getSetting(ConfigConstants.EMAIL_BODY_FORMAT, "html"));
        office.put(NoticeText.OFFICE, account == null ? null : account.senderName());
        office.put(NoticeText.OFFICE_CONTACT, account == null ? null : account.contact());
    }

    static boolean canReceive(Party person) {
        return person != null && !person.isRedacted() && person.getEmail() != null && ADDRESS.matcher(person.getEmail().trim()).matches();
    }

    static String name(Party person) {
        return (StringUtility.empty(person.getName()) + " " + StringUtility.empty(person.getLastName())).trim();
    }

    /** The title of the office holder to address, or null: the one for this notice, or else the one in the organisation's record. */
    static String officeHolder(Party person, String forThisNotice) {
        return Party.TYPE_CODE_NON_NATURAL_PERSON.equals(person.getTypeCode())
                ? Stream.of(forThisNotice, person.getAddressee()).filter(title -> title != null && !title.isBlank()).map(String::strip).findFirst().orElse(null) : null;
    }

    /** What comes after "Dear": Permanent Secretary, not The Permanent Secretary. */
    static String greeting(Party person, String officeHolder) {
        return officeHolder == null ? name(person) : officeHolder.replaceFirst("(?i)^the\\s+(?=\\S)", "");
    }

    /** Only the properties this user may see in full. */
    static String names(List<BaUnitBasic> properties) {
        return properties == null ? null : properties.stream().filter(property -> !property.isRedacted())
                .map(property -> (StringUtility.empty(property.getNameFirstpart()) + " " + StringUtility.empty(property.getNameLastpart())).trim())
                .sorted().collect(Collectors.joining(", "));
    }

    /** The values are those of the fields that only this kind of email has. */
    Written write(Party person, String officeHolder, List<BaUnitBasic> properties, Map<String, String> values) {
        Map<String, String> fields = new HashMap<>(values);
        fields.putAll(office);
        fields.put(NoticeText.NAME, name(person));
        fields.put(NoticeText.ADDRESSEE, greeting(person, officeHolder));
        fields.put(NoticeText.JOB, job.getNr());
        fields.put(NoticeText.PROPERTY, names(properties));
        String subject = NoticeText.fill(details.subject(), fields).replaceAll("\\p{Cntrl}+", " ").trim();
        String message = NoticeText.fill(details.message(), fields);
        if (subject.length() > 250) {
            throw new SOLAException(ClientMessage.CHECK_EMAIL_SUBJECT);
        }
        EmailTask email = new EmailTask();
        email.setId(UUID.randomUUID().toString());
        email.setRecipient(person.getEmail().trim());
        email.setRecipientName(name(person));
        email.setSubject(subject);
        email.setBody(html ? NoticeText.toHtml(message) : message);
        email.setTimeToSend(new Date());
        email.setAttempt(1);
        if (file != null) {
            FileKind kind = FileKind.of(file.getBody());
            email.setAttachment(file.getBody());
            email.setAttachmentMimeType(kind.getMimeType());
            email.setAttachmentName("document-" + StringUtility.empty(file.getNr()).replaceAll("[^0-9A-Za-z-]", "") + "." + kind.getExtension());
        }
        systemEJB.saveEmailTask(email);
        return new Written(email, "Subject: " + subject + (file == null ? "" : "\nAttached: " + email.getAttachmentName()) + "\n\n" + message);
    }
}
