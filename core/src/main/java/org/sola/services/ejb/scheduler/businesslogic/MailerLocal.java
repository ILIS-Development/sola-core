package org.sola.services.ejb.scheduler.businesslogic;

import jakarta.ejb.Local;

/** Sends the emails in the queue, every few seconds. */
@Local
public interface MailerLocal {

    /** Sends a test email at once, whether or not sending is switched on. Gives the reason if that failed, or null. */
    String sendTest(String address);

    /** Why the mail server could not be reached the last time, or null. */
    String getProblem();
}
