package org.sola.web;

import jakarta.ejb.EJB;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.model.SelectItem;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.Serializable;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.sola.common.RolesConstants;
import org.sola.services.ejb.scheduler.businesslogic.MailAccount;
import org.sola.services.ejb.scheduler.businesslogic.MailAccountEJBLocal;
import org.sola.services.ejb.scheduler.businesslogic.MailQueueEJBLocal;
import org.sola.services.ejb.scheduler.businesslogic.MailerLocal;
import org.sola.services.ejb.system.businesslogic.LocalTimeEJBLocal;

/** Settings of the whole system, for users with the role Web Admin asks for. The time zone, and the sending of emails. */
@Named
@ViewScoped
public class SettingsBean implements Serializable {

    @EJB
    private transient LocalTimeEJBLocal time;

    @EJB
    private transient MailQueueEJBLocal mail;
    @EJB
    private transient MailerLocal mailer;
    @EJB
    private transient MailAccountEJBLocal account;

    private String zone;
    private boolean emailOn;
    private String host;
    private Integer port = 587;
    private MailAccount.Security security = MailAccount.Security.STARTTLS;
    private String senderAddress;
    private String senderName;
    private String contact;
    private String user;
    private transient String password;
    private String testAddress;

    public void load() throws IOException {
        if (TaskPage.external().isUserInRole(RolesConstants.ADMIN_MANAGE_SETTINGS)) {
            zone = time.getZone();
            emailOn = mail.isEnabled();
            MailAccount saved = account.getAccount();
            if (saved != null) {
                host = saved.host();
                port = saved.port();
                security = saved.security();
                senderAddress = saved.senderAddress();
                senderName = saved.senderName();
                user = saved.user();
                contact = saved.contact();
            }
        } else {
            TaskPage.refuse(HttpServletResponse.SC_FORBIDDEN);
        }
    }

    public String save() {
        return TaskPage.attempt(() -> {
            time.setZone(zone);
            TaskPage.tell("Saved. The local time is now " + getNow() + ".");
            return "/settings.xhtml?faces-redirect=true";
        });
    }

    public String saveEmail() {
        return TaskPage.attempt(() -> {
            mail.setEnabled(emailOn);
            TaskPage.tell(emailOn ? "Saved. Sending emails is switched on." : "Saved. Sending emails is switched off. Any in the queue wait.");
            return "/settings.xhtml?faces-redirect=true";
        });
    }

    public String saveAccount() {
        return TaskPage.attempt(() -> {
            account.saveAccount(new MailAccount(host, port, security, senderAddress, senderName, user, password, contact));
            TaskPage.tell("The mail account is saved. To check it, send a test email.");
            return "/settings.xhtml?faces-redirect=true";
        });
    }

    public String sendTest() {
        String failed = mailer.sendTest(testAddress);
        if (failed == null) {
            TaskPage.tell("The mail server accepted the test email.");
        } else {
            TaskPage.tell(FacesMessage.SEVERITY_ERROR, "The test email was not sent: " + failed);
        }
        return "/settings.xhtml?faces-redirect=true";
    }

    public MailAccount.Security[] getSecurities() {
        return MailAccount.Security.values();
    }

    public boolean isPasswordSaved() {
        return account.isPasswordSaved();
    }

    public int getWaiting() {
        return mail.countWaiting();
    }

    public String getProblem() {
        return mailer.getProblem();
    }

    public boolean isEmailOn() {
        return emailOn;
    }

    public void setEmailOn(boolean emailOn) {
        this.emailOn = emailOn;
    }

    public String getNow() {
        return DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH).format(Instant.now().atZone(ZoneId.systemDefault()));
    }

    /** Places, such as Pacific/Guadalcanal, and UTC. The other names Java knows are old or do not follow summer time. */
    public List<SelectItem> getZones() {
        return ZoneId.getAvailableZoneIds().stream().filter(id -> id.equals("UTC") || id.equals(zone) || id.matches("(Africa|America|Antarctica|Asia|Atlantic|Australia|Europe|Indian|Pacific)/.+"))
                .sorted().map(SelectItem::new).toList();
    }

    public String getZone() {
        return zone;
    }

    public void setZone(String zone) {
        this.zone = zone;
    }

    public String getHost() {
        return host;
    }

    public void setHost(String host) {
        this.host = host;
    }

    public Integer getPort() {
        return port;
    }

    public void setPort(Integer port) {
        this.port = port;
    }

    public MailAccount.Security getSecurity() {
        return security;
    }

    public void setSecurity(MailAccount.Security security) {
        this.security = security;
    }

    public String getSenderAddress() {
        return senderAddress;
    }

    public void setSenderAddress(String senderAddress) {
        this.senderAddress = senderAddress;
    }

    public String getSenderName() {
        return senderName;
    }

    public void setSenderName(String senderName) {
        this.senderName = senderName;
    }

    public String getContact() {
        return contact;
    }

    public void setContact(String contact) {
        this.contact = contact;
    }

    public String getUser() {
        return user;
    }

    public void setUser(String user) {
        this.user = user;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getTestAddress() {
        return testAddress;
    }

    public void setTestAddress(String testAddress) {
        this.testAddress = testAddress;
    }
}
