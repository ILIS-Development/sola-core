package org.sola.services.ejb.scheduler.businesslogic;

import jakarta.ejb.Local;
import java.util.List;
import org.sola.services.common.ejbs.AbstractEJBLocal;

/** SOLA's queue of emails, system.email. */
@Local
public interface MailQueueEJBLocal extends AbstractEJBLocal {

    /** The setting "email-enable-email-service". */
    boolean isEnabled();

    void setEnabled(boolean enabled);

    /** How many emails are in the queue. */
    int countWaiting();

    /** The emails to send now, the oldest first, at most 200. */
    List<String> getDue();

    /** Sends one email in a transaction of its own, and records the result. */
    void deliver(String id, MailLine line);
}
