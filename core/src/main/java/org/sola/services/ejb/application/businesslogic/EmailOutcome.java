package org.sola.services.ejb.application.businesslogic;

import java.io.Serializable;
import java.util.Set;

/** What became of an email to several people, by the ids of the people to notify: queued, left out without a usable address, or left out as one is waiting already. */
public record EmailOutcome(Set<String> queued, Set<String> withoutAddress, Set<String> alreadyWaiting) implements Serializable {
}
