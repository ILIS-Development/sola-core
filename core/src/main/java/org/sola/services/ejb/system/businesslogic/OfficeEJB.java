package org.sola.services.ejb.system.businesslogic;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.OptimisticLockException;
import org.sola.common.RolesConstants;
import org.sola.common.SOLAException;
import org.sola.common.messaging.ClientMessage;
import org.sola.services.common.ejbs.AbstractEJB;
import org.sola.services.ejb.system.repository.entities.Office;

@Stateless
@EJB(name = "java:app/OfficeEJBLocal", beanInterface = OfficeEJBLocal.class)
public class OfficeEJB extends AbstractEJB implements OfficeEJBLocal {

    @Override
    protected void postConstruct() {
        setEntityPackage(Office.class.getPackage().getName());
    }

    @Override
    public Office getOffice() {
        return getRepository().getEntity(Office.class, Office.ID);
    }

    @Override
    @RolesAllowed(RolesConstants.ADMIN_MANAGE_SETTINGS)
    public void saveOffice(String name, String address, String phone, String email, byte[] newLogo, int rowVersion) {
        Office office = current(rowVersion);
        office.setName(trim(name));
        office.setAddress(trim(address));
        office.setPhone(trim(phone));
        office.setEmail(trim(email));
        if (office.getName() == null || office.getName().length() > 100 || tooLong(office.getAddress(), 500) || tooLong(office.getPhone(), 100) || tooLong(office.getEmail(), 250)
                || office.getEmail() != null && !office.getEmail().matches("[^\\s@<>(),;:\"]+@[^\\s@<>(),;:\"]+\\.[^\\s@<>(),;:\"]+")) {
            throw new SOLAException(ClientMessage.CHECK_OFFICE);
        }
        if (newLogo != null) {
            office.setLogo(LogoImage.toPng(newLogo));
        }
        getRepository().saveEntity(office);
    }

    @Override
    @RolesAllowed(RolesConstants.ADMIN_MANAGE_SETTINGS)
    public void removeLogo(int rowVersion) {
        Office office = current(rowVersion);
        if (office.getLogo() != null) {
            office.setLogo(null);
            getRepository().saveEntity(office);
        }
    }

    private Office current(int rowVersion) {
        Office office = getOffice();
        if ((office == null ? 0 : office.getRowVersion()) != rowVersion) {
            throw new OptimisticLockException();
        }
        return office == null ? new Office() : office;
    }

    private static boolean tooLong(String text, int most) {
        return text != null && text.length() > most;
    }

    private static String trim(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
