package org.sola.services.ejb.application.repository.entities;

import jakarta.persistence.Cacheable;
import jakarta.persistence.Table;
import org.sola.services.common.repository.DefaultSorter;
import org.sola.services.common.repository.entities.AbstractCodeEntity;

/** Code list: the kinds of proof that a notice was served. */
@Cacheable(false) // read fresh each time, so that a change in Web Admin counts at once
@Table(name = "notify_proof", schema = "application")
@DefaultSorter(sortString = "display_value")
public class NotifyProof extends AbstractCodeEntity {
}
