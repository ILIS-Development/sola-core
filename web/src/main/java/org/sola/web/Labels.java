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
import java.util.stream.Collectors;
import org.sola.services.common.repository.entities.AbstractCodeEntity;
import org.sola.services.ejb.administrative.repository.entities.BaUnitBasic;
import org.sola.services.ejb.application.businesslogic.ApplicationEJBLocal;
import org.sola.services.ejb.application.businesslogic.InfoRequestEJBLocal;
import org.sola.services.ejb.application.businesslogic.WorkflowEJBLocal;
import org.sola.services.ejb.application.repository.entities.InfoRequest;
import org.sola.services.ejb.party.repository.entities.Party;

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
    @EJB
    private transient WorkflowEJBLocal workflow;
    @EJB
    private transient InfoRequestEJBLocal requests;

    private final Map<String, String> jobStatus = new HashMap<>();
    private final Map<String, String> service = new HashMap<>();
    private final Map<String, String> serviceStatus = new HashMap<>();
    private final Map<String, String> document = new HashMap<>();
    private final Map<String, String> relationship = new HashMap<>();
    private final Map<String, String> objectionStatus = new HashMap<>();
    private final Map<String, String> means = new HashMap<>();
    private final Map<String, String> proof = new HashMap<>();
    private final Map<String, String> requestType = new HashMap<>();
    private final Map<String, String> displayType = new HashMap<>();
    private final Map<String, String> displayStatus = new HashMap<>();

    @PostConstruct
    void load() {
        fill(jobStatus, applications.getApplicationStatusTypes(LANGUAGE));
        fill(service, applications.getRequestTypes(LANGUAGE));
        fill(serviceStatus, applications.getServiceStatusTypes(LANGUAGE));
        fill(document, sources.getSourceTypes(LANGUAGE));
        fill(relationship, workflow.getNotifyRelationshipTypes(LANGUAGE));
        fill(objectionStatus, workflow.getObjectionStatuses(LANGUAGE));
        fill(means, workflow.getNoticeMeans(LANGUAGE));
        fill(proof, workflow.getNoticeProofs(LANGUAGE));
        fill(requestType, requests.getTypes(LANGUAGE));
        fill(displayType, workflow.getDisplayTypes(LANGUAGE));
        fill(displayStatus, workflow.getDisplayStatuses(LANGUAGE));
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

    public String relationship(String code) {
        return relationship.getOrDefault(code, code);
    }

    public String objectionStatus(String code) {
        return objectionStatus.getOrDefault(code, code);
    }

    public String means(String code) {
        return means.getOrDefault(code, code);
    }

    public String proof(String code) {
        return code == null ? "" : proof.getOrDefault(code, code);
    }

    public String result(String code) {
        return AttemptForm.RESULTS.getOrDefault(code, code);
    }

    public String requestType(String code) {
        return requestType.getOrDefault(code, code);
    }

    public String displayType(String code) {
        return displayType.getOrDefault(code, code);
    }

    public String displayStatus(String code) {
        return displayStatus.getOrDefault(code, code);
    }

    /** How a request for information stands, in a few words. */
    public String request(InfoRequest request) {
        if (!request.isWaiting()) {
            return InfoRequest.ANSWERED.equals(request.getStatusCode()) ? "Answered" : InfoRequest.LAPSED.equals(request.getStatusCode()) ? "Lapsed" : "Cancelled";
        }
        long days = request.getDaysLeft();
        String when = days < 0 ? "Overdue by " + days(-days) : days == 0 ? "Waiting, last day is today" : "Waiting, " + days(days) + " left";
        return when + ("notSent".equals(request.getEmailResult()) ? ". The email was not sent" : "");
    }

    private static String days(long count) {
        return count == 1 ? "1 day" : count + " days";
    }

    public String emailResult(InfoRequest request) {
        return switch (request.getEmailResult()) {
            case "waiting" -> "Waiting to be sent";
            case "sent" -> "Sent";
            default -> "Not sent" + (request.getEmailError() == null ? "" : ": " + request.getEmailError());
        };
    }

    /** A person's name. Someone the user is not cleared to see at all is not loaded. */
    public String person(Party party) {
        return party == null ? "Restricted" : fullName(party.getName(), party.getLastName());
    }

    static String fullName(String name, String lastName) {
        return ((name == null ? "" : name) + " " + (lastName == null ? "" : lastName)).trim();
    }

    public String people(List<Party> parties) {
        return parties == null ? "" : parties.stream().map(this::person).collect(Collectors.joining(", "));
    }

    public String properties(List<BaUnitBasic> properties) {
        return properties == null ? "" : properties.stream().map(Labels::propertyName).sorted().collect(Collectors.joining(", "));
    }

    static String propertyName(BaUnitBasic property) {
        return fullName(property.getNameFirstpart(), property.getNameLastpart());
    }
}
