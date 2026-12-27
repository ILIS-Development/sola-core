package org.sola.services.ejbs.admin.businesslogic;

import jakarta.ejb.Local;
import java.util.Set;

/** Checks passwords at login. For the login page's use; not a service to expose. */
@Local
public interface LoginEJBLocal {

    /** Counts a login attempt. False if there were too many lately: then the password must not be checked at all. */
    boolean startLogin(String userName);

    /** Forgets the user's earlier attempts, after a successful login. */
    void loginSucceeded(String userName);

    /** True if the user is active, their password has not expired and the password is right. Upgrades an old hash. */
    boolean checkPassword(String userName, String password);

    Set<String> getRoles(String userName);
}
