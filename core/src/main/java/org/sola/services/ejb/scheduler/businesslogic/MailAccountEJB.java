package org.sola.services.ejb.scheduler.businesslogic;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import java.security.GeneralSecurityException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import org.sola.common.RolesConstants;
import org.sola.common.SOLAException;
import org.sola.common.messaging.ClientMessage;
import org.sola.services.common.ejbs.AbstractEJB;
import org.sola.services.common.repository.CommonSqlProvider;
import org.sola.services.ejb.system.repository.entities.Setting;

/** SOLA had the mail account set up in the application server; here it is with the other settings. */
@Stateless
@EJB(name = "java:app/MailAccountEJBLocal", beanInterface = MailAccountEJBLocal.class)
public class MailAccountEJB extends AbstractEJB implements MailAccountEJBLocal {

    private static final String HOST = "email-server-host";
    private static final String PORT = "email-server-port";
    private static final String SECURITY = "email-server-security";
    private static final String USER = "email-server-user";
    private static final String PASSWORD = "email-server-password";
    private static final String ADDRESS = "email-sender-address";
    private static final String NAME = "email-sender-name";
    private static final String CONTACT = "email-office-contact";
    private static final Map<String, String> DESCRIPTIONS = Map.of(HOST, "Mail server that sends the emails.", PORT, "Port of the mail server.",
            SECURITY, "Encryption of the connection to the mail server: STARTTLS, TLS or NONE.", USER, "User name at the mail server. Empty if it needs no login.",
            PASSWORD, "Password at the mail server, encrypted. Change it on the Settings screen.", ADDRESS, "Address the emails are sent from.", NAME, "Name the emails are sent from.",
            CONTACT, "How people can reach the office, for use in emails.");

    @Override
    protected void postConstruct() {
        setEntityPackage(Setting.class.getPackage().getName());
    }

    @Override
    public MailAccount getAccount() {
        String host = read(HOST);
        return host.isEmpty() ? null : new MailAccount(host, Integer.valueOf(read(PORT)), MailAccount.Security.valueOf(read(SECURITY)), read(ADDRESS), read(NAME), read(USER), null, read(CONTACT));
    }

    @Override
    public boolean isPasswordSaved() {
        return !read(PASSWORD).isEmpty();
    }

    @Override
    @RolesAllowed(RolesConstants.ADMIN_MANAGE_SETTINGS)
    public void saveAccount(MailAccount account) {
        String host = trim(account.host());
        String user = trim(account.user());
        String address = trim(account.senderAddress());
        if (!host.matches("[A-Za-z0-9]([A-Za-z0-9.-]*[A-Za-z0-9])?") || account.port() == null || account.port() < 1 || account.port() > 65535 || account.security() == null
                || !address.matches("[^\\s@<>(),;:\"]+@[^\\s@<>(),;:\"]+\\.[^\\s@<>(),;:\"]+")) {
            throw new SOLAException(ClientMessage.CHECK_EMAIL_ACCOUNT);
        }
        String password = account.password() == null ? "" : account.password();
        if (user.isEmpty()) {
            write(PASSWORD, "");
        } else if (!password.isEmpty()) {
            try {
                write(PASSWORD, SecretText.encrypt(password, PASSWORD, key()));
            } catch (GeneralSecurityException ex) {
                throw new SOLAException(ClientMessage.CHECK_EMAIL_KEY, ex);
            }
        } else {
            MailAccount old = getAccount();
            if (!isPasswordSaved() || old == null || !old.host().equalsIgnoreCase(host) || !Objects.equals(old.port(), account.port()) || old.security() != account.security() || !old.user().equals(user)) {
                throw new SOLAException(ClientMessage.CHECK_EMAIL_PASSWORD);
            }
        }
        write(HOST, host);
        write(PORT, account.port().toString());
        write(SECURITY, account.security().name());
        write(USER, user);
        write(ADDRESS, address);
        write(NAME, trim(account.senderName()).replaceAll("\\p{Cntrl}+", " "));
        write(CONTACT, trim(account.contact()));
    }

    @Override
    public MailLine connect() throws MessagingException {
        MailAccount account = getAccount();
        if (account == null) {
            return null;
        }
        boolean login = !account.user().isEmpty();
        String password = null;
        if (login) {
            try {
                password = SecretText.decrypt(read(PASSWORD), PASSWORD, key());
            } catch (GeneralSecurityException ex) {
                throw new MessagingException("The saved password cannot be read. Type it again in the settings", ex);
            }
        }
        Properties mail = new Properties();
        mail.setProperty("mail.smtp.auth", String.valueOf(login));
        mail.setProperty("mail.smtp.connectiontimeout", "10000");
        mail.setProperty("mail.smtp.timeout", "60000");
        mail.setProperty("mail.smtp.writetimeout", "60000");
        mail.setProperty("mail.smtp.ssl.checkserveridentity", "true");
        mail.setProperty("mail.smtp.ssl.enable", String.valueOf(account.security() == MailAccount.Security.TLS));
        mail.setProperty("mail.smtp.starttls.enable", String.valueOf(account.security() == MailAccount.Security.STARTTLS));
        mail.setProperty("mail.smtp.starttls.required", String.valueOf(account.security() == MailAccount.Security.STARTTLS));
        mail.setProperty("mail.from", account.senderAddress());
        Session session = Session.getInstance(mail);
        Transport transport = session.getTransport("smtp");
        transport.connect(account.host(), account.port(), login ? account.user() : null, password);
        return new MailLine(session, transport, account);
    }

    /** From the environment: start.sh takes it from a file. */
    private static String key() {
        return System.getenv("SOLA_SETTINGS_KEY");
    }

    private static String trim(String text) {
        return text == null ? "" : text.trim();
    }

    /** Straight from the database, as SOLA's cache of settings can bring an old value back. */
    private String read(String name) {
        Map<String, Object> params = new HashMap<>();
        params.put(CommonSqlProvider.PARAM_QUERY, "SELECT vl FROM system.setting WHERE name = #{value} AND active");
        params.put("value", name);
        List<String> found = getRepository().getScalarList(String.class, params);
        return found == null || found.isEmpty() ? "" : found.get(0);
    }

    private void write(String name, String value) {
        Setting setting = getRepository().getEntity(Setting.class, name);
        if (setting == null) {
            setting = new Setting();
            setting.setName(name);
            setting.setDescription(DESCRIPTIONS.get(name));
        }
        setting.setValue(value);
        setting.setActive(true);
        getRepository().saveEntity(setting);
    }
}
