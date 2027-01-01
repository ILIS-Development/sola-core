package org.sola.services.ejb.application.businesslogic;

import jakarta.ejb.Local;
import java.util.List;
import org.sola.services.common.ejbs.AbstractEJBLocal;
import org.sola.services.ejb.application.repository.entities.AbstractProtectedCode;

/** Looking after code lists, as in SOLA Web Admin. Only the lists of {@link CodeList} so far. */
@Local
public interface CodeListEJBLocal extends AbstractEJBLocal {

    /** All entries, also those switched off. */
    List<? extends AbstractProtectedCode> getEntries(CodeList list, String languageCode);

    /** Adds an entry, or changes the name, description and status of one. Names in other languages are kept. Entries in use cannot be lost: there is no delete.
     * A protected entry, and the protection itself, can only be changed with the role for that.
     * A template cannot have a field that is not filled in where it is used. */
    void saveEntry(CodeList list, CodeEntry details, String languageCode);
}
