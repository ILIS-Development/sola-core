package org.sola.services.ejb.application.businesslogic;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.sola.common.RolesConstants;
import org.sola.common.SOLAException;
import org.sola.common.StringUtility;
import org.sola.common.messaging.ClientMessage;
import org.sola.services.common.ejbs.AbstractEJB;
import org.sola.services.common.repository.CommonSqlProvider;
import org.sola.services.common.repository.entities.AbstractCodeEntity;
import org.sola.services.ejb.application.repository.entities.AbstractPeriodType;
import org.sola.services.ejb.application.repository.entities.AbstractProtectedCode;
import org.sola.services.ejb.application.repository.entities.EmailTemplate;
import org.sola.services.ejb.application.repository.entities.NotifyMethod;
import org.sola.services.ejb.application.repository.entities.ObjectionPeriod;

@Stateless
@EJB(name = "java:app/CodeListEJBLocal", beanInterface = CodeListEJBLocal.class)
public class CodeListEJB extends AbstractEJB implements CodeListEJBLocal {

    /** SOLA keeps the wording in all languages in one text, with this between them. */
    private static final String BETWEEN_LANGUAGES = "::::";

    @Override
    protected void postConstruct() {
        setEntityPackage(NotifyMethod.class.getPackage().getName());
    }

    @Override
    @RolesAllowed(RolesConstants.ADMIN_MANAGE_REFDATA)
    public List<? extends AbstractProtectedCode> getEntries(CodeList list, String languageCode) {
        return getRepository().getCodeList(list.getType(), languageCode);
    }

    @Override
    @RolesAllowed(RolesConstants.ADMIN_MANAGE_REFDATA)
    public void saveEntry(CodeList list, CodeEntry details, String languageCode) {
        boolean isNew = details.isNew();
        String code = details.code();
        String name = details.name();
        require(code != null && code.matches("[A-Za-z0-9]{1,20}"), ClientMessage.CHECK_CODE_FORMAT);
        // The mark between languages would turn one name into several
        require(!StringUtility.isEmpty(name) && !name.contains(BETWEEN_LANGUAGES), ClientMessage.CHECK_CODE_NAME);
        for (AbstractCodeEntity other : getRepository().getCodeList(list.getType(), languageCode)) {
            boolean same = other.getCode().equals(code);
            require(same ? !isNew : !(other.getCode().equalsIgnoreCase(code) || name.trim().equalsIgnoreCase(other.getDisplayValue())), ClientMessage.CHECK_CODE_EXISTS);
        }
        AbstractProtectedCode entry = isNew ? create(list) : getRepository().getCode(list.getType(), code, null);
        if (entry == null) {
            throw new SOLAException(ClientMessage.CHECK_CODE_FORMAT);
        }
        if (entry.isLocked() || details.locked()) {
            require(isInRole(RolesConstants.ADMIN_MANAGE_PROTECTED), ClientMessage.CHECK_CODE_PROTECTED);
            // Without this the database refuses it
            Map<String, Object> allow = new HashMap<>();
            allow.put(CommonSqlProvider.PARAM_QUERY, "SELECT set_config('sola.change_protected', 'yes', true)");
            getRepository().getScalar(String.class, allow);
        }
        entry.setLocked(details.locked());
        int position = languagePosition(languageCode);
        entry.setCode(code);
        entry.setDisplayValue(replace(isNew ? null : allLanguages(list, "display_value", code), position, name.trim()));
        entry.setDescription(replace(isNew ? null : allLanguages(list, "description", code), position, StringUtility.empty(details.description()).trim()));
        entry.setStatus(details.active() ? "c" : "x");
        if (entry instanceof AbstractPeriodType type) {
            Integer length = details.length();
            require(length == null || length >= 1 && length <= 3650, ClientMessage.CHECK_PERIOD_LENGTH);
            type.setPeriodLength(length);
            type.setLengthUnit(ObjectionPeriod.MONTH.equals(details.unit()) ? ObjectionPeriod.MONTH : ObjectionPeriod.DAY);
        }
        if (entry instanceof EmailTemplate template) {
            require(details.use() != null && !StringUtility.isEmpty(details.subject()) && !StringUtility.isEmpty(details.message()), ClientMessage.CHECK_TEMPLATE);
            NoticeText.check(details.subject(), details.use().getFields());
            NoticeText.check(details.message(), details.use().getFields());
            template.setUseCode(details.use().name());
            template.setSubject(details.subject().trim());
            template.setBody(details.message());
        }
        getRepository().saveEntity(entry);
    }

    /** Read directly, because the repository goes on in the last language asked for, and saving that would lose the others. */
    private String allLanguages(CodeList list, String column, String code) {
        Table table = list.getType().getAnnotation(Table.class);
        Map<String, Object> params = new HashMap<>();
        params.put(CommonSqlProvider.PARAM_QUERY, "SELECT " + column + " FROM " + table.schema() + "." + table.name() + " WHERE code = #{code}");
        params.put("code", code);
        return getRepository().getScalar(String.class, params);
    }

    private static AbstractProtectedCode create(CodeList list) {
        try {
            return list.getType().getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private int languagePosition(String languageCode) {
        Map<String, Object> params = new HashMap<>();
        params.put(CommonSqlProvider.PARAM_QUERY, "SELECT item_order FROM system.language WHERE lower(code) = lower(#{language})");
        params.put("language", languageCode);
        return getRepository().getScalar(Integer.class, params) - 1;
    }

    static String replace(String all, int position, String text) {
        List<String> parts = new ArrayList<>(Arrays.asList((all == null ? "" : all).split(BETWEEN_LANGUAGES, -1)));
        while (parts.size() <= position) {
            parts.add("");
        }
        parts.set(position, text);
        return String.join(BETWEEN_LANGUAGES, parts);
    }

    private static void require(boolean ok, String messageCode) {
        if (!ok) {
            throw new SOLAException(messageCode);
        }
    }
}
