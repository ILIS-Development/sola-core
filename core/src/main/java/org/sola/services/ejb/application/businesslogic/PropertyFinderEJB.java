package org.sola.services.ejb.application.businesslogic;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.sola.common.RolesConstants;
import org.sola.services.common.ejbs.AbstractEJB;
import org.sola.services.common.repository.CommonSqlProvider;
import org.sola.services.ejb.application.repository.PropertySqlProvider;
import org.sola.services.ejb.application.repository.entities.Holding;

@Stateless
@EJB(name = "java:app/PropertyFinderEJBLocal", beanInterface = PropertyFinderEJBLocal.class)
@RolesAllowed({RolesConstants.SERVICE_START_OBJECTIONS, RolesConstants.SERVICE_START_NOTIFY, RolesConstants.SERVICE_START_VALUATION,
    RolesConstants.ADMINISTRATIVE_BA_UNIT_SEARCH})
public class PropertyFinderEJB extends AbstractEJB implements PropertyFinderEJBLocal {

    private Map<String, Object> params(String sql) {
        Map<String, Object> params = new HashMap<>();
        params.put(CommonSqlProvider.PARAM_QUERY, sql);
        params.put(PropertySqlProvider.USERNAME, getUserName());
        return params;
    }

    private List<Holding> holdings(Map<String, Object> params) {
        List<Holding> found = getRepository().getEntityList(Holding.class, params);
        return found == null ? List.of() : found;
    }

    @Override
    public List<Holding> getRightHolders(String propertyId, String languageCode) {
        Map<String, Object> params = params(PropertySqlProvider.SELECT_HOLDERS);
        params.put(PropertySqlProvider.PROPERTY_ID, propertyId);
        params.put(PropertySqlProvider.LANGUAGE, languageCode);
        return holdings(params);
    }

    @Override
    public List<Holding> getHoldings(String partyId, String taskId, String languageCode) {
        Map<String, Object> params = params(PropertySqlProvider.SELECT_HOLDINGS);
        params.put(PropertySqlProvider.PARTY_ID, partyId);
        params.put(PropertySqlProvider.TASK_ID, taskId);
        params.put(PropertySqlProvider.LANGUAGE, languageCode);
        return holdings(params);
    }

    @Override
    public List<Holding> search(String text) {
        if (text == null || text.trim().length() < 2) {
            return List.of();
        }
        Map<String, Object> params = params(PropertySqlProvider.SEARCH);
        params.put(PropertySqlProvider.TEXT, text.trim());
        return holdings(params);
    }

    @Override
    public boolean isVisible(String propertyId) {
        Map<String, Object> params = params(PropertySqlProvider.COUNT_VISIBLE);
        params.put(PropertySqlProvider.PROPERTY_ID, propertyId);
        return getRepository().getScalar(Integer.class, params) > 0;
    }

    @Override
    public Map<String, String> getPropertiesOfLines(String jobId) {
        Map<String, Object> params = params(PropertySqlProvider.SELECT_JOB_LINES);
        params.put(PropertySqlProvider.JOB_ID, jobId);
        Map<String, String> properties = new HashMap<>();
        holdings(params).forEach(line -> properties.put(line.getId(), line.getPropertyId()));
        return properties;
    }

    @Override
    public List<String> getOtherObjections(String taskId, String propertyId, String objectionId) {
        Map<String, Object> params = params(PropertySqlProvider.SELECT_OTHER_OBJECTIONS);
        params.put(PropertySqlProvider.TASK_ID, taskId);
        params.put(PropertySqlProvider.PROPERTY_ID, propertyId);
        params.put(PropertySqlProvider.OBJECTION_ID, objectionId);
        List<String> found = getRepository().getScalarList(String.class, params);
        return found == null ? List.of() : found;
    }
}
