package org.sola.services.ejbs.admin.businesslogic;

import jakarta.annotation.security.PermitAll;
import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.sola.common.security.PasswordHash;
import org.sola.services.common.ejbs.AbstractEJB;
import org.sola.services.common.repository.CommonSqlProvider;

@Stateless
@PermitAll
@EJB(name = "java:app/LoginEJBLocal", beanInterface = LoginEJBLocal.class)
public class LoginEJB extends AbstractEJB implements LoginEJBLocal {

    /** Checked when there is no such user, so that the answer takes as long as for a real one. */
    private static final String NOBODY = PasswordHash.create("nobody");

    // system.active_users leaves out inactive users and expired passwords
    private static final String FIND_USER = "SELECT a.passwd AS legacy_hash, p.password_hash FROM system.active_users a "
            + "JOIN system.appuser u ON u.username = a.username LEFT JOIN system.appuser_password p ON p.appuser_id = u.id "
            + "WHERE a.username = #{username}";
    private static final String UPGRADE
            = "SELECT system.store_password(#{username}, #{newHash}, #{username}, #{legacyHash}) AS vl";
    private static final String FIND_ROLES = "SELECT rolename FROM system.user_roles WHERE username = #{username}";

    @Override
    public boolean startLogin(String userName) {
        return Boolean.TRUE.equals(query("SELECT system.start_login(#{username}) AS vl", Map.of("username", userName)).get(0).get("vl"));
    }

    @Override
    public void loginSucceeded(String userName) {
        Map<String, Object> params = new HashMap<>(Map.of("username", userName));
        params.put(CommonSqlProvider.PARAM_QUERY, "DELETE FROM system.login_attempt WHERE username = left(#{username}, 40)");
        getRepository().bulkUpdate(params);
    }

    @Override
    public boolean checkPassword(String userName, String password) {
        List<HashMap> found = query(FIND_USER, Map.of("username", userName));
        String hash = found.isEmpty() ? null : (String) found.get(0).get("password_hash");
        String legacyHash = found.isEmpty() || hash != null ? null : (String) found.get(0).get("legacy_hash");
        if (legacyHash == null) {
            return PasswordHash.matches(password, hash == null ? NOBODY : hash) && hash != null;
        }
        if (!PasswordHash.matchesLegacy(password, legacyHash)) {
            PasswordHash.matches(password, NOBODY);
            return false;
        }
        query(UPGRADE, Map.of("username", userName, "newHash", PasswordHash.create(password), "legacyHash", legacyHash));
        return true;
    }

    @Override
    public Set<String> getRoles(String userName) {
        Set<String> roles = new HashSet<>();
        for (HashMap row : query(FIND_ROLES, Map.of("username", userName))) {
            roles.add((String) row.get("rolename"));
        }
        return roles;
    }

    private List<HashMap> query(String sql, Map<String, Object> values) {
        Map<String, Object> params = new HashMap<>(values);
        params.put(CommonSqlProvider.PARAM_QUERY, sql);
        return getRepository().executeFunction(params);
    }
}
