package org.sola.web;

import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import org.sola.common.RolesConstants;
import org.sola.services.ejb.application.repository.entities.Objection;

/** The objections under a task: objection-list.xhtml?task=... */
@Named
@ViewScoped
public class ObjectionListBean extends TaskPage {

    private static final Set<String> SETTLED = Set.of("resolved", "closed", "withdrawn");

    private List<Objection> objections;

    public ObjectionListBean() {
        super(RolesConstants.SERVICE_START_OBJECTIONS);
    }

    public void load() throws IOException {
        if (open() != null) {
            objections = workflow.getObjections(getTask());
        }
    }

    public String remove(String objectionId) {
        return attempt(() -> {
            workflow.removeObjection(getTask(), objectionId);
            return page("objection-list");
        });
    }

    public List<Objection> getObjections() {
        return objections;
    }

    public long getUnsettled() {
        return objections == null ? 0 : objections.stream().filter(objection -> !SETTLED.contains(objection.getStatusCode())).count();
    }
}
