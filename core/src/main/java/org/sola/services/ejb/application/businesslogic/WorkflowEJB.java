package org.sola.services.ejb.application.businesslogic;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.OptimisticLockException;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.sola.common.RolesConstants;
import org.sola.common.SOLAAccessException;
import org.sola.common.SOLAException;
import org.sola.common.StringUtility;
import org.sola.common.messaging.ClientMessage;
import org.sola.services.common.EntityAction;
import org.sola.services.common.br.ValidationResult;
import org.sola.services.common.ejbs.AbstractEJB;
import org.sola.services.common.repository.CommonSqlProvider;
import org.sola.services.common.repository.entities.AbstractReadOnlyEntity;
import org.sola.services.common.repository.entities.AbstractVersionedEntity;
import org.sola.services.digitalarchive.repository.entities.Document;
import org.sola.services.ejb.administrative.businesslogic.AdministrativeEJBLocal;
import org.sola.services.ejb.administrative.repository.entities.BaUnitBasic;
import org.sola.services.ejb.application.repository.WorkflowSqlProvider;
import org.sola.services.ejb.application.repository.entities.Application;
import org.sola.services.ejb.application.repository.entities.ApplicationStatusType;
import org.sola.services.ejb.application.repository.entities.Authority;
import org.sola.services.ejb.application.repository.entities.EmailTemplate;
import org.sola.services.ejb.application.repository.entities.Notify;
import org.sola.services.ejb.application.repository.entities.NotifyAttempt;
import org.sola.services.ejb.application.repository.entities.NotifyMethod;
import org.sola.services.ejb.application.repository.entities.NotifyProof;
import org.sola.services.ejb.application.repository.entities.NotifyProperty;
import org.sola.services.ejb.application.repository.entities.NotifyRelationshipType;
import org.sola.services.ejb.application.repository.entities.NotifyUsesSource;
import org.sola.services.ejb.application.repository.entities.Objection;
import org.sola.services.ejb.application.repository.entities.ObjectionComment;
import org.sola.services.ejb.application.repository.entities.ObjectionParty;
import org.sola.services.ejb.application.repository.entities.ObjectionPeriod;
import org.sola.services.ejb.application.repository.entities.ObjectionPeriodType;
import org.sola.services.ejb.application.repository.entities.ObjectionProperty;
import org.sola.services.ejb.application.repository.entities.ObjectionStatus;
import org.sola.services.ejb.application.repository.entities.ObjectionUsesSource;
import org.sola.services.ejb.application.repository.entities.PublicDisplayItem;
import org.sola.services.ejb.application.repository.entities.PublicDisplayItemStatus;
import org.sola.services.ejb.application.repository.entities.PublicDisplayItemType;
import org.sola.services.ejb.application.repository.entities.PublicDisplayItemUsesSource;
import org.sola.services.ejb.application.repository.entities.Service;
import org.sola.services.ejb.application.repository.entities.ServiceStatusType;
import org.sola.services.ejb.party.businesslogic.PartyEJBLocal;
import org.sola.services.ejb.party.repository.entities.Party;
import org.sola.services.ejb.scheduler.businesslogic.MailAccountEJBLocal;
import org.sola.services.ejb.scheduler.businesslogic.MailQueueEJBLocal;
import org.sola.services.ejb.search.businesslogic.SearchEJBLocal;
import org.sola.services.ejb.search.repository.entities.PartySearchParams;
import org.sola.services.ejb.search.repository.entities.PartySearchResult;
import org.sola.services.ejb.source.repository.entities.Source;
import org.sola.services.ejb.system.businesslogic.SystemEJBLocal;
import org.sola.services.ejb.system.repository.entities.EmailTask;
import org.sola.services.ejbs.admin.businesslogic.AdminEJBLocal;
import org.sola.services.ejbs.admin.businesslogic.repository.entities.User;

/**
 * The notification and objection tasks. The rules were in SOLA's desktop screens; here the server applies them. Every action starts from the task,
 * reaches the job through {@link ApplicationEJB#getApplication}, and so refuses anyone who is not cleared to see that job.
 */
@Stateless
@EJB(name = "java:app/WorkflowEJBLocal", beanInterface = WorkflowEJBLocal.class)
public class WorkflowEJB extends AbstractEJB implements WorkflowEJBLocal {

    private static final String NOTIFY = RolesConstants.SERVICE_START_NOTIFY;
    private static final String OBJECTIONS = RolesConstants.SERVICE_START_OBJECTIONS;
    private static final String DISPLAY = RolesConstants.SERVICE_START_PUBLIC_DISPLAY;
    /** Set by the system when someone is asked for information, and when no reply came in time. */
    static final String INFO_REQUESTED = "infoRequested";
    static final String LAPSED = "lapsed";
    /** As in the business rule objections-all-settled. */
    public static final Set<String> SETTLED = Set.of("withdrawn", "resolved", "closed", LAPSED);

    @EJB
    private ApplicationEJBLocal applicationEJB;
    @EJB
    private AdministrativeEJBLocal administrativeEJB;
    @EJB
    private PartyEJBLocal partyEJB;
    @EJB
    private SearchEJBLocal searchEJB;
    @EJB
    private SystemEJBLocal systemEJB;
    @EJB
    private AdminEJBLocal adminEJB;
    @EJB
    private PropertyFinderEJBLocal propertyFinderEJB;
    @EJB
    private MailQueueEJBLocal mailQueueEJB;
    @EJB
    private MailAccountEJBLocal mailAccountEJB;

    @Override
    protected void postConstruct() {
        setEntityPackage(Application.class.getPackage().getName());
    }

    // The task itself

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_VIEW_APPS)
    public Application getJobOfTask(String taskId, String taskType) {
        if (taskId == null) {
            return null;
        }
        Map<String, Object> params = params("SELECT application_id FROM application.service WHERE id = #{taskId} AND request_type_code = #{type}");
        params.put(WorkflowSqlProvider.TASK_ID, taskId);
        params.put("type", taskType);
        return applicationEJB.getJobWithoutProperties(getRepository().getScalar(String.class, params));
    }

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_VIEW_APPS)
    public boolean isWorkable(Application job, String taskId) {
        Service task = findTask(job, taskId);
        return task != null && ApplicationStatusType.LODGED.equals(job.getStatusCode()) && job.getAssigneeId() != null
                && ServiceStatusType.STATUS_PENDING.equals(task.getStatusCode()) && isInRole(task.getRequestTypeCode());
    }

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_ASSIGN_TO_YOURSELF)
    public void assignToMe(String jobId, String languageCode) {
        Application job = lodgedJob(jobId);
        require(job.getAssigneeId() == null, ClientMessage.CHECK_TASK_ACTION); // taking a job from someone else needs another role
        // The agent goes along because the action would otherwise clear it
        applicationEJB.applicationActionAssign(jobId, adminEJB.getCurrentUser().getId(), job.getAgentId(), languageCode, job.getRowVersion());
    }

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_SERVICE_START)
    public List<String> startTask(String jobId, String taskId, String languageCode) {
        Service task = actionableTask(jobId, taskId, ServiceStatusType.STATUS_LODGED);
        return warnings(applicationEJB.serviceActionStart(taskId, languageCode, task.getRowVersion()));
    }

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_SERVICE_COMPLETE)
    public List<String> completeTask(String jobId, String taskId, String languageCode) {
        Service task = actionableTask(jobId, taskId, ServiceStatusType.STATUS_LODGED, ServiceStatusType.STATUS_PENDING);
        return warnings(applicationEJB.serviceActionComplete(taskId, languageCode, task.getRowVersion()));
    }

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_SERVICE_REVERT)
    public List<String> reopenTask(String jobId, String taskId, String languageCode) {
        Service task = actionableTask(jobId, taskId, ServiceStatusType.STATUS_COMPLETED);
        return warnings(applicationEJB.serviceActionRevert(taskId, languageCode, task.getRowVersion()));
    }

    private static List<String> warnings(List<ValidationResult> results) {
        return results == null ? List.of() : results.stream().filter(result -> !result.isSuccessful()).map(ValidationResult::getFeedback).toList();
    }

    private Application lodgedJob(String jobId) {
        Application job = applicationEJB.getJobWithoutProperties(jobId);
        if (job == null) {
            throw new SOLAAccessException();
        }
        require(ApplicationStatusType.LODGED.equals(job.getStatusCode()), ClientMessage.CHECK_APP_NOT_EDITABLE);
        return job;
    }

    private Service actionableTask(String jobId, String taskId, String... statuses) {
        Application job = lodgedJob(jobId);
        require(job.getAssigneeId() != null, ClientMessage.CHECK_JOB_NOT_ASSIGNED);
        Service task = findTask(job, taskId);
        require(task != null && List.of(statuses).contains(task.getStatusCode()), ClientMessage.CHECK_TASK_ACTION);
        return task;
    }

    private static Service findTask(Application job, String taskId) {
        return job == null || job.getServiceList() == null ? null
                : job.getServiceList().stream().filter(task -> task.getId().equals(taskId)).findFirst().orElse(null);
    }

    private Application workableJob(String taskId, String taskType) {
        Application job = getJobOfTask(taskId, taskType);
        if (job == null) {
            throw new SOLAAccessException();
        }
        require(isWorkable(job, taskId), ClientMessage.CHECK_TASK_NOT_WORKABLE);
        return job;
    }

    /** SOLA notes on the job how many records a task has. */
    private void noteCount(String taskId, long count, String one, String many) {
        Service task = getRepository().getEntity(Service.class, taskId);
        task.setActionNotes(count == 1 ? "1 " + one : count + " " + many);
        getRepository().saveEntity(task);
    }

    // Properties, people and documents linked to a record

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_VIEW_APPS)
    public List<BaUnitBasic> getJobProperties(String jobId) {
        if (applicationEJB.getJobWithoutProperties(jobId) == null) {
            return List.of();
        }
        List<String> ids = getRepository().getScalarList(String.class, propertyParams(WorkflowSqlProvider.SELECT_PROPERTY_IDS, jobId));
        return ids == null || ids.isEmpty() ? List.of() : administrativeEJB.getSummaryBaUnits(ids);
    }

    private Map<String, Object> propertyParams(String sql, String jobId) {
        Map<String, Object> params = params(sql);
        params.put(WorkflowSqlProvider.JOB_ID, jobId);
        params.put(WorkflowSqlProvider.USERNAME, getUserName());
        params.put(WorkflowSqlProvider.STATE_LAND, systemEJB.isStateLand());
        return params;
    }

    /**
     * Adds and removes links so that they match what the user ticked. Only what the user was offered is touched: links to property or documents they
     * may not see stay as they are.
     */
    private <T extends AbstractVersionedEntity> void link(Class<T> type, String ownerColumn, String ownerId, Function<T, String> target,
            Function<String, T> create, Set<String> wanted, Set<String> offered) {
        List<T> links = getRepository().getEntityList(type, where(ownerColumn, ownerId));
        Set<String> linked = new HashSet<>();
        for (T link : links == null ? List.<T>of() : links) {
            linked.add(target.apply(link));
            if (offered.contains(target.apply(link)) && !wanted.contains(target.apply(link))) {
                delete(link);
            }
        }
        for (String id : wanted) {
            if (offered.contains(id) && !linked.contains(id)) {
                getRepository().saveEntity(create.apply(id));
            }
        }
    }

    private Set<String> offeredProperties(Application job, List<BaUnitBasic> alreadyLinked) {
        Set<String> ids = getJobProperties(job.getId()).stream().map(BaUnitBasic::getId).collect(Collectors.toCollection(HashSet::new));
        if (alreadyLinked != null) {
            alreadyLinked.forEach(property -> ids.add(property.getId()));
        }
        return ids;
    }

    private static Set<String> offeredDocuments(Application job, List<Source> alreadyLinked) {
        List<Source> documents = new ArrayList<>();
        if (job.getSourceList() != null) {
            documents.addAll(job.getSourceList());
        }
        if (alreadyLinked != null) {
            documents.addAll(alreadyLinked);
        }
        return documents.stream().filter(document -> !document.isRedacted()).map(Source::getId).collect(Collectors.toSet());
    }

    /** The id of the chosen person, or of the new one after saving it. */
    private String person(String partyId, Party newParty) {
        if (partyId != null) {
            Party known = partyEJB.getParty(partyId);
            if (known == null || known.isRedacted()) {
                throw new SOLAAccessException();
            }
            return partyId;
        }
        require(newParty != null && !StringUtility.isEmpty(newParty.getName()), ClientMessage.CHECK_PERSON_NEEDED);
        ApplicationEJB.checkPhoneAndEmail(newParty);
        return partyEJB.saveParty(newParty).getId();
    }

    @Override
    @RolesAllowed(RolesConstants.PARTY_SEARCH)
    public List<PartySearchResult> searchPeople(String name) {
        if (name == null || name.trim().length() < 2) {
            return List.of();
        }
        PartySearchParams search = new PartySearchParams();
        search.setName(name);
        List<PartySearchResult> found = searchEJB.searchParties(search);
        // The search matches protected names too, so even listing those people as "Restricted" would give them away
        return found == null ? List.of() : found.stream().filter(person -> !person.isRedacted()).toList();
    }

    // People to notify

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_VIEW_APPS)
    public List<Notify> getPeopleToNotify(String taskId, String name, int from, int count) {
        if (getJobOfTask(taskId, NOTIFY) == null) {
            return List.of();
        }
        Map<String, Object> params = peopleParams(taskId, name);
        params.put(CommonSqlProvider.PARAM_WHERE_PART, WorkflowSqlProvider.WHERE_PEOPLE);
        params.put(CommonSqlProvider.PARAM_ORDER_BY_PART, WorkflowSqlProvider.ORDER_PEOPLE);
        params.put(CommonSqlProvider.PARAM_LIMIT_PART, Math.max(count, 0) + " OFFSET " + Math.max(from, 0));
        List<Notify> people = getRepository().getEntityList(Notify.class, params);
        return people == null ? List.of() : people;
    }

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_VIEW_APPS)
    public int countPeopleToNotify(String taskId, String name) {
        if (getJobOfTask(taskId, NOTIFY) == null) {
            return 0;
        }
        Map<String, Object> params = peopleParams(taskId, name);
        params.put(CommonSqlProvider.PARAM_QUERY, "SELECT count(*)::int FROM application.notify WHERE " + WorkflowSqlProvider.WHERE_PEOPLE);
        return getRepository().getScalar(Integer.class, params);
    }

    private Map<String, Object> peopleParams(String taskId, String name) {
        Map<String, Object> params = new HashMap<>();
        params.put(WorkflowSqlProvider.TASK_ID, taskId);
        params.put(WorkflowSqlProvider.USERNAME, getUserName());
        params.put(WorkflowSqlProvider.NAME, name == null ? "" : name.trim());
        return params;
    }

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_VIEW_APPS)
    public Notify getPersonToNotify(String taskId, String notifyId) {
        return record(Notify.class, Notify::getServiceId, notifyId, taskId, NOTIFY);
    }

    @Override
    @RolesAllowed(RolesConstants.SERVICE_START_NOTIFY)
    public int findPeopleToNotify(String taskId) {
        Application job = workableJob(taskId, NOTIFY);
        long before = countPeople(taskId);
        Map<String, Object> params = propertyParams(WorkflowSqlProvider.INSERT_PEOPLE, job.getId());
        params.put(WorkflowSqlProvider.TASK_ID, taskId);
        getRepository().bulkUpdate(params);
        long after = countPeople(taskId);
        if (after != before) {
            notePeople(taskId);
        }
        return (int) (after - before);
    }

    private long countPeople(String taskId) {
        Map<String, Object> params = params(WorkflowSqlProvider.COUNT_PEOPLE);
        params.put(WorkflowSqlProvider.TASK_ID, taskId);
        return getRepository().getScalar(Integer.class, params);
    }

    private void notePeople(String taskId) {
        noteCount(taskId, countPeople(taskId), "person to notify", "people to notify");
    }

    @Override
    @RolesAllowed(RolesConstants.SERVICE_START_NOTIFY)
    public String saveNotify(String taskId, NotifyDetails details) {
        Application job = workableJob(taskId, NOTIFY);
        boolean isNew = details.id() == null;
        Notify notify = isNew ? new Notify() : current(getPersonToNotify(taskId, details.id()), details.rowVersion());
        Set<String> properties = offeredProperties(job, notify.getPropertyList());
        Set<String> documents = offeredDocuments(job, notify.getSourceList());
        if (isNew) {
            String partyId = person(details.partyId(), details.newParty());
            Map<String, Object> params = params("SELECT count(*)::int FROM application.notify WHERE service_id = #{taskId} AND party_id = #{partyId}");
            params.put(WorkflowSqlProvider.TASK_ID, taskId);
            params.put("partyId", partyId);
            require(getRepository().getScalar(Integer.class, params) == 0, ClientMessage.CHECK_PERSON_LISTED);
            notify.setId(generateId());
            notify.setServiceId(taskId);
            notify.setPartyId(partyId);
        }
        notify.setRelationshipTypeCode(details.relationshipCode());
        notify.setDescription(details.description());
        if (!isNew && !isProtected(notify) && Party.TYPE_CODE_NON_NATURAL_PERSON.equals(notify.getParty().getTypeCode())) {
            notify.setAddressee(details.addressee());
            if (details.organisation() != null) {
                saveOfficeHolder(notify.getPartyId(), details.organisation());
            }
        }
        // The person and links are saved on their own, so that they need not be sent through again
        notify.setParty(null);
        notify.setPropertyList(null);
        notify.setSourceList(null);
        touch(notify);
        String id = getRepository().saveEntity(notify).getId();
        link(NotifyProperty.class, "notify_id", id, NotifyProperty::getBaUnitId, target -> {
            NotifyProperty link = new NotifyProperty();
            link.setNotifyId(id);
            link.setBaUnitId(target);
            return link;
        }, details.propertyIds(), properties);
        link(NotifyUsesSource.class, "notify_id", id, NotifyUsesSource::getSourceId, target -> {
            NotifyUsesSource link = new NotifyUsesSource();
            link.setNotifyId(id);
            link.setSourceId(target);
            return link;
        }, details.documentIds(), documents);
        if (isNew) {
            notePeople(taskId);
        }
        return id;
    }

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_VIEW_APPS)
    public boolean canChangeOfficeHolder(Party organisation) {
        return !organisation.isRedacted() && isInRole(organisation.isRightHolder() ? RolesConstants.PARTY_RIGHTHOLDERS_SAVE : RolesConstants.PARTY_SAVE);
    }

    /** Saved only if it is different, so that others need not have the role to change the organisation. */
    private void saveOfficeHolder(String partyId, NotifyDetails.Organisation wanted) {
        Party organisation = partyEJB.getParty(partyId);
        if (Objects.equals(StringUtility.empty(organisation.getAddressee()), StringUtility.empty(wanted.addressee()))) {
            return;
        }
        if (!canChangeOfficeHolder(organisation)) {
            throw new SOLAAccessException();
        }
        current(organisation, wanted.rowVersion()).setAddressee(wanted.addressee());
        partyEJB.saveParty(organisation);
    }

    @Override
    @RolesAllowed(RolesConstants.SERVICE_START_NOTIFY)
    public void removeNotify(String taskId, String notifyId) {
        workableJob(taskId, NOTIFY);
        Notify notify = found(getPersonToNotify(taskId, notifyId));
        List<NotifyAttempt> attempts = getRepository().getEntityList(NotifyAttempt.class, where("notify_id", notifyId));
        require(attempts == null || attempts.isEmpty(), ClientMessage.CHECK_NOTICE_RECORDED);
        notify.setParty(null);
        notify.setPropertyList(null);
        notify.setSourceList(null);
        delete(notify); // its links go with it
        notePeople(taskId);
    }

    @Override
    public List<NotifyRelationshipType> getNotifyRelationshipTypes(String languageCode) {
        return getRepository().getCodeList(NotifyRelationshipType.class, languageCode);
    }

    // Serving the notices

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_VIEW_APPS)
    public Map<String, List<NotifyAttempt>> getAttempts(String taskId, List<String> notifyIds) {
        if (notifyIds.isEmpty() || getJobOfTask(taskId, NOTIFY) == null) {
            return Map.of();
        }
        Map<String, Object> params = peopleParams(taskId, null);
        params.put(CommonSqlProvider.PARAM_WHERE_PART, WorkflowSqlProvider.whereAttempts(notifyIds.size()));
        params.put(CommonSqlProvider.PARAM_ORDER_BY_PART, "served_date, change_time");
        for (int i = 0; i < notifyIds.size(); i++) {
            params.put(WorkflowSqlProvider.PERSON + i, notifyIds.get(i));
        }
        List<NotifyAttempt> attempts = getRepository().getEntityList(NotifyAttempt.class, params);
        params.put(CommonSqlProvider.PARAM_QUERY, WorkflowSqlProvider.SELECT_PROTECTED_PEOPLE);
        List<String> hidden = getRepository().getScalarList(String.class, params);
        Map<String, List<NotifyAttempt>> byPerson = new LinkedHashMap<>();
        for (NotifyAttempt attempt : attempts == null ? List.<NotifyAttempt>of() : attempts) {
            if (hidden != null && hidden.contains(attempt.getNotifyId())) {
                // These could tell who the person is
                attempt.setAddressUsed(null);
                attempt.setServedBy(null);
                attempt.setNotes(null);
            }
            byPerson.computeIfAbsent(attempt.getNotifyId(), id -> new ArrayList<>()).add(attempt);
        }
        return byPerson;
    }

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_VIEW_APPS)
    public int countPeopleServed(String taskId) {
        if (getJobOfTask(taskId, NOTIFY) == null) {
            return 0;
        }
        Map<String, Object> params = peopleParams(taskId, null);
        params.put(CommonSqlProvider.PARAM_QUERY, WorkflowSqlProvider.COUNT_SERVED);
        return getRepository().getScalar(Integer.class, params);
    }

    @Override
    @RolesAllowed(RolesConstants.SERVICE_START_NOTIFY)
    public int recordAttempts(String taskId, Set<String> notifyIds, ContactKind contact, AttemptDetails details) {
        Application job = workableJob(taskId, NOTIFY);
        require(!notifyIds.isEmpty(), ClientMessage.CHECK_NOTICE_PEOPLE);
        checkAttempt(details);
        int without = 0;
        for (String notifyId : notifyIds) {
            Notify notify = found(getPersonToNotify(taskId, notifyId));
            String address = details.addressUsed();
            if (contact == ContactKind.NONE) {
                address = null;
            } else if (contact != null) {
                address = isProtected(notify) ? null : contact.of(notify.getParty());
                without += StringUtility.isEmpty(address) ? 1 : 0;
            }
            NotifyAttempt attempt = new NotifyAttempt();
            attempt.setId(generateId());
            attempt.setNotifyId(notifyId);
            fill(attempt, details, address, job);
            getRepository().saveEntity(attempt);
        }
        return without;
    }

    @Override
    @RolesAllowed(RolesConstants.SERVICE_START_NOTIFY)
    public void changeAttempt(String taskId, String notifyId, AttemptDetails details) {
        Application job = workableJob(taskId, NOTIFY);
        checkAttempt(details);
        NotifyAttempt attempt = current(attempt(taskId, notifyId, details.id()), details.rowVersion());
        require(!attempt.isWaiting(), ClientMessage.CHECK_EMAIL_WAITING);
        fill(attempt, details, details.addressUsed(), job);
        getRepository().saveEntity(attempt);
    }

    @Override
    @RolesAllowed(RolesConstants.SERVICE_START_NOTIFY)
    public void removeAttempt(String taskId, String notifyId, String attemptId, int rowVersion) {
        workableJob(taskId, NOTIFY);
        // If its email is being sent at this moment, this waits for the result; the entry has then changed, and stays
        Map<String, Object> params = params("SELECT e.id FROM system.email e JOIN application.notify_attempt a ON a.email_id = e.id WHERE a.id = #{value} FOR UPDATE OF e");
        params.put("value", attemptId);
        String emailId = getRepository().getScalar(String.class, params);
        NotifyAttempt attempt = current(attempt(taskId, notifyId, attemptId), rowVersion);
        if (emailId != null) {
            EmailTask email = systemEJB.getEmailTask(emailId);
            email.setEntityAction(EntityAction.DELETE);
            systemEJB.saveEmailTask(email);
        }
        delete(attempt);
    }

    @Override
    public boolean isEmailOn() {
        return mailQueueEJB.isEnabled() && getNoticeMeans(null).stream().anyMatch(means -> NotifyMethod.EMAIL.equals(means.getCode()) && "c".equals(means.getStatus()));
    }

    @Override
    @RolesAllowed(RolesConstants.SERVICE_START_NOTIFY)
    public EmailOutcome sendEmails(String taskId, Set<String> notifyIds, EmailDetails details) {
        Application job = workableJob(taskId, NOTIFY);
        require(isEmailOn(), ClientMessage.CHECK_EMAIL_OFF);
        require(!notifyIds.isEmpty(), ClientMessage.CHECK_NOTICE_PEOPLE);
        Document file = details.documentId() == null ? null : attachment(job, details.documentId());
        EmailWriter writer = new EmailWriter(systemEJB, mailAccountEJB.getAccount(), job, details, file);
        // One at a time for a task, so that pressing the button twice does not send everything twice
        Map<String, Object> lock = params("SELECT id FROM application.service WHERE id = #{value} FOR UPDATE");
        lock.put("value", taskId);
        getRepository().getScalar(String.class, lock);

        ObjectionPeriod period = getObjectionPeriod(taskId, NOTIFY);
        User sender = adminEJB.getCurrentUser();
        List<BaUnitBasic> jobProperties = getJobProperties(job.getId());
        Map<String, String> fields = new HashMap<>();
        fields.put(NoticeText.CLOSING_DATE, period == null ? null : NoticeText.day(period.getClosingDate()));
        EmailOutcome outcome = new EmailOutcome(new LinkedHashSet<>(), new LinkedHashSet<>(), new LinkedHashSet<>());
        for (String notifyId : notifyIds) {
            Notify notify = found(getPersonToNotify(taskId, notifyId));
            Party person = notify.getParty();
            if (!EmailWriter.canReceive(person)) {
                outcome.withoutAddress().add(notifyId);
                continue;
            }
            List<NotifyAttempt> attempts = getRepository().getEntityList(NotifyAttempt.class, where("notify_id", notifyId));
            if (attempts != null && attempts.stream().anyMatch(NotifyAttempt::isWaiting)) {
                outcome.alreadyWaiting().add(notifyId);
                continue;
            }
            List<BaUnitBasic> own = notify.getPropertyList();
            EmailWriter.Written written = writer.write(person, EmailWriter.officeHolder(person, notify.getAddressee()), own == null || own.isEmpty() ? jobProperties : own, fields);

            NotifyAttempt attempt = new NotifyAttempt();
            attempt.setId(generateId());
            attempt.setNotifyId(notifyId);
            attempt.setMethodCode(NotifyMethod.EMAIL);
            attempt.setServedDate(new Date());
            attempt.setAddressUsed(written.email().getRecipient());
            attempt.setServedBy((StringUtility.empty(sender.getFirstName()) + " " + StringUtility.empty(sender.getLastName())).trim());
            attempt.setResultCode(NotifyAttempt.WAITING);
            attempt.setEmailId(written.email().getId());
            attempt.setNotes(written.text());
            getRepository().saveEntity(attempt);
            outcome.queued().add(notifyId);
        }
        return outcome;
    }

    private Document attachment(Application job, String documentId) {
        require(offeredDocuments(job, null).contains(documentId), ClientMessage.CHECK_EMAIL_FILE);
        return applicationEJB.getDocumentFile(job.getId(), documentId);
    }

    /** An attempt the user may change: not one about a protected person, as they are not shown all of it. */
    private NotifyAttempt attempt(String taskId, String notifyId, String attemptId) {
        Notify notify = found(getPersonToNotify(taskId, notifyId));
        NotifyAttempt attempt = attemptId == null || isProtected(notify) ? null : getRepository().getEntity(NotifyAttempt.class, attemptId);
        return found(attempt != null && notifyId.equals(attempt.getNotifyId()) ? attempt : null);
    }

    private static boolean isProtected(Notify notify) {
        return notify.getParty() == null || notify.getParty().isRedacted();
    }

    private static void checkAttempt(AttemptDetails details) {
        require(!StringUtility.isEmpty(details.methodCode()), ClientMessage.CHECK_NOTICE_MEANS);
        require(details.servedDate() != null, ClientMessage.CHECK_NOTICE_DATE);
        Date tomorrow = Date.from(ZonedDateTime.now(ZoneId.systemDefault()).toLocalDate().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant());
        require(details.servedDate().before(tomorrow), ClientMessage.CHECK_NOTICE_FUTURE);
    }

    private static void fill(NotifyAttempt attempt, AttemptDetails details, String address, Application job) {
        attempt.setMethodCode(details.methodCode());
        attempt.setServedDate(details.servedDate());
        attempt.setAddressUsed(address);
        attempt.setServedBy(details.servedBy());
        attempt.setResultCode(details.resultCode());
        attempt.setProofCode(details.proofCode());
        attempt.setNotes(details.notes());
        // A document the user was not offered is neither added nor, if it was there already, lost
        Set<String> offered = offeredDocuments(job, null);
        if (details.documentId() == null ? offered.contains(attempt.getSourceId()) : offered.contains(details.documentId())) {
            attempt.setSourceId(details.documentId());
        }
    }

    @Override
    public List<NotifyMethod> getNoticeMeans(String languageCode) {
        return getRepository().getCodeList(NotifyMethod.class, languageCode);
    }

    @Override
    public List<NotifyProof> getNoticeProofs(String languageCode) {
        return getRepository().getCodeList(NotifyProof.class, languageCode);
    }

    @Override
    public List<ObjectionPeriodType> getObjectionPeriodTypes(String languageCode) {
        return getRepository().getCodeList(ObjectionPeriodType.class, languageCode);
    }

    // The objection period, shared by the notification, objection and public display tasks of a job

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_VIEW_APPS)
    public ObjectionPeriod getObjectionPeriod(String taskId, String taskType) {
        Application job = getJobOfTask(taskId, taskType);
        return job == null ? null : getRepository().getEntity(ObjectionPeriod.class, job.getId());
    }

    @Override
    @RolesAllowed({RolesConstants.SERVICE_START_NOTIFY, RolesConstants.SERVICE_START_OBJECTIONS, RolesConstants.SERVICE_START_PUBLIC_DISPLAY})
    public ObjectionPeriod saveObjectionPeriod(String taskId, String taskType, PeriodDetails details) {
        Application job = workableJob(taskId, taskType);
        ObjectionPeriod period = getRepository().getEntity(ObjectionPeriod.class, job.getId());
        if (period != null) {
            current(period, details.rowVersion());
        }
        if (details.typeCode() == null && details.startDate() == null && details.length() == null && details.closingDate() == null) {
            if (period != null) {
                delete(period);
            }
            return null;
        }
        Integer length = details.length();
        String unit = details.unit();
        if (length == null && details.closingDate() == null && details.typeCode() != null) {
            // The usual period of the process
            ObjectionPeriodType type = found(getRepository().getCode(ObjectionPeriodType.class, details.typeCode(), null));
            length = type.getPeriodLength();
            unit = type.getLengthUnit();
        }
        require(length == null ? details.closingDate() != null : details.startDate() != null, ClientMessage.CHECK_PERIOD_NEEDED);
        require(length == null || length >= 1 && length <= 3650, ClientMessage.CHECK_PERIOD_LENGTH);
        Date closing = details.closingDate();
        if (length != null) {
            ZonedDateTime start = details.startDate().toInstant().atZone(ZoneId.systemDefault());
            closing = Date.from((ObjectionPeriod.MONTH.equals(unit) ? start.plusMonths(length) : start.plusDays(length)).toInstant());
        }
        require(details.startDate() == null || !closing.before(details.startDate()), ClientMessage.CHECK_PERIOD_DATES);
        if (period == null) {
            period = new ObjectionPeriod();
            period.setApplicationId(job.getId());
        }
        period.setTypeCode(details.typeCode());
        period.setStartDate(details.startDate());
        period.setPeriodLength(length);
        period.setLengthUnit(unit == null ? ObjectionPeriod.DAY : unit);
        period.setClosingDate(closing);
        return getRepository().saveEntity(period);
    }

    @Override
    public List<EmailTemplate> getEmailTemplates(TemplateUse use, String languageCode) {
        return getRepository().getCodeList(EmailTemplate.class, languageCode).stream().filter(item -> "c".equals(item.getStatus()) && use.name().equals(item.getUseCode())).toList();
    }

    // Objections

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_VIEW_APPS)
    public List<Objection> getObjections(String taskId) {
        return records(Objection.class, taskId, OBJECTIONS);
    }

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_VIEW_APPS)
    public Objection getObjection(String taskId, String objectionId) {
        return record(Objection.class, Objection::getServiceId, objectionId, taskId, OBJECTIONS);
    }

    @Override
    @RolesAllowed(RolesConstants.SERVICE_START_OBJECTIONS)
    public String saveObjection(String taskId, ObjectionDetails details) {
        Application job = workableJob(taskId, OBJECTIONS);
        boolean isNew = details.id() == null;
        require(details.lodgedDate() != null, ClientMessage.CHECK_OBJECTION_LODGED);
        require(details.resolutionDate() == null || !details.resolutionDate().before(details.lodgedDate()), ClientMessage.CHECK_OBJECTION_DATES);
        Objection objection = isNew ? new Objection() : current(getObjection(taskId, details.id()), details.rowVersion());
        List<BaUnitBasic> about = objection.getPropertyList() == null ? List.of() : objection.getPropertyList();
        Set<String> documents = offeredDocuments(job, objection.getSourceList());
        String status = isNew ? null : objection.getStatusCode();
        require(Objects.equals(status, details.statusCode())
                || !INFO_REQUESTED.equals(status) && !Set.of(INFO_REQUESTED, LAPSED).contains(details.statusCode()), ClientMessage.CHECK_REQUEST_STATUS);
        if (isNew) {
            objection.setId(generateId());
        }
        objection.setServiceId(taskId);
        objection.setNr(details.nr());
        objection.setStatusCode(details.statusCode());
        objection.setLodgedDate(details.lodgedDate());
        objection.setDescription(details.description());
        objection.setResolutionDate(details.resolutionDate());
        objection.setResolution(details.resolution());
        objection.setAuthorityCode(details.authorityCode());
        ObjectionPeriod period = getRepository().getEntity(ObjectionPeriod.class, job.getId());
        if (period != null && period.isLate(details.lodgedDate())) {
            require(details.lateDecision() == null || !StringUtility.isEmpty(details.lateReason()), ClientMessage.CHECK_LATE_REASON);
            objection.setLateDecision(details.lateDecision());
            objection.setLateReason(details.lateReason());
        }
        clearLists(objection);
        touch(objection);
        String id = getRepository().saveEntity(objection).getId();
        linkProperty(id, details.propertyId(), about.stream().map(BaUnitBasic::getId).collect(Collectors.toSet()));
        link(ObjectionUsesSource.class, "objection_id", id, ObjectionUsesSource::getSourceId, target -> {
            ObjectionUsesSource link = new ObjectionUsesSource();
            link.setObjectionId(id);
            link.setSourceId(target);
            return link;
        }, details.documentIds(), documents);
        if (isNew) {
            details.objectorIds().forEach(partyId -> linkObjector(id, person(partyId, null)));
            noteObjections(taskId);
        }
        return id;
    }

    /** Makes this the one property of the objection. The property the user saw before is replaced. */
    private void linkProperty(String objectionId, String propertyId, Set<String> shown) {
        List<ObjectionProperty> links = getRepository().getEntityList(ObjectionProperty.class, where("objection_id", objectionId));
        List<ObjectionProperty> linked = links == null ? List.of() : links;
        boolean hidden = linked.stream().anyMatch(link -> !shown.contains(link.getBaUnitId()));
        if (propertyId == null) {
            // About a property this user may not see: that stays as it is
            require(hidden && shown.isEmpty(), ClientMessage.CHECK_OBJECTION_PROPERTY);
            return;
        }
        if (hidden || !shown.contains(propertyId) && !propertyFinderEJB.isVisible(propertyId)) {
            throw new SOLAAccessException();
        }
        linked.stream().filter(link -> !propertyId.equals(link.getBaUnitId())).forEach(this::delete);
        if (linked.stream().noneMatch(link -> propertyId.equals(link.getBaUnitId()))) {
            ObjectionProperty link = new ObjectionProperty();
            link.setObjectionId(objectionId);
            link.setBaUnitId(propertyId);
            getRepository().saveEntity(link);
        }
    }

    private void linkObjector(String objectionId, String partyId) {
        ObjectionParty link = new ObjectionParty();
        link.setObjectionId(objectionId);
        link.setPartyId(partyId);
        getRepository().saveEntity(link);
    }

    @Override
    @RolesAllowed(RolesConstants.SERVICE_START_OBJECTIONS)
    public void removeObjection(String taskId, String objectionId) {
        workableJob(taskId, OBJECTIONS);
        Objection objection = found(getObjection(taskId, objectionId));
        Map<String, Object> asked = params("SELECT count(*)::int FROM application.info_request WHERE objection_id = #{value}");
        asked.put("value", objectionId);
        require(getRepository().getScalar(Integer.class, asked) == 0, ClientMessage.CHECK_REQUEST_KEPT);
        clearLists(objection);
        delete(objection); // its comments and links go with it
        noteObjections(taskId);
    }

    private void noteObjections(String taskId) {
        noteCount(taskId, getObjections(taskId).size(), "Objection", "Objections");
    }

    static void clearLists(Objection objection) {
        objection.setCommentList(null);
        objection.setSourceList(null);
        objection.setPartyList(null);
        objection.setPropertyList(null);
    }

    @Override
    @RolesAllowed(RolesConstants.SERVICE_START_OBJECTIONS)
    public void addObjector(String taskId, String objectionId, String partyId, Party newParty) {
        workableJob(taskId, OBJECTIONS);
        found(getObjection(taskId, objectionId));
        String person = person(partyId, newParty);
        List<ObjectionParty> links = getRepository().getEntityList(ObjectionParty.class, where("objection_id", objectionId));
        require(links == null || links.stream().noneMatch(link -> person.equals(link.getPartyId())), ClientMessage.CHECK_PERSON_LISTED);
        linkObjector(objectionId, person);
    }

    @Override
    @RolesAllowed(RolesConstants.SERVICE_START_OBJECTIONS)
    public void removeObjector(String taskId, String objectionId, String partyId) {
        workableJob(taskId, OBJECTIONS);
        List<Party> shown = found(getObjection(taskId, objectionId)).getPartyList();
        Set<String> offered = shown == null ? Set.of() : shown.stream().map(Party::getId).filter(id -> id.equals(partyId)).collect(Collectors.toSet());
        link(ObjectionParty.class, "objection_id", objectionId, ObjectionParty::getPartyId, null, Set.of(), offered);
    }

    @Override
    @RolesAllowed(RolesConstants.SERVICE_START_OBJECTIONS)
    public void addComment(String taskId, String objectionId, String comment) {
        workableJob(taskId, OBJECTIONS);
        found(getObjection(taskId, objectionId));
        require(!StringUtility.isEmpty(comment), ClientMessage.CHECK_COMMENT_NEEDED);
        ObjectionComment entry = new ObjectionComment();
        entry.setId(generateId());
        entry.setObjectionId(objectionId);
        entry.setUserName(getUserName());
        entry.setCommentDate(new Date());
        entry.setComment(comment);
        getRepository().saveEntity(entry);
    }

    @Override
    @RolesAllowed(RolesConstants.SERVICE_START_OBJECTIONS)
    public void changeComment(String taskId, String objectionId, String commentId, String comment) {
        ObjectionComment entry = ownComment(taskId, objectionId, commentId);
        require(!StringUtility.isEmpty(comment), ClientMessage.CHECK_COMMENT_NEEDED);
        entry.setComment(comment);
        getRepository().saveEntity(entry);
    }

    @Override
    @RolesAllowed(RolesConstants.SERVICE_START_OBJECTIONS)
    public void removeComment(String taskId, String objectionId, String commentId) {
        delete(ownComment(taskId, objectionId, commentId));
    }

    private ObjectionComment ownComment(String taskId, String objectionId, String commentId) {
        workableJob(taskId, OBJECTIONS);
        List<ObjectionComment> comments = found(getObjection(taskId, objectionId)).getCommentList();
        ObjectionComment entry = found(comments == null ? null
                : comments.stream().filter(item -> item.getId().equals(commentId)).findFirst().orElse(null));
        require(getUserName().equals(entry.getUserName()) || isInRole(RolesConstants.WORKFLOW_EDIT_OBJECTION_COMMENT), ClientMessage.CHECK_COMMENT_AUTHOR);
        return entry;
    }

    @Override
    public List<ObjectionStatus> getObjectionStatuses(String languageCode) {
        return getRepository().getCodeList(ObjectionStatus.class, languageCode);
    }

    @Override
    public List<Authority> getAuthorities(String languageCode) {
        return getRepository().getCodeList(Authority.class, languageCode);
    }

    // Public display

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_VIEW_APPS)
    public List<PublicDisplayItem> getDisplays(String taskId) {
        return records(PublicDisplayItem.class, taskId, DISPLAY).stream()
                .sorted(Comparator.comparing(PublicDisplayItem::getDisplayFrom, Comparator.nullsLast(Comparator.naturalOrder()))).toList();
    }

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_VIEW_APPS)
    public PublicDisplayItem getDisplay(String taskId, String displayId) {
        return record(PublicDisplayItem.class, PublicDisplayItem::getServiceId, displayId, taskId, DISPLAY);
    }

    @Override
    @RolesAllowed(RolesConstants.SERVICE_START_PUBLIC_DISPLAY)
    public String saveDisplay(String taskId, DisplayDetails details) {
        Application job = workableJob(taskId, DISPLAY);
        boolean isNew = details.id() == null;
        require(!StringUtility.isEmpty(details.typeCode()) && !StringUtility.isEmpty(details.statusCode()), ClientMessage.CHECK_DISPLAY_NEEDED);
        require(details.displayTo() == null || details.displayFrom() != null && !details.displayTo().before(details.displayFrom()), ClientMessage.CHECK_DISPLAY_DATES);
        PublicDisplayItem item = isNew ? new PublicDisplayItem() : current(getDisplay(taskId, details.id()), details.rowVersion());
        Set<String> documents = offeredDocuments(job, item.getSourceList());
        if (isNew) {
            item.setId(generateId());
            item.setServiceId(taskId);
        }
        item.setTypeCode(details.typeCode());
        item.setReferenceNr(details.nr());
        item.setPlace(details.place());
        item.setDisplayFrom(details.displayFrom());
        item.setDisplayTo(details.displayTo());
        item.setStatusCode(details.statusCode());
        item.setDescription(details.description());
        item.setSourceList(null);
        touch(item);
        String id = getRepository().saveEntity(item).getId();
        link(PublicDisplayItemUsesSource.class, "public_display_item_id", id, PublicDisplayItemUsesSource::getSourceId, target -> {
            PublicDisplayItemUsesSource link = new PublicDisplayItemUsesSource();
            link.setPublicDisplayItemId(id);
            link.setSourceId(target);
            return link;
        }, details.documentIds(), documents);
        if (isNew) {
            noteDisplays(taskId);
        }
        return id;
    }

    @Override
    @RolesAllowed(RolesConstants.SERVICE_START_PUBLIC_DISPLAY)
    public void removeDisplay(String taskId, String displayId) {
        workableJob(taskId, DISPLAY);
        PublicDisplayItem item = found(getDisplay(taskId, displayId));
        item.setSourceList(null);
        delete(item); // its links go with it
        noteDisplays(taskId);
    }

    private void noteDisplays(String taskId) {
        noteCount(taskId, getDisplays(taskId).size(), "Display Item", "Display Items");
    }

    @Override
    public List<PublicDisplayItemType> getDisplayTypes(String languageCode) {
        return getRepository().getCodeList(PublicDisplayItemType.class, languageCode);
    }

    @Override
    public List<PublicDisplayItemStatus> getDisplayStatuses(String languageCode) {
        return getRepository().getCodeList(PublicDisplayItemStatus.class, languageCode);
    }

    // Helpers

    /** The task's records, for a user who may see its job. */
    private <T extends AbstractReadOnlyEntity> List<T> records(Class<T> type, String taskId, String taskType) {
        List<T> records = getJobOfTask(taskId, taskType) == null ? null : getRepository().getEntityList(type, where("service_id", taskId));
        return records == null ? List.of() : records;
    }

    /** One record of the task, or null if it is not there, belongs to another task, or is not for this user. */
    private <T extends AbstractReadOnlyEntity> T record(Class<T> type, Function<T, String> task, String id, String taskId, String taskType) {
        T record = id == null || getJobOfTask(taskId, taskType) == null ? null : getRepository().getEntity(type, id);
        return record != null && taskId.equals(task.apply(record)) ? record : null;
    }

    private static <T> T found(T record) {
        if (record == null) {
            throw new SOLAAccessException();
        }
        return record;
    }

    private static <T extends AbstractVersionedEntity> T current(T record, int rowVersion) {
        if (found(record).getRowVersion() != rowVersion) {
            throw new OptimisticLockException();
        }
        return record;
    }

    /** Makes the save count as a change even if only links differ, so that a second person with the old page open is told. */
    private static void touch(AbstractVersionedEntity record) {
        if (!record.isNew()) {
            record.setChangeUser(null);
        }
    }

    private void delete(AbstractVersionedEntity record) {
        record.setEntityAction(EntityAction.DELETE);
        getRepository().saveEntity(record);
    }

    /** Needed because a new notification, objection or comment without an id gives a different one each time it is asked. */
    private static String generateId() {
        return UUID.randomUUID().toString();
    }

    private static Map<String, Object> params(String sql) {
        Map<String, Object> params = new HashMap<>();
        params.put(CommonSqlProvider.PARAM_QUERY, sql);
        return params;
    }

    private static Map<String, Object> where(String column, String value) {
        Map<String, Object> params = new HashMap<>();
        params.put(CommonSqlProvider.PARAM_WHERE_PART, column + " = #{value}");
        params.put("value", value);
        return params;
    }

    private static void require(boolean ok, String messageCode) {
        if (!ok) {
            throw new SOLAException(messageCode);
        }
    }
}
