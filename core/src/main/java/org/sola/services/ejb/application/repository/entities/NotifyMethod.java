package org.sola.services.ejb.application.repository.entities;

import jakarta.persistence.Cacheable;
import jakarta.persistence.Table;
import org.sola.services.common.repository.DefaultSorter;
import org.sola.services.common.repository.entities.AbstractCodeEntity;

/** Code list: the means by which a notice can be served. */
@Cacheable(false) // read fresh each time, so that a change in Web Admin counts at once
@Table(name = "notify_method", schema = "application")
@DefaultSorter(sortString = "display_value")
public class NotifyMethod extends AbstractCodeEntity {

    /** The means the system can serve a notice by itself. */
    public static final String EMAIL = "email";
}
