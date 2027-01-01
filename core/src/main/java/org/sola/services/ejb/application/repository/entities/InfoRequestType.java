package org.sola.services.ejb.application.repository.entities;

import jakarta.persistence.Cacheable;
import jakarta.persistence.Table;
import org.sola.services.common.repository.DefaultSorter;

/** Code list: the kinds of request for information or corrections, each with the usual time to reply. */
@Cacheable(false) // read fresh each time, so that a change in Web Admin counts at once
@Table(name = "info_request_type", schema = "application")
@DefaultSorter(sortString = "display_value")
public class InfoRequestType extends AbstractPeriodType {
}
