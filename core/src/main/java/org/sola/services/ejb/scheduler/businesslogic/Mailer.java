package org.sola.services.ejb.scheduler.businesslogic;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.ConcurrencyManagement;
import jakarta.ejb.ConcurrencyManagementType;
import jakarta.ejb.EJB;
import jakarta.ejb.Singleton;
import jakarta.ejb.Startup;
import jakarta.ejb.Timeout;
import jakarta.ejb.TimerConfig;
import jakarta.ejb.TimerService;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.io.UnsupportedEncodingException;
import java.util.Date;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.sola.common.ConfigConstants;
import org.sola.common.RolesConstants;
import org.sola.common.logging.LogUtility;
import org.sola.services.ejb.system.businesslogic.SystemEJBLocal;

/** Sends the queue at the interval in the setting "email-service-interval". */
@Singleton
@Startup
@ConcurrencyManagement(ConcurrencyManagementType.BEAN)
public class Mailer implements MailerLocal {

    @EJB
    private MailQueueEJBLocal queue;
    @EJB
    private MailAccountEJBLocal account;
    @EJB
    private SystemEJBLocal systemEJB;
    @Resource
    private TimerService timers;

    private final AtomicBoolean busy = new AtomicBoolean();
    private volatile String problem;

    @PostConstruct
    void start() {
        int seconds = 10;
        try {
            seconds = Math.max(1, Integer.parseInt(systemEJB.getSetting(ConfigConstants.EMAIL_SERVICE_INTERVAL, "10").trim()));
        } catch (NumberFormatException ex) {
            LogUtility.log("The setting " + ConfigConstants.EMAIL_SERVICE_INTERVAL + " is not a number, so 10 seconds is used.");
        }
        timers.createIntervalTimer(seconds * 1000L, seconds * 1000L, new TimerConfig(null, false));
    }

    @Timeout
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    void send() {
        if (!busy.compareAndSet(false, true)) {
            return;
        }
        try {
            if (queue.isEnabled()) {
                List<String> due = queue.getDue();
                if (!due.isEmpty()) {
                    send(due);
                }
            }
        } catch (Exception ex) { // whatever it is, the next round has to come
            note(ex);
        } finally {
            busy.set(false);
        }
    }

    /** While the mail server cannot be reached, the emails wait: that does not count as one of their attempts. */
    private void send(List<String> due) throws MessagingException {
        try (MailLine line = account.connect()) {
            if (line == null) {
                throw new MessagingException("No mail account is filled in");
            }
            problem = null;
            for (String id : due) {
                queue.deliver(id, line);
                if (!line.isOpen()) {
                    return; // the rest in the next round, with a new connection
                }
            }
        }
    }

    @Override
    @RolesAllowed(RolesConstants.ADMIN_MANAGE_SETTINGS)
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public String sendTest(String address) {
        try (MailLine line = account.connect()) {
            if (line == null) {
                return "No mail account is filled in";
            }
            MimeMessage message = new MimeMessage(line.session());
            message.setFrom(line.sender());
            message.setRecipient(Message.RecipientType.TO, new InternetAddress(address == null ? "" : address.trim(), true));
            message.setSubject("Test email from SOLA", "UTF-8");
            message.setSentDate(new Date());
            message.setText("This is a test. Sending emails from SOLA works.", "UTF-8");
            line.send(message);
            problem = null;
            return null;
        } catch (MessagingException | UnsupportedEncodingException ex) {
            return MailQueueEJB.reason(ex);
        }
    }

    /** Logged once, not at every round. */
    private void note(Exception ex) {
        String text = MailQueueEJB.reason(ex);
        if (!text.equals(problem)) {
            LogUtility.log("Emails cannot be sent: " + text, ex);
        }
        problem = text;
    }

    @Override
    public String getProblem() {
        return problem;
    }
}
