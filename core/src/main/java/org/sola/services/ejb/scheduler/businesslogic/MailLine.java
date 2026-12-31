package org.sola.services.ejb.scheduler.businesslogic;

import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import java.io.UnsupportedEncodingException;

/** An open connection to the mail server. */
public record MailLine(Session session, Transport transport, MailAccount account) implements AutoCloseable {

    InternetAddress sender() throws UnsupportedEncodingException {
        return new InternetAddress(account.senderAddress(), account.senderName(), "UTF-8");
    }

    void send(Message message) throws MessagingException {
        transport.sendMessage(message, message.getAllRecipients());
    }

    boolean isOpen() {
        return transport.isConnected();
    }

    @Override
    public void close() throws MessagingException {
        transport.close();
    }
}
