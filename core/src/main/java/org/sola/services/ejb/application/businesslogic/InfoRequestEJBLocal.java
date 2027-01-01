package org.sola.services.ejb.application.businesslogic;

import jakarta.ejb.Local;
import java.util.Date;
import java.util.List;
import org.sola.services.common.ejbs.AbstractEJBLocal;
import org.sola.services.ejb.application.repository.entities.InfoRequest;
import org.sola.services.ejb.application.repository.entities.InfoRequestType;
import org.sola.services.ejb.party.repository.entities.Party;

/**
 * Asking for information or corrections. About a job, this uses SOLA's own actions: the job goes on hold (requisition), goes on when the reply is in
 * (resubmit), or lapses. About an objection, only that objection waits. Every action but asking needs the version of the request the user saw.
 */
@Local
public interface InfoRequestEJBLocal extends AbstractEJBLocal {

    /** Whether the user may ask something about the job itself now. */
    boolean isJobAskable(String jobId);

    /** Who can be asked: the objectors, or for the job itself its contact and, in Registry, its agent. People the user may not see are left out. */
    List<Party> getPeople(String jobId, String taskId, String objectionId);

    /** Gives the id of the request. If the means is email and the system sends emails, it sends this one. */
    String ask(InfoRequestDetails details, String languageCode);

    /** The requests of a job, also those about its objections, oldest first. */
    List<InfoRequest> getRequests(String jobId);

    /** One request, or null if it does not exist or the user may not see it. */
    InfoRequest getRequest(String id);

    /** Requests still waiting for a reply, on all jobs the user may see, the earliest to reply by first. */
    List<InfoRequest> getWaiting(int from, int count);

    int countWaiting();

    /** Whether the user may act on a request that is still waiting. */
    boolean isWorkable(InfoRequest request);

    boolean isLapsable(InfoRequest request);

    void changeReplyBy(String id, int rowVersion, Date replyBy);

    /** Records the reply. The job goes on, or the objection gets its earlier status back. */
    void answer(String id, int rowVersion, String reply, String languageCode);

    /** As answer, but without a reply: it is no longer needed. */
    void cancel(String id, int rowVersion, String languageCode);

    /** Lets the job or objection lapse for want of a reply. The business rules for the target info_request decide whether it may. Gives their warnings. */
    List<String> lapse(String id, int rowVersion, String languageCode);

    List<InfoRequestType> getTypes(String languageCode);
}
