package org.sola.web;

import jakarta.ejb.EJB;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.security.enterprise.authentication.mechanism.http.CustomFormAuthenticationMechanismDefinition;
import jakarta.security.enterprise.authentication.mechanism.http.LoginToContinue;
import jakarta.security.enterprise.credential.UsernamePasswordCredential;
import jakarta.security.enterprise.identitystore.CredentialValidationResult;
import jakarta.security.enterprise.identitystore.IdentityStore;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.sola.services.ejbs.admin.businesslogic.LoginEJBLocal;

/**
 * Connects the server's login to SOLA's own users, groups and roles. A central government login service could later replace this class.
 */
@CustomFormAuthenticationMechanismDefinition(
        loginToContinue = @LoginToContinue(loginPage = "/login.xhtml", errorPage = "", useForwardToLogin = false))
@ApplicationScoped
public class SolaIdentityStore implements IdentityStore {

    private static final Logger LOG = Logger.getLogger(SolaIdentityStore.class.getName());

    @EJB
    private LoginEJBLocal login;

    public CredentialValidationResult validate(UsernamePasswordCredential credential) {
        String userName = credential.getCaller();
        if (!login.startLogin(userName) || !login.checkPassword(userName, credential.getPasswordAsString())) {
            // Line breaks removed so that a made-up user name cannot forge log entries
            LOG.log(Level.WARNING, "Login refused for user \"{0}\"", userName.replaceAll("\\p{Cntrl}", "?"));
            return CredentialValidationResult.INVALID_RESULT;
        }
        login.loginSucceeded(userName);
        return new CredentialValidationResult(userName, login.getRoles(userName));
    }
}
