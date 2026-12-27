/**
 * ******************************************************************************************
 * Copyright (C) 2015 - Food and Agriculture Organization of the United Nations (FAO).
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without modification,
 * are permitted provided that the following conditions are met:
 *
 *    1. Redistributions of source code must retain the above copyright notice,this list
 *       of conditions and the following disclaimer.
 *    2. Redistributions in binary form must reproduce the above copyright notice,this list
 *       of conditions and the following disclaimer in the documentation and/or other
 *       materials provided with the distribution.
 *    3. Neither the name of FAO nor the names of its contributors may be used to endorse or
 *       promote products derived from this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY
 * EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES
 * OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT
 * SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
 * SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO,PROCUREMENT
 * OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION)
 * HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT,STRICT LIABILITY,OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE,
 * EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 * *********************************************************************************************
 */
package org.sola.services.digitalarchive.businesslogic;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import org.sola.common.RolesConstants;
import org.sola.services.common.ejbs.AbstractEJB;
import org.sola.services.common.repository.CommonSqlProvider;
import org.sola.services.digitalarchive.repository.entities.Document;

/**
 * Stores and retrieves the files behind documents. The shared scan folder of the desktop applications is not included: files come from the browser.
 */
@Stateless
@EJB(name = "java:app/DigitalArchiveEJBLocal", beanInterface = DigitalArchiveEJBLocal.class)
public class DigitalArchiveEJB extends AbstractEJB implements DigitalArchiveEJBLocal {

    /**
     * SOLA checked only the user's role here, so a classified file could be fetched by its id. If any document record that uses the file is one the
     * user is not cleared for, the file is treated as not there.
     */
    private static final String CLEARED = "id = #{id} AND NOT EXISTS (SELECT 1 FROM source.source s WHERE s.ext_archive_id = #{id} "
            + "AND NOT (system.has_security_clearance(#{username}, s.classification_code) "
            + "AND system.has_security_clearance(#{username}, s.redact_code)))";

    @Override
    @RolesAllowed({RolesConstants.SOURCE_SEARCH, RolesConstants.APPLICATION_VIEW_APPS})
    public Document getDocument(String documentId) {
        return documentId == null ? null : getRepository().getEntity(Document.class, clearedFor(documentId));
    }

    @Override
    @RolesAllowed({RolesConstants.SOURCE_SEARCH, RolesConstants.APPLICATION_VIEW_APPS})
    public Document getDocumentInfo(String documentId) {
        if (documentId == null) {
            return null;
        }
        Map<String, Object> params = clearedFor(documentId);
        // Exclude the body field from the generated SELECT statement
        params.put(CommonSqlProvider.PARAM_EXCLUDE_LIST, Arrays.asList("body"));
        return getRepository().getEntity(Document.class, params);
    }

    private Map<String, Object> clearedFor(String documentId) {
        Map<String, Object> params = new HashMap<>();
        params.put(CommonSqlProvider.PARAM_WHERE_PART, CLEARED);
        params.put("id", documentId);
        params.put("username", getUserName());
        return params;
    }

    @Override
    @RolesAllowed(RolesConstants.SOURCE_SAVE)
    public Document createDocument(Document document) {
        document.setNr(allocateNr());
        return getRepository().saveEntity(document);
    }

    /** The next number, as 8 digits. */
    private String allocateNr() {
        Map<String, Object> params = new HashMap<>();
        params.put(CommonSqlProvider.PARAM_SELECT_PART, Document.QUERY_ALLOCATENR);
        String number = "0000000" + getRepository().getScalar(Long.class, params);
        return number.substring(number.length() - 8);
    }
}
