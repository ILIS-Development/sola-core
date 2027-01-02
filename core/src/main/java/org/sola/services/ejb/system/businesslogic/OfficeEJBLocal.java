package org.sola.services.ejb.system.businesslogic;

import jakarta.ejb.Local;
import org.sola.services.common.ejbs.AbstractEJBLocal;
import org.sola.services.ejb.system.repository.entities.Office;

/** The details of the office, for its letters. */
@Local
public interface OfficeEJBLocal extends AbstractEJBLocal {

    /** Null until an administrator has filled it in. */
    Office getOffice();

    /** Keeps the logo there is, unless another one is given: a PNG or JPG picture. The row version is that of the details the user saw, or 0. */
    void saveOffice(String name, String address, String phone, String email, byte[] newLogo, int rowVersion);

    /** Goes back to the SOLA logo. */
    void removeLogo(int rowVersion);
}
