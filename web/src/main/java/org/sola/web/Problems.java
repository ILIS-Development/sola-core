package org.sola.web;

import org.sola.common.SOLAException;
import org.sola.common.messaging.MessageUtility;
import org.sola.services.common.faults.FaultUtility;

/** Turns a refusal by the server code into words for the user. */
final class Problems {

    static final String CHANGED = "Someone else has changed this job since you opened it. Open it again to see their changes, then make yours.";

    private Problems() {
    }

    /** The message for a rule the job does not meet. Anything unexpected is passed on, to the "something went wrong" page and the log. */
    static String explain(RuntimeException ex) {
        if (FaultUtility.isOptimisticLocking(ex, FaultUtility.getStackTraceAsString(ex))) {
            return CHANGED;
        }
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof SOLAException && cause.getMessage() != null && cause.getMessage().startsWith("clichck")) {
                return MessageUtility.getLocalizedMessageText(cause.getMessage(), Labels.LANGUAGE);
            }
        }
        throw ex;
    }
}
