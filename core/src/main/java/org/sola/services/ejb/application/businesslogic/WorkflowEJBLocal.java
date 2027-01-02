package org.sola.services.ejb.application.businesslogic;

import jakarta.ejb.Local;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.sola.services.common.ejbs.AbstractEJBLocal;
import org.sola.services.ejb.administrative.repository.entities.BaUnitBasic;
import org.sola.services.ejb.application.repository.entities.Application;
import org.sola.services.ejb.application.repository.entities.Authority;
import org.sola.services.ejb.application.repository.entities.EmailTemplate;
import org.sola.services.ejb.application.repository.entities.Notify;
import org.sola.services.ejb.application.repository.entities.NotifyAttempt;
import org.sola.services.ejb.application.repository.entities.NotifyMethod;
import org.sola.services.ejb.application.repository.entities.NotifyProof;
import org.sola.services.ejb.application.repository.entities.NotifyRelationshipType;
import org.sola.services.ejb.application.repository.entities.Objection;
import org.sola.services.ejb.application.repository.entities.ObjectionPeriod;
import org.sola.services.ejb.application.repository.entities.ObjectionPeriodType;
import org.sola.services.ejb.application.repository.entities.ObjectionStatus;
import org.sola.services.ejb.application.repository.entities.PublicDisplayItem;
import org.sola.services.ejb.application.repository.entities.PublicDisplayItemStatus;
import org.sola.services.ejb.application.repository.entities.PublicDisplayItemType;
import org.sola.services.ejb.party.repository.entities.Party;
import org.sola.services.ejb.search.repository.entities.PartySearchResult;

/** Working on the tasks of a job: starting and completing them, people to notify, and objections. */
@Local
public interface WorkflowEJBLocal extends AbstractEJBLocal {

    /** The job a task belongs to, or null if there is no such task of this type, or the user is not cleared to see the job. */
    Application getJobOfTask(String taskId, String taskType);

    /** Whether the user may change what is recorded under a task: the job is lodged and assigned, the task is started, and the user has the role for it. */
    boolean isWorkable(Application job, String taskId);

    void assignToMe(String jobId, String languageCode);

    /** These three give the messages of the business rules that were not met but do not stop the action. */
    List<String> startTask(String jobId, String taskId, String languageCode);

    List<String> completeTask(String jobId, String taskId, String languageCode);

    List<String> reopenTask(String jobId, String taskId, String languageCode);

    /** The properties listed on the job or changed by its tasks. */
    List<BaUnitBasic> getJobProperties(String jobId);

    /** One page of the people to notify, as a list for a whole valuation roll can be thousands long. The name may be empty. */
    List<Notify> getPeopleToNotify(String taskId, String name, int from, int count);

    int countPeopleToNotify(String taskId, String name);

    Notify getPersonToNotify(String taskId, String notifyId);

    /** Adds the owners, occupiers and other right holders of the job's properties who are not on the list yet. Returns how many were added. */
    int findPeopleToNotify(String taskId);

    String saveNotify(String taskId, NotifyDetails details);

    /** Whether this user may change to whom all notices of this organisation are addressed. SOLA has a separate role for those with rights in land. */
    boolean canChangeOfficeHolder(Party organisation);

    /** Refused if service of a notice is recorded for the person, so that the record of it is not lost with them. */
    void removeNotify(String taskId, String notifyId);

    /** The attempts at serving a notice on these people, by the id of their notification, oldest first. */
    Map<String, List<NotifyAttempt>> getAttempts(String taskId, List<String> notifyIds);

    /** How many of the people have at least one attempt with the result "served". */
    int countPeopleServed(String taskId);

    /**
     * Records the same new attempt for one or more people. With a kind of contact, the address or number is taken from each person's own record;
     * returns for how many it was missing there.
     */
    int recordAttempts(String taskId, Set<String> notifyIds, ContactKind contact, AttemptDetails details);

    void changeAttempt(String taskId, String notifyId, AttemptDetails details);

    /** An email that is still waiting is not sent then. */
    void removeAttempt(String taskId, String notifyId, String attemptId, int rowVersion);

    /** Whether emails can be sent: the service is switched on, and email is one of the means of service in use. */
    boolean isEmailOn();

    /** The standard texts offered for this use. Those switched off are left out. */
    List<EmailTemplate> getEmailTemplates(TemplateUse use, String languageCode);

    /** Puts an email in the queue for each person with an address, and records it as an attempt to serve the notice. */
    EmailOutcome sendEmails(String taskId, Set<String> notifyIds, EmailDetails details);

    /** The job's objection period, or null if none is set. The task is a notification or objection task of the job. */
    ObjectionPeriod getObjectionPeriod(String taskId, String taskType);

    /** Sets, changes or (all empty) removes the period. With a length, the closing date is that long after the start date.
     * With neither, the usual length of the process is used. */
    ObjectionPeriod saveObjectionPeriod(String taskId, String taskType, PeriodDetails details);

    List<Objection> getObjections(String taskId);

    Objection getObjection(String taskId, String objectionId);

    String saveObjection(String taskId, ObjectionDetails details);

    void removeObjection(String taskId, String objectionId);

    void addObjector(String taskId, String objectionId, String partyId, Party newParty);

    void removeObjector(String taskId, String objectionId, String partyId);

    /** Records an event or comment under the user's own name and the present time. */
    void addComment(String taskId, String objectionId, String comment);

    void changeComment(String taskId, String objectionId, String commentId, String comment);

    void removeComment(String taskId, String objectionId, String commentId);

    /** People whose name matches. Those the user is not cleared to read are left out. */
    List<PartySearchResult> searchPeople(String name);

    List<NotifyRelationshipType> getNotifyRelationshipTypes(String languageCode);

    /** All means of service, also those switched off, as older records can still have them. */
    List<NotifyMethod> getNoticeMeans(String languageCode);

    List<NotifyProof> getNoticeProofs(String languageCode);

    /** The processes that allow objections, each with its usual period. */
    List<ObjectionPeriodType> getObjectionPeriodTypes(String languageCode);

    List<ObjectionStatus> getObjectionStatuses(String languageCode);

    List<Authority> getAuthorities(String languageCode);

    /** The public displays of the task, by the date they start; those without a date last. */
    List<PublicDisplayItem> getDisplays(String taskId);

    PublicDisplayItem getDisplay(String taskId, String displayId);

    /** Returns the id. */
    String saveDisplay(String taskId, DisplayDetails details);

    void removeDisplay(String taskId, String displayId);

    List<PublicDisplayItemType> getDisplayTypes(String languageCode);

    List<PublicDisplayItemStatus> getDisplayStatuses(String languageCode);
}
