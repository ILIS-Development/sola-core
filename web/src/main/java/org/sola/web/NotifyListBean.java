package org.sola.web;

import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.sola.common.RolesConstants;
import org.sola.services.ejb.application.repository.entities.Notify;

/** The people to notify under a task: notify-list.xhtml?task=... */
@Named
@ViewScoped
public class NotifyListBean extends TaskPage {

    private static final int PAGE = 50;

    private List<Notify> people;
    private int from;
    private String name;
    private int total;

    public NotifyListBean() {
        super(RolesConstants.SERVICE_START_NOTIFY);
    }

    public void load() throws IOException {
        if (open() != null) {
            total = workflow.countPeopleToNotify(getTask(), name);
            people = workflow.getPeopleToNotify(getTask(), name, from, PAGE);
        }
    }

    public String find() {
        return attempt(() -> {
            int added = workflow.findPeopleToNotify(getTask());
            tell(added == 0 ? "Nobody new was found on the job's properties." : added == 1 ? "1 person added." : added + " people added.");
            return page("notify-list");
        });
    }

    public String remove(String notifyId) {
        return attempt(() -> {
            workflow.removeNotify(getTask(), notifyId);
            return filter();
        });
    }

    public List<Notify> getPeople() {
        return people;
    }

    /** Shows the list again, filtered by the name typed. */
    public String filter() {
        return page("notify-list") + (name == null ? "" : "&name=" + URLEncoder.encode(name, StandardCharsets.UTF_8));
    }

    public int getFrom() {
        return from;
    }

    public void setFrom(int from) {
        this.from = Math.max(from, 0);
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getTotal() {
        return total;
    }

    public int getPrevious() {
        return Math.max(from - PAGE, 0);
    }

    public int getNext() {
        return from + PAGE;
    }
}
