package org.sola.services.ejb.application.businesslogic;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.OptimisticLockException;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.sola.common.RolesConstants;
import org.sola.common.SOLAAccessException;
import org.sola.common.SOLAException;
import org.sola.common.StringUtility;
import org.sola.common.messaging.ClientMessage;
import org.sola.services.common.EntityAction;
import org.sola.services.common.br.ValidationResult;
import org.sola.services.common.ejbs.AbstractEJB;
import org.sola.services.common.faults.SOLAValidationException;
import org.sola.services.common.repository.CommonSqlProvider;
import org.sola.services.digitalarchive.repository.entities.Document;
import org.sola.services.ejb.administrative.repository.entities.BaUnitBasic;
import org.sola.services.ejb.application.repository.entities.Application;
import org.sola.services.ejb.application.repository.entities.ApplicationStatusType;
import org.sola.services.ejb.application.repository.entities.InfoRequest;
import org.sola.services.ejb.application.repository.entities.InfoRequestType;
import org.sola.services.ejb.application.repository.entities.NotifyAttempt;
import org.sola.services.ejb.application.repository.entities.NotifyMethod;
import org.sola.services.ejb.application.repository.entities.Objection;
import org.sola.services.ejb.party.repository.entities.Party;
import org.sola.services.ejb.scheduler.businesslogic.MailAccountEJBLocal;
import org.sola.services.ejb.system.businesslogic.SystemEJBLocal;
import org.sola.services.ejb.system.repository.entities.EmailTask;

@Stateless
@EJB(name = "java:app/InfoRequestEJBLocal", beanInterface = InfoRequestEJBLocal.class)
public class InfoRequestEJB extends AbstractEJB implements InfoRequestEJBLocal {

    private static final String OBJECTIONS = RolesConstants.SERVICE_START_OBJECTIONS;
    private static final String USER = "username";

    /** The requests whose job, and objection if there is one, the user may see. */
    private static final String VISIBLE = "EXISTS (SELECT 1 FROM application.application a WHERE a.id = application_id"
            + " AND system.has_security_clearance(#{username}, a.classification_code) AND (%s))"
            + " AND (objection_id IS NULL OR EXISTS (SELECT 1 FROM application.objection o WHERE o.id = objection_id"
            + " AND system.has_security_clearance(#{username}, o.classification_code) AND system.has_security_clearance(#{username}, o.redact_code)))";
    private static final String WAITING = "status_code = 'waiting' AND " + VISIBLE.formatted("a.status_code IN ('lodged', 'requisitioned')");

    @EJB
    private ApplicationEJBLocal applicationEJB;
    @EJB
    private WorkflowEJBLocal workflowEJB;
    @EJB
    private SystemEJBLocal systemEJB;
    @EJB
    private MailAccountEJBLocal mailAccountEJB;

    @Override
    protected void postConstruct() {
        setEntityPackage(Application.class.getPackage().getName());
    }

    // Asking

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_VIEW_APPS)
    public boolean isJobAskable(String jobId) {
        Application job = applicationEJB.getJobWithoutProperties(jobId);
        return job != null && ApplicationStatusType.LODGED.equals(job.getStatusCode()) && job.getAssigneeId() != null && isInRole(RolesConstants.APPLICATION_REQUISITE);
    }

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_VIEW_APPS)
    public List<Party> getPeople(String jobId, String taskId, String objectionId) {
        List<Party> people = new ArrayList<>();
        if (objectionId == null) {
            Application job = applicationEJB.getJobWithoutProperties(jobId);
            if (job != null) {
                people.add(job.getContactPerson());
                if (!systemEJB.isStateLand()) { // State Land keeps the team of the job there
                    people.add(job.getAgent());
                }
            }
        } else {
            Objection objection = workflowEJB.getObjection(taskId, objectionId);
            if (objection != null && objection.getPartyList() != null) {
                people.addAll(objection.getPartyList());
            }
        }
        return people.stream().filter(person -> person != null && !person.isRedacted()).toList();
    }

    @Override
    @RolesAllowed({RolesConstants.APPLICATION_REQUISITE, RolesConstants.SERVICE_START_OBJECTIONS})
    public String ask(InfoRequestDetails details, String languageCode) {
        Application job;
        Objection objection = null;
        if (details.objectionId() == null) {
            needRole(RolesConstants.APPLICATION_REQUISITE);
            job = found(applicationEJB.getApplication(details.jobId()));
            require(ApplicationStatusType.LODGED.equals(job.getStatusCode()), ClientMessage.CHECK_APP_NOT_EDITABLE);
            require(job.getAssigneeId() != null, ClientMessage.CHECK_JOB_NOT_ASSIGNED);
        } else {
            needRole(OBJECTIONS);
            job = found(workflowEJB.getJobOfTask(details.taskId(), OBJECTIONS));
            require(workflowEJB.isWorkable(job, details.taskId()), ClientMessage.CHECK_TASK_NOT_WORKABLE);
            // One at a time for an objection, so that pressing the button twice does not ask twice
            lock(details.objectionId());
            objection = found(workflowEJB.getObjection(details.taskId(), details.objectionId()));
            require(!WorkflowEJB.SETTLED.contains(objection.getStatusCode()), ClientMessage.CHECK_REQUEST_SETTLED);
        }
        require(details.partyId() != null && !StringUtility.isEmpty(details.typeCode()) && !StringUtility.isEmpty(details.methodCode())
                && !StringUtility.isEmpty(details.request()), ClientMessage.CHECK_REQUEST_DETAILS);
        checkReplyBy(details.replyBy());
        Party person = found(getPeople(details.jobId(), details.taskId(), details.objectionId()).stream()
                .filter(item -> details.partyId().equals(item.getId())).findFirst().orElse(null));
        List<InfoRequest> others = objection == null ? List.of() : waitingOn(objection.getId(), null);
        require(others.stream().noneMatch(other -> person.getId().equals(other.getPartyId())), ClientMessage.CHECK_REQUEST_ASKED);

        InfoRequest request = new InfoRequest();
        request.setId(UUID.randomUUID().toString());
        request.setApplicationId(job.getId());
        request.setObjectionId(details.objectionId());
        request.setPartyId(person.getId());
        request.setTypeCode(details.typeCode());
        request.setMethodCode(details.methodCode());
        request.setAddressUsed(details.addressUsed());
        request.setAskedDate(new Date());
        request.setRequest(details.request().trim());
        request.setReplyBy(details.replyBy());
        request.setStatusCode(InfoRequest.WAITING);
        if (objection != null) {
            request.setPreviousStatus(others.isEmpty() ? objection.getStatusCode() : others.get(0).getPreviousStatus());
        }
        if (NotifyMethod.EMAIL.equals(details.methodCode()) && workflowEJB.isEmailOn()) {
            EmailWriter.Written written = email(job, objection, person, details);
            request.setAddressUsed(written.email().getRecipient());
            request.setEmailId(written.email().getId());
            request.setEmailResult(NotifyAttempt.WAITING);
            request.setMessage(written.text());
        }
        getRepository().saveEntity(request);
        if (objection == null) {
            applicationEJB.applicationActionRequisition(job.getId(), languageCode, job.getRowVersion());
        } else {
            setStatus(objection, WorkflowEJB.INFO_REQUESTED);
            workflowEJB.addComment(details.taskId(), objection.getId(), "Asked " + who(person) + " for information, to reply by " + NoticeText.day(details.replyBy()) + ":\n" + request.getRequest());
        }
        return request.getId();
    }

    private EmailWriter.Written email(Application job, Objection objection, Party person, InfoRequestDetails details) {
        require(EmailWriter.canReceive(person), ClientMessage.CHECK_REQUEST_ADDRESS);
        String documentId = details.email() == null ? null : details.email().documentId();
        Document file = null;
        if (documentId != null) {
            require(job.getSourceList() != null && job.getSourceList().stream().anyMatch(item -> documentId.equals(item.getId()) && !item.isRedacted()), ClientMessage.CHECK_EMAIL_FILE);
            file = applicationEJB.getDocumentFile(job.getId(), documentId);
        }
        Map<String, String> fields = new HashMap<>();
        fields.put(NoticeText.REQUEST, details.request().trim());
        fields.put(NoticeText.REPLY_BY, NoticeText.day(details.replyBy()));
        List<BaUnitBasic> properties = null;
        if (objection != null) {
            properties = objection.getPropertyList();
            fields.put(NoticeText.OBJECTION, StringUtility.isEmpty(objection.getNr()) ? "lodged on " + NoticeText.day(objection.getLodgedDate()) : objection.getNr());
            fields.put(NoticeText.OBJECTION_TEXT, objection.getDescription());
        }
        return new EmailWriter(systemEJB, mailAccountEJB.getAccount(), job, details.email(), file)
                .write(person, EmailWriter.officeHolder(person, null), properties == null || properties.isEmpty() ? workflowEJB.getJobProperties(job.getId()) : properties, fields);
    }

    /** The timeline is read by people who may not see everyone's name. */
    private static String who(Party person) {
        return person.getClassificationCode() == null && person.getRedactCode() == null ? EmailWriter.name(person) : "a person whose name is protected";
    }

    // Looking

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_VIEW_APPS)
    public List<InfoRequest> getRequests(String jobId) {
        Map<String, Object> params = visible("application_id = #{value} AND " + VISIBLE.formatted("true"), jobId);
        params.put(CommonSqlProvider.PARAM_ORDER_BY_PART, "asked_date, id");
        return list(params);
    }

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_VIEW_APPS)
    public InfoRequest getRequest(String id) {
        List<InfoRequest> found = id == null ? List.of() : list(visible("id = #{value} AND " + VISIBLE.formatted("true"), id));
        return found.isEmpty() ? null : found.get(0);
    }

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_VIEW_APPS)
    public List<InfoRequest> getWaiting(int from, int count) {
        Map<String, Object> params = visible(WAITING, null);
        params.put(CommonSqlProvider.PARAM_ORDER_BY_PART, "reply_by, id");
        params.put(CommonSqlProvider.PARAM_LIMIT_PART, Math.max(count, 0) + " OFFSET " + Math.max(from, 0));
        return list(params);
    }

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_VIEW_APPS)
    public int countWaiting() {
        Map<String, Object> params = visible(WAITING, null);
        params.put(CommonSqlProvider.PARAM_QUERY, "SELECT count(*)::int FROM application.info_request WHERE " + params.remove(CommonSqlProvider.PARAM_WHERE_PART));
        return getRepository().getScalar(Integer.class, params);
    }

    private List<InfoRequest> list(Map<String, Object> params) {
        List<InfoRequest> requests = getRepository().getEntityList(InfoRequest.class, params);
        if (requests == null) {
            return List.of();
        }
        requests.stream().filter(request -> request.getParty() == null || request.getParty().isRedacted()).forEach(request -> {
            // These could tell who the person is
            request.setParty(null);
            request.setAddressUsed(null);
            request.setMessage(null);
            request.setEmailError(null);
            request.setRequest(null);
            request.setReply(null);
        });
        return requests;
    }

    private Map<String, Object> visible(String where, String value) {
        Map<String, Object> params = where(where, value);
        params.put(USER, getUserName());
        return params;
    }

    // Acting on a request

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_VIEW_APPS)
    public boolean isWorkable(InfoRequest request) {
        return isActionable(request, RolesConstants.APPLICATION_RESUBMIT);
    }

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_VIEW_APPS)
    public boolean isLapsable(InfoRequest request) {
        return isActionable(request, RolesConstants.APPLICATION_LAPSE);
    }

    /** About an objection its task has to be workable; about the job itself the job has to be on hold, and the user needs SOLA's role for the action. */
    private boolean isActionable(InfoRequest request, String jobRole) {
        if (!request.isWaiting() || request.getParty() == null) {
            return false;
        }
        if (request.getObjectionId() != null) {
            return workflowEJB.isWorkable(applicationEJB.getJobWithoutProperties(request.getApplicationId()), request.getTaskId());
        }
        Application job = applicationEJB.getJobWithoutProperties(request.getApplicationId());
        return job != null && ApplicationStatusType.REQUISITIONED.equals(job.getStatusCode()) && isInRole(jobRole);
    }

    /** The request, if the user may do this and nobody changed it meanwhile. An email that is being sent at this moment is waited for. */
    private InfoRequest open(String id, int rowVersion, String jobRole) {
        lockEmail(id);
        InfoRequest request = found(getRequest(id));
        if (request.getObjectionId() != null) {
            lock(request.getObjectionId());
        }
        require(request.isWaiting(), ClientMessage.CHECK_REQUEST_CLOSED);
        if (request.getRowVersion() != rowVersion) {
            throw new OptimisticLockException();
        }
        if (!isActionable(request, jobRole)) {
            throw new SOLAAccessException();
        }
        return request;
    }

    @Override
    @RolesAllowed({RolesConstants.APPLICATION_RESUBMIT, RolesConstants.SERVICE_START_OBJECTIONS})
    public void changeReplyBy(String id, int rowVersion, Date replyBy) {
        InfoRequest request = open(id, rowVersion, RolesConstants.APPLICATION_RESUBMIT);
        checkReplyBy(replyBy);
        request.setReplyBy(replyBy);
        note(request, "The last day to reply is now " + NoticeText.day(replyBy) + ".");
        save(request);
    }

    @Override
    @RolesAllowed({RolesConstants.APPLICATION_RESUBMIT, RolesConstants.SERVICE_START_OBJECTIONS})
    public void answer(String id, int rowVersion, String reply, String languageCode) {
        InfoRequest request = open(id, rowVersion, RolesConstants.APPLICATION_RESUBMIT);
        require(!StringUtility.isEmpty(reply), ClientMessage.CHECK_REQUEST_REPLY);
        request.setReply(reply.trim());
        note(request, "Reply from " + who(request.getParty()) + ":\n" + request.getReply());
        goOn(request, InfoRequest.ANSWERED, languageCode);
    }

    @Override
    @RolesAllowed({RolesConstants.APPLICATION_RESUBMIT, RolesConstants.SERVICE_START_OBJECTIONS})
    public void cancel(String id, int rowVersion, String languageCode) {
        InfoRequest request = open(id, rowVersion, RolesConstants.APPLICATION_RESUBMIT);
        note(request, "The request to " + who(request.getParty()) + " was cancelled.");
        goOn(request, InfoRequest.CANCELLED, languageCode);
    }

    private void goOn(InfoRequest request, String result, String languageCode) {
        takeBackEmail(request);
        close(request, result);
        if (request.getObjectionId() == null) {
            applicationEJB.applicationActionResubmit(request.getApplicationId(), languageCode, applicationEJB.getApplication(request.getApplicationId()).getRowVersion());
        } else if (waitingOn(request.getObjectionId(), request.getId()).isEmpty()) {
            setStatus(found(workflowEJB.getObjection(request.getTaskId(), request.getObjectionId())), request.getPreviousStatus());
        }
    }

    @Override
    @RolesAllowed({RolesConstants.APPLICATION_LAPSE, RolesConstants.SERVICE_START_OBJECTIONS})
    public List<String> lapse(String id, int rowVersion, String languageCode) {
        InfoRequest request = open(id, rowVersion, RolesConstants.APPLICATION_LAPSE);
        HashMap<String, Serializable> params = new HashMap<>();
        params.put("id", id);
        params.put("today", LocalDate.now(ZoneId.systemDefault()).toString());
        List<ValidationResult> results = systemEJB.checkRulesGetValidation(systemEJB.getBrForInfoRequest(), languageCode, params);
        if (!systemEJB.validationSucceeded(results)) {
            throw new SOLAValidationException(results);
        }
        require(request.getObjectionId() == null || waitingOn(request.getObjectionId(), id).isEmpty(), ClientMessage.CHECK_REQUEST_OTHERS);
        takeBackEmail(request);
        note(request, "Lapsed: " + who(request.getParty()) + " did not reply by " + NoticeText.day(request.getReplyBy()) + ".");
        close(request, InfoRequest.LAPSED);
        if (request.getObjectionId() != null) {
            setStatus(found(workflowEJB.getObjection(request.getTaskId(), request.getObjectionId())), WorkflowEJB.LAPSED);
        } else {
            List<ValidationResult> more = applicationEJB.applicationActionLapse(request.getApplicationId(), languageCode,
                    applicationEJB.getApplication(request.getApplicationId()).getRowVersion());
            if (more != null) {
                results.addAll(more);
            }
        }
        return results.stream().filter(result -> !result.isSuccessful()).map(ValidationResult::getFeedback).toList();
    }

    @Override
    public List<InfoRequestType> getTypes(String languageCode) {
        return getRepository().getCodeList(InfoRequestType.class, languageCode);
    }

    // Helpers

    private void close(InfoRequest request, String result) {
        request.setStatusCode(result);
        request.setClosedDate(new Date());
        save(request);
    }

    private void save(InfoRequest request) {
        request.setParty(null); // not changed here
        getRepository().saveEntity(request);
    }

    private void note(InfoRequest request, String text) {
        if (request.getObjectionId() != null) {
            workflowEJB.addComment(request.getTaskId(), request.getObjectionId(), text);
        }
    }

    private void setStatus(Objection objection, String status) {
        objection.setStatusCode(status);
        WorkflowEJB.clearLists(objection);
        getRepository().saveEntity(objection);
    }

    private List<InfoRequest> waitingOn(String objectionId, String exceptId) {
        List<InfoRequest> waiting = getRepository().getEntityList(InfoRequest.class, where("objection_id = #{value} AND status_code = 'waiting'", objectionId));
        return waiting == null ? List.of() : waiting.stream().filter(item -> !Objects.equals(item.getId(), exceptId)).toList();
    }

    private void lock(String objectionId) {
        query("SELECT id FROM application.objection WHERE id = #{value} FOR UPDATE", objectionId);
    }

    private void lockEmail(String requestId) {
        query("SELECT e.id FROM system.email e JOIN application.info_request r ON r.email_id = e.id WHERE r.id = #{value} FOR UPDATE OF e", requestId);
    }

    /** An email still in the queue is not needed any more. */
    private void takeBackEmail(InfoRequest request) {
        EmailTask email = NotifyAttempt.WAITING.equals(request.getEmailResult()) ? systemEJB.getEmailTask(request.getEmailId()) : null;
        if (email != null) {
            email.setEntityAction(EntityAction.DELETE);
            systemEJB.saveEmailTask(email);
            request.setEmailResult(NotifyAttempt.NOT_SENT);
            request.setEmailError("Taken back, as the request was closed before it was sent.");
        }
    }

    private String query(String sql, String value) {
        Map<String, Object> params = new HashMap<>();
        params.put(CommonSqlProvider.PARAM_QUERY, sql);
        params.put("value", value);
        return getRepository().getScalar(String.class, params);
    }

    private static Map<String, Object> where(String where, String value) {
        Map<String, Object> params = new HashMap<>();
        params.put(CommonSqlProvider.PARAM_WHERE_PART, where);
        params.put("value", value);
        return params;
    }

    private static void checkReplyBy(Date replyBy) {
        require(replyBy != null && !replyBy.before(Date.from(LocalDate.now(ZoneId.systemDefault()).atStartOfDay(ZoneId.systemDefault()).toInstant())), ClientMessage.CHECK_REQUEST_DATE);
    }

    private void needRole(String role) {
        if (!isInRole(role)) {
            throw new SOLAAccessException();
        }
    }

    private static <T> T found(T record) {
        if (record == null) {
            throw new SOLAAccessException();
        }
        return record;
    }

    private static void require(boolean ok, String messageCode) {
        if (!ok) {
            throw new SOLAException(messageCode);
        }
    }
}
