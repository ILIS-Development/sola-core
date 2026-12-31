package org.sola.web;

import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import org.sola.common.RolesConstants;
import org.sola.services.ejb.application.repository.entities.Objection;
import org.sola.services.ejb.application.repository.entities.ObjectionPeriod;

/** The objections under a task: objection-list.xhtml?task=... */
@Named
@ViewScoped
public class ObjectionListBean extends TaskPage {

    private static final Set<String> SETTLED = Set.of("resolved", "closed", "withdrawn");

    private List<Objection> objections;
    private ObjectionPeriod objectionPeriod;

    public ObjectionListBean() {
        super(RolesConstants.SERVICE_START_OBJECTIONS);
    }

    public void load() throws IOException {
        if (open() != null) {
            objections = workflow.getObjections(getTask());
            objectionPeriod = workflow.getObjectionPeriod(getTask(), RolesConstants.SERVICE_START_OBJECTIONS);
        }
    }

    public String remove(String objectionId) {
        return attempt(() -> {
            workflow.removeObjection(getTask(), objectionId);
            return page("objection-list");
        });
    }

    /** Whether an objection was lodged in time, if the job has an objection period. */
    public String timing(Objection objection) {
        if (objectionPeriod == null) {
            return "";
        }
        if (!objectionPeriod.isLate(objection.getLodgedDate())) {
            return "In time";
        }
        return objection.getLateDecision() == null ? "Late, not decided" : "Late, " + objection.getLateDecision();
    }

    public List<Objection> getObjections() {
        return objections;
    }

    public long getUnsettled() {
        return objections == null ? 0 : objections.stream().filter(objection -> !SETTLED.contains(objection.getStatusCode())).count();
    }
}
