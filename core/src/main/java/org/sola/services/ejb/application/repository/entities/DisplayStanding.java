package org.sola.services.ejb.application.repository.entities;

/** How a public display stands on a given day. The business rule display-all-finished makes the same test for what is finished. */
public enum DisplayStanding {
    NO_DATES("No dates yet"), COMING("Not started yet"), ON_DISPLAY("On display now"), ENDED("Display ended"), WITHDRAWN("Withdrawn"),
    NOT_READY("Date reached, but not marked Ready");

    private final String label;

    DisplayStanding(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public boolean isFinished() {
        return this == ENDED || this == WITHDRAWN;
    }
}
