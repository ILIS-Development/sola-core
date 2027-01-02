package org.sola.services.ejb.application.businesslogic;

/** The wording of a letter, with fields to fill in, and whether to write also to people without a postal address, for delivery by hand. */
public record LetterDetails(String heading, String text, boolean withoutAddress) {
}
