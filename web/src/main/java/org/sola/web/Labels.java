package org.sola.web;

import org.sola.services.ejb.source.businesslogic.SourceEJBLocal;
import jakarta.annotation.PostConstruct;
import jakarta.ejb.EJB;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import java.io.Serializable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import org.sola.services.common.repository.entities.AbstractCodeEntity;
import org.sola.services.ejb.application.businesslogic.ApplicationEJBLocal;

/** Turns stored codes such as "lodged" into the words shown on screen. */
@Named
@ViewScoped
public class Labels implements Serializable {

    /** Only English for now; the wording comes from the database, which already holds several languages. */
    static final String LANGUAGE = "en-US";

    @EJB
    private transient ApplicationEJBLocal applications;
    @EJB
    private transient SourceEJBLocal sources;

    private final Map<String, String> jobStatus = new HashMap<>();
    private final Map<String, String> service = new HashMap<>();
    private final Map<String, String> serviceStatus = new HashMap<>();
    private final Map<String, String> document = new HashMap<>();

    @PostConstruct
    void load() {
        fill(jobStatus, applications.getApplicationStatusTypes(LANGUAGE));
        fill(service, applications.getRequestTypes(LANGUAGE));
        fill(serviceStatus, applications.getServiceStatusTypes(LANGUAGE));
        fill(document, sources.getSourceTypes(LANGUAGE));
    }

    private static void fill(Map<String, String> labels, List<? extends AbstractCodeEntity> codes) {
        codes.forEach(code -> labels.put(code.getCode(), code.getDisplayValue()));
    }

    /** Dates are shown in the server's time zone, the one they were stored in. */
    public TimeZone getTimeZone() {
        return TimeZone.getDefault();
    }

    public String jobStatus(String code) {
        return jobStatus.getOrDefault(code, code);
    }

    public String service(String code) {
        return service.getOrDefault(code, code);
    }

    public String document(String code) {
        return document.getOrDefault(code, code);
    }

    public String serviceStatus(String code) {
        return serviceStatus.getOrDefault(code, code);
    }
}
