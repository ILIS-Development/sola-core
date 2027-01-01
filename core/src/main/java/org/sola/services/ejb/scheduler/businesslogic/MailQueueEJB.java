package org.sola.services.ejb.scheduler.businesslogic;

import jakarta.activation.DataHandler;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import jakarta.mail.util.ByteArrayDataSource;
import java.io.UnsupportedEncodingException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.sola.common.ConfigConstants;
import org.sola.common.RolesConstants;
import org.sola.common.SOLAException;
import org.sola.common.StringUtility;
import org.sola.common.logging.LogUtility;
import org.sola.common.messaging.ClientMessage;
import org.sola.services.common.EntityAction;
import org.sola.services.common.LocalInfo;
import org.sola.services.common.ejbs.AbstractEJB;
import org.sola.services.common.repository.CommonSqlProvider;
import org.sola.services.ejb.application.repository.entities.InfoRequest;
import org.sola.services.ejb.application.repository.entities.NotifyAttempt;
import org.sola.services.ejb.system.businesslogic.SystemEJBLocal;
import org.sola.services.ejb.system.repository.entities.EmailTask;
import org.sola.services.ejb.system.repository.entities.Setting;

/** After the Mailer of SOLA Registry, with the same settings. Differences are listed in docs/behaviour-differences.md. */
@Stateless
@EJB(name = "java:app/MailQueueEJBLocal", beanInterface = MailQueueEJBLocal.class)
public class MailQueueEJB extends AbstractEJB implements MailQueueEJBLocal {

    @EJB
    private SystemEJBLocal systemEJB;
    @EJB
    private MailAccountEJBLocal account;

    @Override
    protected void postConstruct() {
        setEntityPackage(EmailTask.class.getPackage().getName());
    }

    @Override
    public boolean isEnabled() {
        // Not from SOLA's cache of settings, which can bring an old value back: switched off has to mean off
        return "1".equals(getRepository().getScalar(String.class, query("SELECT vl FROM system.setting WHERE name = #{value} AND active", ConfigConstants.EMAIL_ENABLE_SERVICE)));
    }

    @Override
    @RolesAllowed(RolesConstants.ADMIN_MANAGE_SETTINGS)
    public void setEnabled(boolean enabled) {
        if (enabled && account.getAccount() == null) {
            throw new SOLAException(ClientMessage.CHECK_EMAIL_SERVER);
        }
        Setting setting = getRepository().getEntity(Setting.class, ConfigConstants.EMAIL_ENABLE_SERVICE);
        if (setting == null) {
            setting = new Setting();
            setting.setName(ConfigConstants.EMAIL_ENABLE_SERVICE);
            setting.setDescription("Whether the system sends the emails in its queue: 1 or 0.");
        }
        setting.setValue(enabled ? "1" : "0");
        setting.setActive(true);
        getRepository().saveEntity(setting);
    }

    @Override
    public int countWaiting() {
        return getRepository().getScalar(Integer.class, query("SELECT count(*)::int FROM system.email", null));
    }

    @Override
    public List<String> getDue() {
        List<String> due = getRepository().getScalarList(String.class,
                query("SELECT id FROM system.email WHERE time_to_send <= now() ORDER BY time_to_send, id LIMIT 200", null));
        return due == null ? List.of() : due;
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public void deliver(String id, MailLine line) {
        // Locked until the result is recorded, so that nobody else sends it, or takes it back, at the same moment
        String locked = getRepository().getScalar(String.class,
                query("SELECT id FROM system.email WHERE id = #{value} AND time_to_send <= now() FOR UPDATE SKIP LOCKED", id));
        if (locked == null) {
            return;
        }
        EmailTask email = getRepository().getEntity(EmailTask.class, id);
        boolean html = "html".equals(systemEJB.getSetting(ConfigConstants.EMAIL_BODY_FORMAT, "html"));
        int minutes = 0;
        String error = null;
        try {
            line.send(compose(email, line, html));
        } catch (MessagingException | UnsupportedEncodingException ex) {
            error = reason(ex);
            minutes = isFinal(ex) ? 0 : minutesToNext(email.getAttempt());
            LogUtility.log("Email " + id + " was not sent" + (minutes > 0 ? ", next attempt in " + minutes + " minutes: " : ", given up: ") + error);
        }
        LocalInfo.setUserName("mailer"); // nobody is logged in here, and the history should tell what did this
        if (error != null && minutes > 0) {
            email.setAttempt(email.getAttempt() + 1);
            email.setTimeToSend(Date.from(Instant.now().plus(minutes, ChronoUnit.MINUTES)));
            email.setError(error.substring(0, Math.min(error.length(), 5000)));
        } else {
            email.setEntityAction(EntityAction.DELETE);
            record(id, error);
        }
        getRepository().saveEntity(email);
    }

    /** The mail server's own words, if it gave any: they are in the last of the linked exceptions. */
    static String reason(Exception ex) {
        Exception last = ex;
        while (last instanceof MessagingException linked && linked.getNextException() != null) {
            last = linked.getNextException();
        }
        return StringUtility.isEmpty(last.getMessage()) ? last.getClass().getSimpleName() : last.getMessage().trim();
    }

    /** Puts the result on the attempt to serve a notice, or the request for information, that the email belongs to, if it does. */
    private void record(String emailId, String error) {
        Map<String, Object> params = new HashMap<>();
        params.put(CommonSqlProvider.PARAM_WHERE_PART, "email_id = #{value}");
        params.put("value", emailId);
        NotifyAttempt attempt = getRepository().getEntity(NotifyAttempt.class, params);
        if (attempt == null) {
            InfoRequest request = getRepository().getEntity(InfoRequest.class, params);
            if (request != null) {
                request.setParty(null);
                request.setEmailResult(error == null ? NotifyAttempt.SENT : NotifyAttempt.NOT_SENT);
                request.setEmailError(error);
                getRepository().saveEntity(request);
            }
            return;
        }
        attempt.setServedDate(new Date());
        attempt.setResultCode(error == null ? NotifyAttempt.SENT : NotifyAttempt.NOT_SENT);
        if (error != null) {
            attempt.setNotes("Not sent: " + error + "\n\n" + StringUtility.empty(attempt.getNotes()));
        }
        getRepository().saveEntity(attempt);
    }

    /** Minutes until the next attempt, or 0 if this was the last. */
    private int minutesToNext(int attempt) {
        int first = number(ConfigConstants.EMAIL_SEND_ATTEMPTS1, 2);
        int second = number(ConfigConstants.EMAIL_SEND_ATTEMPTS2, 2);
        if (attempt >= first + second + number(ConfigConstants.EMAIL_SEND_ATTEMPTS3, 1)) {
            return 0;
        }
        return Math.max(1, attempt < first ? number(ConfigConstants.EMAIL_SEND_INTERVAL1, 1)
                : attempt < first + second ? number(ConfigConstants.EMAIL_SEND_INTERVAL2, 120) : number(ConfigConstants.EMAIL_SEND_INTERVAL3, 1440));
    }

    private int number(String setting, int otherwise) {
        try {
            return Integer.parseInt(systemEJB.getSetting(setting, "").trim());
        } catch (NumberFormatException ex) {
            return otherwise;
        }
    }

    /** The address is wrong, or the mail server says it does not exist: trying again would only hide that for days. */
    private static boolean isFinal(Exception ex) {
        return ex instanceof AddressException || ex instanceof SendFailedException failed && failed.getInvalidAddresses() != null && failed.getInvalidAddresses().length > 0;
    }

    private static Message compose(EmailTask email, MailLine line, boolean html) throws MessagingException, UnsupportedEncodingException {
        MimeMessage message = new MimeMessage(line.session());
        message.setFrom(line.sender());
        InternetAddress to = new InternetAddress(email.getRecipient(), true);
        to.setPersonal(email.getRecipientName(), "UTF-8");
        message.setRecipient(Message.RecipientType.TO, to);
        if (!StringUtility.isEmpty(email.getCc())) {
            message.setRecipients(Message.RecipientType.CC, InternetAddress.parse(email.getCc()));
        }
        if (!StringUtility.isEmpty(email.getBcc())) {
            message.setRecipients(Message.RecipientType.BCC, InternetAddress.parse(email.getBcc()));
        }
        message.setSubject(email.getSubject(), "UTF-8");
        message.setSentDate(new Date());
        String kind = html ? "html" : "plain";
        if (email.getAttachment() == null || email.getAttachment().length == 0) {
            message.setText(StringUtility.empty(email.getBody()), "UTF-8", kind);
        } else {
            MimeBodyPart text = new MimeBodyPart();
            text.setText(StringUtility.empty(email.getBody()), "UTF-8", kind);
            MimeBodyPart file = new MimeBodyPart();
            file.setDataHandler(new DataHandler(new ByteArrayDataSource(email.getAttachment(), email.getAttachmentMimeType())));
            file.setFileName(email.getAttachmentName());
            message.setContent(new MimeMultipart(text, file));
        }
        message.saveChanges();
        return message;
    }

    private static Map<String, Object> query(String sql, String value) {
        Map<String, Object> params = new HashMap<>();
        params.put(CommonSqlProvider.PARAM_QUERY, sql);
        params.put("value", value);
        return params;
    }
}
