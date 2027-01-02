package org.sola.services.ejb.application.businesslogic;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.OptimisticLockException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.sola.common.RolesConstants;
import org.sola.common.SOLAAccessException;
import org.sola.common.SOLAException;
import org.sola.common.StringUtility;
import org.sola.common.messaging.ClientMessage;
import org.sola.services.common.EntityAction;
import org.sola.services.common.LocalInfo;
import org.sola.services.common.ejbs.AbstractEJB;
import org.sola.services.common.repository.CommonSqlProvider;
import org.sola.services.common.repository.RepositoryUtility;
import org.sola.services.common.repository.entities.AbstractVersionedEntity;
import org.sola.services.ejb.administrative.businesslogic.AdministrativeEJBLocal;
import org.sola.services.ejb.administrative.repository.entities.BaUnitBasic;
import org.sola.services.ejb.administrative.repository.entities.SourceDescribesValuation;
import org.sola.services.ejb.administrative.repository.entities.Valuation;
import org.sola.services.ejb.administrative.repository.entities.ValuationLevelChange;
import org.sola.services.ejb.administrative.repository.entities.ValuationType;
import org.sola.services.ejb.application.repository.entities.Application;
import org.sola.services.ejb.source.repository.entities.Source;
import org.sola.services.ejb.transaction.businesslogic.TransactionEJBLocal;
import org.sola.services.ejb.transaction.repository.entities.TransactionBasic;

/**
 * As in SOLA State Land, a valuation belongs to the transaction of its task, and its amount is only for users cleared for confidential information.
 * A new valuation is confidential, and so are its documents, until someone who may change levels decides otherwise.
 * Every action on a task goes through {@link WorkflowEJB#getJobOfTask}, and so refuses anyone who is not cleared to see that job.
 */
@Stateless
@EJB(name = "java:app/ValuationEJBLocal", beanInterface = ValuationEJBLocal.class)
public class ValuationEJB extends AbstractEJB implements ValuationEJBLocal {

    private static final String TASK = RolesConstants.SERVICE_START_VALUATION;
    /** The level of a new valuation, and the least SOLA asks for an amount. */
    private static final String CONFIDENTIAL = RolesConstants.CLASSIFICATION_CONFIDENTIAL;
    private static final Set<String> LEVELS = Set.of(RolesConstants.CLASSIFICATION_UNRESTRICTED, RolesConstants.CLASSIFICATION_RESTRICTED, CONFIDENTIAL,
            RolesConstants.CLASSIFICATION_SECRET, RolesConstants.CLASSIFICATION_TOPSECRET);

    @EJB
    private WorkflowEJBLocal workflowEJB;
    @EJB
    private PropertyFinderEJBLocal propertyFinderEJB;
    @EJB
    private AdministrativeEJBLocal administrativeEJB;
    @EJB
    private TransactionEJBLocal transactionEJB;

    @Override
    protected void postConstruct() {
        setEntityPackage(Valuation.class.getPackage().getName());
    }

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_VIEW_APPS)
    public List<Valuation> getValuations(String taskId) {
        String transactionId = workflowEJB.getJobOfTask(taskId, TASK) == null ? null : transactionOf(taskId);
        return transactionId == null ? List.of() : valuations("transaction_id", transactionId);
    }

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_VIEW_APPS)
    public Valuation getValuation(String taskId, String valuationId) {
        String transactionId = valuationId == null || workflowEJB.getJobOfTask(taskId, TASK) == null ? null : transactionOf(taskId);
        Valuation valuation = transactionId == null ? null : getRepository().getEntity(Valuation.class, valuationId);
        return valuation != null && transactionId.equals(valuation.getTransactionId()) ? valuation : null;
    }

    @Override
    @RolesAllowed(RolesConstants.SERVICE_START_VALUATION)
    public String saveValuation(String taskId, ValuationDetails details) {
        Application job = workableJob(taskId);
        boolean isNew = details.id() == null;
        // Without clearance they could not see it again after saving
        require(!isNew || RepositoryUtility.hasSecurityClearance(CONFIDENTIAL), ClientMessage.CHECK_VALUATION_CLEARANCE);
        Valuation valuation = isNew ? new Valuation() : found(getValuation(taskId, details.id()));
        if (!isNew && valuation.getRowVersion() != details.rowVersion()) {
            throw new OptimisticLockException();
        }
        require(!StringUtility.isEmpty(details.nr()) && details.valuationDate() != null && !StringUtility.isEmpty(details.typeCode()), ClientMessage.CHECK_VALUATION_NEEDED);
        if (!valuation.isRedacted()) {
            require(details.amount() != null && details.amount().signum() >= 0 && details.amount().stripTrailingZeros().scale() <= 2, ClientMessage.CHECK_VALUATION_AMOUNT);
            valuation.setAmount(details.amount());
        }
        Set<String> offered = WorkflowEJB.offeredDocuments(job, valuation.getSourceList());
        List<SourceDescribesValuation> links = isNew ? List.of() : links(details.id());
        // A document this user may not see stays linked, and counts
        require(details.documentIds().stream().anyMatch(offered::contains) || links.stream().anyMatch(link -> !offered.contains(link.getSourceId())),
                ClientMessage.CHECK_VALUATION_DOCUMENT);
        if (isNew) {
            require(details.propertyId() != null, ClientMessage.CHECK_VALUATION_PROPERTY);
            if (!propertyFinderEJB.isVisible(details.propertyId())) {
                throw new SOLAAccessException();
            }
            valuation.setId(UUID.randomUUID().toString());
            valuation.setBaUnitId(details.propertyId());
            valuation.setClassificationCode(CONFIDENTIAL);
            // The valuation takes this over when it is saved
            LocalInfo.setTransactionId(transactionEJB.getTransactionByServiceId(taskId, true, TransactionBasic.class).getId());
        } else {
            valuation.setChangeUser(null); // counts as a change even if only the documents differ, so that a second person with the old page open is told
        }
        valuation.setNr(details.nr().trim());
        valuation.setValuationDate(details.valuationDate());
        valuation.setTypeCode(details.typeCode());
        valuation.setSource(details.valuer());
        valuation.setDescription(details.description());
        Map<String, Source> ticked = new HashMap<>();
        Stream.of(job.getSourceList(), valuation.getSourceList()).filter(Objects::nonNull).flatMap(List::stream)
                .filter(document -> offered.contains(document.getId()) && details.documentIds().contains(document.getId())).forEach(document -> ticked.put(document.getId(), document));
        valuation.setSourceList(null);
        String id = getRepository().saveEntity(valuation).getId();
        linkDocuments(id, links, details.documentIds(), offered);
        ticked.values().stream().filter(document -> rank(document.getClassificationCode()) < rank(valuation.getClassificationCode()))
                .forEach(document -> raise(document.getId(), valuation.getClassificationCode()));
        return id;
    }

    @Override
    @RolesAllowed(RolesConstants.CLASSIFICATION_CHANGE_CLASS)
    public LevelOutcome changeLevel(String taskId, String valuationId, int rowVersion, String levelCode, String reason) {
        Valuation valuation = found(getValuation(taskId, valuationId));
        if (valuation.getRowVersion() != rowVersion) {
            throw new OptimisticLockException();
        }
        require(!StringUtility.isEmpty(levelCode) && !StringUtility.isEmpty(reason) && !reason.isBlank(), ClientMessage.CHECK_VALUATION_LEVEL);
        // Nobody can put it above their own level, or they would lock themselves out, nor open an amount they may not see
        if (!LEVELS.contains(levelCode) || !RepositoryUtility.hasSecurityClearance(levelCode) || valuation.isRedacted()) {
            throw new SOLAAccessException();
        }
        String before = valuation.getClassificationCode();
        String level = rank(levelCode) == 1 ? null : levelCode;
        require(rank(before) != rank(level) || rank(amountLevel(valuation)) != rank(level), ClientMessage.CHECK_VALUATION_SAME_LEVEL);
        ValuationLevelChange change = new ValuationLevelChange();
        change.setId(UUID.randomUUID().toString());
        change.setValuationId(valuationId);
        change.setFromCode(before);
        change.setFromRedactCode(valuation.getRedactCode());
        change.setToCode(level);
        change.setReason(reason.trim());

        List<Source> documents = valuation.getSourceList() == null ? List.of() : valuation.getSourceList();
        int changed = 0;
        for (Source document : documents) {
            String others = othersLevel(document.getId(), valuationId);
            String goal = rank(others) > rank(level) ? others : level;
            int now = rank(document.getClassificationCode());
            // One with a higher level of its own keeps it
            if (!document.isRedacted() && now != rank(goal) && (now <= rank(before) || now < rank(goal))) {
                setLevel(document, goal);
                now = rank(goal);
            }
            changed += now == rank(level) ? 1 : 0;
        }
        change.setDocumentsChanged(changed);
        change.setDocumentsKept(links(valuationId).size() - changed);

        valuation.setClassificationCode(level);
        valuation.setRedactCode(levelCode); // without one, SOLA would keep the amount confidential
        valuation.setSourceList(null);
        getRepository().saveEntity(valuation);
        getRepository().saveEntity(change);
        return new LevelOutcome(change.getDocumentsChanged(), change.getDocumentsKept());
    }

    @Override
    @RolesAllowed(RolesConstants.APPLICATION_VIEW_APPS)
    public List<ValuationLevelChange> getLevelChanges(String taskId, String valuationId) {
        if (getValuation(taskId, valuationId) == null) {
            return List.of();
        }
        Map<String, Object> params = where("valuation_id", valuationId);
        params.put(CommonSqlProvider.PARAM_ORDER_BY_PART, "change_time DESC");
        List<ValuationLevelChange> found = getRepository().getEntityList(ValuationLevelChange.class, params);
        return found == null ? List.of() : found;
    }

    private static String amountLevel(Valuation valuation) {
        return StringUtility.isEmpty(valuation.getRedactCode()) ? CONFIDENTIAL : valuation.getRedactCode();
    }

    /** The highest level of the other valuations, or their amounts, that this document serves. */
    private String othersLevel(String documentId, String valuationId) {
        Map<String, Object> params = new HashMap<>();
        params.put(CommonSqlProvider.PARAM_QUERY, "SELECT max(greatest(coalesce(v.classification_code, '01'), coalesce(v.redact_code, '03SEC_Confidential')) COLLATE \"C\") FROM administrative.valuation v "
                + "JOIN administrative.source_describes_valuation d ON d.valuation_id = v.id WHERE d.source_id = #{document} AND v.id != #{value}");
        params.put("document", documentId);
        params.put("value", valuationId);
        String level = getRepository().getScalar(String.class, params);
        return rank(level) == 1 ? null : level;
    }

    /** Straight into the database, as SOLA otherwise leaves the level alone for users without the role to change it. Only for raising it. */
    private void raise(String documentId, String level) {
        Map<String, Object> params = new HashMap<>();
        params.put(CommonSqlProvider.PARAM_QUERY, "UPDATE source.source SET classification_code = #{level}, change_user = #{user} WHERE id = #{document}");
        params.put("level", level);
        params.put("user", getUserName());
        params.put("document", documentId);
        getRepository().bulkUpdate(params);
    }

    private void setLevel(Source document, String level) {
        document.setClassificationCode(level);
        getRepository().saveEntity(document);
    }

    /** SOLA's levels start with their number. Without one, everyone may see it. */
    private static int rank(String level) {
        return StringUtility.isEmpty(level) ? 1 : level.matches("\\d\\d.*") ? Integer.parseInt(level.substring(0, 2)) : 99;
    }

    /** Only documents the user was offered are linked or taken off. */
    private void linkDocuments(String id, List<SourceDescribesValuation> links, Set<String> wanted, Set<String> offered) {
        links.stream().filter(link -> offered.contains(link.getSourceId()) && !wanted.contains(link.getSourceId())).forEach(this::delete);
        Set<String> linked = links.stream().map(SourceDescribesValuation::getSourceId).collect(Collectors.toSet());
        wanted.stream().filter(source -> offered.contains(source) && !linked.contains(source)).forEach(source -> {
            SourceDescribesValuation link = new SourceDescribesValuation();
            link.setValuationId(id);
            link.setSourceId(source);
            getRepository().saveEntity(link);
        });
    }

    @Override
    @RolesAllowed(RolesConstants.SERVICE_START_VALUATION)
    public void removeValuation(String taskId, String valuationId) {
        workableJob(taskId);
        Valuation valuation = found(getValuation(taskId, valuationId));
        valuation.setSourceList(null);
        delete(valuation); // its links go with it
    }

    @Override
    public List<ValuationType> getTypes(String languageCode) {
        return getRepository().getCodeList(ValuationType.class, languageCode);
    }

    @Override
    @RolesAllowed({RolesConstants.SERVICE_START_VALUATION, RolesConstants.ADMINISTRATIVE_BA_UNIT_SEARCH})
    public BaUnitBasic getProperty(String propertyId) {
        return propertyId == null || !propertyFinderEJB.isVisible(propertyId) ? null : administrativeEJB.getSummaryBaUnit(propertyId);
    }

    @Override
    @RolesAllowed({RolesConstants.SERVICE_START_VALUATION, RolesConstants.ADMINISTRATIVE_BA_UNIT_SEARCH})
    public List<Valuation> getPropertyValuations(String propertyId) {
        return getProperty(propertyId) == null ? List.of() : valuations("ba_unit_id", propertyId);
    }

    @Override
    @RolesAllowed({RolesConstants.SERVICE_START_VALUATION, RolesConstants.ADMINISTRATIVE_BA_UNIT_SEARCH})
    public String getTaskOf(Valuation valuation) {
        if (valuation.getTransactionId() == null || !isInRole(RolesConstants.APPLICATION_VIEW_APPS)) {
            return null;
        }
        String taskId = scalar("SELECT from_service_id FROM transaction.transaction WHERE id = #{value}", valuation.getTransactionId());
        return workflowEJB.getJobOfTask(taskId, TASK) == null ? null : taskId;
    }

    private Application workableJob(String taskId) {
        Application job = found(workflowEJB.getJobOfTask(taskId, TASK));
        require(workflowEJB.isWorkable(job, taskId), ClientMessage.CHECK_TASK_NOT_WORKABLE);
        return job;
    }

    /** Looked up without making one, so that reading changes nothing. */
    private String transactionOf(String taskId) {
        return scalar("SELECT id FROM transaction.transaction WHERE from_service_id = #{value}", taskId);
    }

    private String scalar(String sql, String value) {
        Map<String, Object> params = new HashMap<>();
        params.put(CommonSqlProvider.PARAM_QUERY, sql);
        params.put("value", value);
        return getRepository().getScalar(String.class, params);
    }

    private List<Valuation> valuations(String column, String value) {
        List<Valuation> found = getRepository().getEntityList(Valuation.class, where(column, value));
        return found == null ? List.of() : found;
    }

    private List<SourceDescribesValuation> links(String valuationId) {
        List<SourceDescribesValuation> found = getRepository().getEntityList(SourceDescribesValuation.class, where("valuation_id", valuationId));
        return found == null ? List.of() : found;
    }

    private static Map<String, Object> where(String column, String value) {
        Map<String, Object> params = new HashMap<>();
        params.put(CommonSqlProvider.PARAM_WHERE_PART, column + " = #{value}");
        params.put("value", value);
        return params;
    }

    private void delete(AbstractVersionedEntity record) {
        record.setEntityAction(EntityAction.DELETE);
        getRepository().saveEntity(record);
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
