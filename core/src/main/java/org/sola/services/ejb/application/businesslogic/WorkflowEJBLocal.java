package org.sola.services.ejb.application.businesslogic;

import jakarta.ejb.Local;
import java.util.List;
import org.sola.services.common.ejbs.AbstractEJBLocal;
import org.sola.services.ejb.administrative.repository.entities.BaUnitBasic;
import org.sola.services.ejb.application.repository.entities.Application;
import org.sola.services.ejb.application.repository.entities.Authority;
import org.sola.services.ejb.application.repository.entities.Notify;
import org.sola.services.ejb.application.repository.entities.NotifyRelationshipType;
import org.sola.services.ejb.application.repository.entities.Objection;
import org.sola.services.ejb.application.repository.entities.ObjectionStatus;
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

    void startTask(String jobId, String taskId, String languageCode);

    void completeTask(String jobId, String taskId, String languageCode);

    void reopenTask(String jobId, String taskId, String languageCode);

    /** The properties listed on the job or changed by its tasks. */
    List<BaUnitBasic> getJobProperties(String jobId);

    /** One page of the people to notify, as a list for a whole valuation roll can be thousands long. The name may be empty. */
    List<Notify> getPeopleToNotify(String taskId, String name, int from, int count);

    int countPeopleToNotify(String taskId, String name);

    Notify getPersonToNotify(String taskId, String notifyId);

    /** Adds the owners, occupiers and other right holders of the job's properties who are not on the list yet. Returns how many were added. */
    int findPeopleToNotify(String taskId);

    String saveNotify(String taskId, NotifyDetails details);

    void removeNotify(String taskId, String notifyId);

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

    List<ObjectionStatus> getObjectionStatuses(String languageCode);

    List<Authority> getAuthorities(String languageCode);
}
