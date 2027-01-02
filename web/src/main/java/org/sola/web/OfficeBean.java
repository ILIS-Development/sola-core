package org.sola.web;

import jakarta.ejb.EJB;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;
import java.io.IOException;
import java.io.InputStream;
import java.io.Serializable;
import java.io.UncheckedIOException;
import java.util.Base64;
import org.sola.common.RolesConstants;
import org.sola.services.ejb.system.businesslogic.OfficeEJBLocal;
import org.sola.services.ejb.system.repository.entities.Office;

/** The details of the office for the top of its letters: office.xhtml, for users with the role for the settings. */
@Named
@ViewScoped
public class OfficeBean implements Serializable {

    private static final String PAGE = "/office.xhtml?faces-redirect=true";

    @EJB
    private transient OfficeEJBLocal offices;

    private String name;
    private String address;
    private String phone;
    private String email;
    private String picture;
    private int rowVersion;
    private transient Part file;

    public void load() throws IOException {
        if (!TaskPage.external().isUserInRole(RolesConstants.ADMIN_MANAGE_SETTINGS)) {
            TaskPage.refuse(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        Office office = offices.getOffice();
        if (office != null) {
            name = office.getName();
            address = office.getAddress();
            phone = office.getPhone();
            email = office.getEmail();
            rowVersion = office.getRowVersion();
            picture = office.getLogo() == null ? null : "data:image/png;base64," + Base64.getEncoder().encodeToString(office.getLogo());
        }
    }

    public String save() {
        return TaskPage.attempt(() -> {
            offices.saveOffice(name, address, phone, email, contents(), rowVersion);
            TaskPage.tell("Saved. New letters have these details.");
            return PAGE;
        });
    }

    public String removeLogo() {
        return TaskPage.attempt(() -> {
            offices.removeLogo(rowVersion);
            TaskPage.tell("New letters have the SOLA logo.");
            return PAGE;
        });
    }

    private byte[] contents() {
        if (file == null || file.getSize() == 0) {
            return null;
        }
        try (InputStream in = file.getInputStream()) {
            return in.readAllBytes();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    /** The logo of the office as the page shows it, or null if it has none. */
    public String getPicture() {
        return picture;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public Part getFile() {
        return file;
    }

    public void setFile(Part file) {
        this.file = file;
    }
}
