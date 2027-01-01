package org.sola.services.ejb.application.repository.entities;

import jakarta.persistence.Cacheable;
import jakarta.persistence.Table;
import org.sola.services.common.repository.DefaultSorter;

/** Code list: the processes that allow objections, each with its usual period. */
@Cacheable(false) // read fresh each time, so that a change in Web Admin counts at once
@Table(name = "objection_period_type", schema = "application")
@DefaultSorter(sortString = "display_value")
public class ObjectionPeriodType extends AbstractPeriodType {
}
