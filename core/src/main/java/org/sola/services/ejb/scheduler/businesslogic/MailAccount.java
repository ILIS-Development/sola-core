package org.sola.services.ejb.scheduler.businesslogic;

import java.io.Serializable;

/** The account emails are sent with. The user is empty if the mail server needs no login. The password is only filled in to change it: a saved one is never given back.
 * The contact is how people can reach the office, for use in emails. */
public record MailAccount(String host, Integer port, Security security, String senderAddress, String senderName, String user, String password, String contact) implements Serializable {

    /** How the connection is encrypted. If the mail server does not do it, nothing is sent. */
    public enum Security {
        STARTTLS("STARTTLS (port 587)"), TLS("TLS (port 465)"), NONE("None (own network only)");

        private final String label;

        Security(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    @Override
    public String toString() {
        return host + ", from " + senderAddress;
    }
}
