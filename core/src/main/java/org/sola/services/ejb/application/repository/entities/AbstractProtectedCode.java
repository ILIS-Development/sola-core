package org.sola.services.ejb.application.repository.entities;

import jakarta.persistence.Column;
import org.sola.services.common.repository.entities.AbstractCodeEntity;

/** An entry of a code list that can be protected, so that only users with the role for that can change it. */
public abstract class AbstractProtectedCode extends AbstractCodeEntity {

    @Column(name = "is_protected")
    private boolean locked;

    public boolean isLocked() {
        return locked;
    }

    public void setLocked(boolean locked) {
        this.locked = locked;
    }
}
