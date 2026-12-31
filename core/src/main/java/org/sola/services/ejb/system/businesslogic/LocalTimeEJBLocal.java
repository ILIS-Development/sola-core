package org.sola.services.ejb.system.businesslogic;

import jakarta.ejb.Local;
import org.sola.services.common.ejbs.AbstractEJBLocal;

/** The time zone of the office, setting "time-zone". Dates, deadlines and the times of changes follow it. */
@Local
public interface LocalTimeEJBLocal extends AbstractEJBLocal {

    /** The zone in use, such as Pacific/Guadalcanal. Without the setting it is that of the server. */
    String getZone();

    /** Saves the setting and uses it at once. Times recorded earlier are not converted. */
    void setZone(String zone);
}
