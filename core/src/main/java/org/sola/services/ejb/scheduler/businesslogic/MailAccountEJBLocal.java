package org.sola.services.ejb.scheduler.businesslogic;

import jakarta.ejb.Local;
import jakarta.mail.MessagingException;
import org.sola.services.common.ejbs.AbstractEJBLocal;

/** The account emails are sent with, kept in the settings. */
@Local
public interface MailAccountEJBLocal extends AbstractEJBLocal {

    /** The account without its password, or null if none is filled in. */
    MailAccount getAccount();

    boolean isPasswordSaved();

    /** Saves the account. An empty password keeps the saved one, but only for the same server and user, so that it cannot be sent to another. */
    void saveAccount(MailAccount account);

    /** Connects and logs in. Null if no account is filled in. */
    MailLine connect() throws MessagingException;
}
