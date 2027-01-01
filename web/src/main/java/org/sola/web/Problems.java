package org.sola.web;

import java.util.stream.Collectors;
import org.sola.common.SOLAException;
import org.sola.common.messaging.MessageUtility;
import org.sola.services.common.br.ValidationResult;
import org.sola.services.common.faults.FaultUtility;
import org.sola.services.common.faults.SOLAValidationException;

/** Turns a refusal by the server code into words for the user. */
final class Problems {

    static final String CHANGED = "Someone else has changed this since you opened it. Open it again to see their changes, then make yours.";

    private Problems() {
    }

    /** The message for a rule the job does not meet. Anything unexpected is passed on, to the "something went wrong" page and the log. */
    static String explain(RuntimeException ex) {
        if (FaultUtility.isOptimisticLocking(ex, FaultUtility.getStackTraceAsString(ex))) {
            return CHANGED;
        }
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof SOLAValidationException failed) {
                return failed.getValidationResultList().stream().filter(result -> !result.isSuccessful()).map(ValidationResult::getFeedback)
                        .collect(Collectors.joining(" "));
            }
        }
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof SOLAException refused && cause.getMessage() != null && cause.getMessage().startsWith("clichck")) {
                return MessageUtility.getLocalizedMessageText(cause.getMessage(), Labels.LANGUAGE, refused.getMessageParameters());
            }
        }
        throw ex;
    }
}
