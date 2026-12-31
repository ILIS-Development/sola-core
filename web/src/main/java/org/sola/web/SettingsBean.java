package org.sola.web;

import jakarta.ejb.EJB;
import jakarta.faces.model.SelectItem;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.Serializable;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.sola.common.RolesConstants;
import org.sola.services.ejb.system.businesslogic.LocalTimeEJBLocal;

/** Settings of the whole system, for users with the role Web Admin asks for. Only the time zone so far. */
@Named
@ViewScoped
public class SettingsBean implements Serializable {

    @EJB
    private transient LocalTimeEJBLocal time;

    private String zone;

    public void load() throws IOException {
        if (TaskPage.external().isUserInRole(RolesConstants.ADMIN_MANAGE_SETTINGS)) {
            zone = time.getZone();
        } else {
            TaskPage.refuse(HttpServletResponse.SC_FORBIDDEN);
        }
    }

    public String save() {
        return TaskPage.attempt(() -> {
            time.setZone(zone);
            TaskPage.tell("Saved. The local time is now " + getNow() + ".");
            return "/settings.xhtml?faces-redirect=true";
        });
    }

    public String getNow() {
        return DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH).format(Instant.now().atZone(ZoneId.systemDefault()));
    }

    /** Places, such as Pacific/Guadalcanal, and UTC. The other names Java knows are old or do not follow summer time. */
    public List<SelectItem> getZones() {
        return ZoneId.getAvailableZoneIds().stream().filter(id -> id.equals("UTC") || id.equals(zone) || id.matches("(Africa|America|Antarctica|Asia|Atlantic|Australia|Europe|Indian|Pacific)/.+"))
                .sorted().map(SelectItem::new).toList();
    }

    public String getZone() {
        return zone;
    }

    public void setZone(String zone) {
        this.zone = zone;
    }
}
