package org.sola.services.ejb.system.businesslogic;

import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.EJB;
import jakarta.ejb.Singleton;
import jakarta.ejb.Startup;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.TimeZone;
import org.sola.common.RolesConstants;
import org.sola.common.SOLAException;
import org.sola.common.logging.LogUtility;
import org.sola.common.messaging.ClientMessage;
import org.sola.services.common.ejbs.AbstractEJB;
import org.sola.services.common.repository.CommonSqlProvider;
import org.sola.services.common.repository.DatabaseConnectionManager;
import org.sola.services.ejb.system.repository.entities.Setting;

/** SOLA stores times without a zone, as the clock of the server showed them. So the whole application is put on the time of the office. */
@Singleton
@Startup
@EJB(name = "java:app/LocalTimeEJBLocal", beanInterface = LocalTimeEJBLocal.class)
public class LocalTimeEJB extends AbstractEJB implements LocalTimeEJBLocal {

    static final String SETTING = "time-zone";

    @Override
    protected void postConstruct() {
        setEntityPackage(Setting.class.getPackage().getName());
        String zone = scalar(String.class, "SELECT vl FROM system.setting WHERE name = #{value} AND active", SETTING);
        if (zone == null) {
            return;
        }
        if (isKnown(zone)) {
            use(zone);
        } else {
            LogUtility.log("The setting " + SETTING + " is not a time zone, so it is not used: " + zone);
        }
    }

    @Override
    @PermitAll
    public String getZone() {
        return TimeZone.getDefault().getID();
    }

    @Override
    @RolesAllowed(RolesConstants.ADMIN_MANAGE_SETTINGS)
    public void setZone(String zone) {
        if (zone == null || !isKnown(zone)) {
            throw new SOLAException(ClientMessage.CHECK_TIME_ZONE);
        }
        Setting setting = getRepository().getEntity(Setting.class, SETTING);
        if (setting == null) {
            setting = new Setting();
            setting.setName(SETTING);
            setting.setDescription("Time zone of the office, such as Pacific/Guadalcanal. Dates, deadlines and the times of changes follow it.");
        }
        setting.setValue(zone);
        setting.setActive(true);
        getRepository().saveEntity(setting);
        use(zone);
    }

    private static void use(String zone) {
        TimeZone.setDefault(TimeZone.getTimeZone(zone));
        DatabaseConnectionManager.setTimeZone(zone);
    }

    /** Known to Java and to the database, which both use it. */
    private boolean isKnown(String zone) {
        return ZoneId.getAvailableZoneIds().contains(zone)
                && scalar(Integer.class, "SELECT count(*)::int FROM pg_timezone_names WHERE name = #{value}", zone) == 1;
    }

    private <T> T scalar(Class<T> type, String sql, String value) {
        Map<String, Object> params = new HashMap<>();
        params.put(CommonSqlProvider.PARAM_QUERY, sql);
        params.put("value", value);
        return getRepository().getScalar(type, params);
    }
}
