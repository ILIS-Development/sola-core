package org.sola.services.ejb.application.businesslogic;

/** How many documents of a valuation got its new level, and how many kept theirs. */
public record LevelOutcome(int changed, int kept) {
}
