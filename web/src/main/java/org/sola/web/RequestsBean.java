package org.sola.web;

import jakarta.ejb.EJB;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.Serializable;
import java.util.List;
import org.sola.common.RolesConstants;
import org.sola.services.ejb.application.businesslogic.InfoRequestEJBLocal;
import org.sola.services.ejb.application.repository.entities.InfoRequest;

/** The requests for information that wait for a reply, on all jobs: requests.xhtml */
@Named
@ViewScoped
public class RequestsBean implements Serializable {

    private static final int PAGE = 50;

    @EJB
    private transient InfoRequestEJBLocal requests;

    private List<InfoRequest> waiting;
    private int from;
    private int total;

    public void load() throws IOException {
        if (!TaskPage.external().isUserInRole(RolesConstants.APPLICATION_VIEW_APPS)) {
            TaskPage.refuse(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        total = requests.countWaiting();
        waiting = requests.getWaiting(from, PAGE);
    }

    public List<InfoRequest> getWaiting() {
        return waiting;
    }

    public int getTotal() {
        return total;
    }

    public int getFrom() {
        return from;
    }

    public void setFrom(int from) {
        this.from = Math.max(from, 0);
    }

    public int getPrevious() {
        return Math.max(from - PAGE, 0);
    }

    public int getNext() {
        return from + PAGE;
    }
}
