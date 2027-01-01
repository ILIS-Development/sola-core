package org.sola.web;

import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import java.io.IOException;
import java.util.List;
import org.sola.common.RolesConstants;
import org.sola.services.ejb.application.repository.entities.PublicDisplayItem;

/** The public displays under a task: display-list.xhtml?task=... */
@Named
@ViewScoped
public class DisplayListBean extends TaskPage {

    private List<PublicDisplayItem> items;

    public DisplayListBean() {
        super(RolesConstants.SERVICE_START_PUBLIC_DISPLAY);
    }

    public void load() throws IOException {
        if (open() != null) {
            items = workflow.getDisplays(getTask());
        }
    }

    public String remove(String itemId) {
        return attempt(() -> {
            workflow.removeDisplay(getTask(), itemId);
            return page("display-list");
        });
    }

    /** Fills the date in on the form for the objection period. Nothing is saved until the user presses Save there. */
    public void usePeriodStart(PublicDisplayItem item) {
        getPeriod().startOn(item.getDisplayFrom());
        FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(FacesMessage.SEVERITY_INFO, "The start date is filled in under Objection period: "
                + day(item.getDisplayFrom()) + ". Check the process and length, then press \"Save the period\". Nothing is saved yet.", null));
    }

    public List<PublicDisplayItem> getItems() {
        return items;
    }

    public long getUnfinished() {
        return items == null ? 0 : items.stream().filter(item -> !item.getStanding().isFinished()).count();
    }
}
