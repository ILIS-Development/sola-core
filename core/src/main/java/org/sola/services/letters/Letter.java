package org.sola.services.letters;

/** One letter, ready to print. The address can be null, for delivery by hand. */
public record Letter(String person, String address, String heading, String text) {
}
