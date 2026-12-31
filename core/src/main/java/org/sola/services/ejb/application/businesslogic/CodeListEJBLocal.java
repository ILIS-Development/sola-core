package org.sola.services.ejb.application.businesslogic;

import jakarta.ejb.Local;
import java.util.List;
import org.sola.services.common.ejbs.AbstractEJBLocal;
import org.sola.services.common.repository.entities.AbstractCodeEntity;

/** Looking after code lists, as in SOLA Web Admin. Only the lists of {@link CodeList} so far. */
@Local
public interface CodeListEJBLocal extends AbstractEJBLocal {

    /** All entries, also those switched off. */
    List<? extends AbstractCodeEntity> getEntries(CodeList list, String languageCode);

    /** Adds an entry, or changes the name, description and status of one. Names in other languages are kept. Entries in use cannot be lost: there is no delete.
     * The length and unit are only for objection periods. */
    void saveEntry(CodeList list, boolean isNew, String code, String name, String description, boolean active, Integer length, String unit,
            String languageCode);
}
