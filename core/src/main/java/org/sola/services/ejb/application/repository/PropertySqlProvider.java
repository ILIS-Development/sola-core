package org.sola.services.ejb.application.repository;

/** Finds who has rights in a property, and in which properties a person has rights. What the user is not cleared to see is left out or has no name. */
public final class PropertySqlProvider {

    public static final String PROPERTY_ID = "propertyId";
    public static final String PARTY_ID = "partyId";
    public static final String TASK_ID = "taskId";
    public static final String JOB_ID = "jobId";
    public static final String OBJECTION_ID = "objectionId";
    public static final String USERNAME = "username";
    public static final String LANGUAGE = "language";
    public static final String TEXT = "text";
    /** The most a list gives. */
    public static final int LIMIT = 100;

    private static String cleared(String column) {
        return "system.has_security_clearance(#{username}, " + column + ")";
    }

    private static String cleared(String alias, boolean alsoRedacted) {
        return cleared(alias + ".classification_code") + (alsoRedacted ? " AND " + cleared(alias + ".redact_code") : "");
    }

    /** There is an index on this expression: db/07-objection-property.sql. */
    private static String fullName(String alias) {
        return "lower(regexp_replace(btrim(coalesce(" + alias + ".name, '') || ' ' || coalesce(" + alias + ".last_name, '')), '\\s+', ' ', 'g'))";
    }

    private static final String COLUMNS = "pfr.rrr_id || p.id AS id, r.ba_unit_id, concat_ws(' ', b.name_firstpart, b.name_lastpart) AS property, "
            + "get_translation(t.display_value, #{language}) AS right_name, s.nominator || '/' || s.denominator AS share";

    /** The rights in force; on a property that is not current yet, those that will be. */
    private static final String RIGHTS = " FROM administrative.ba_unit b JOIN administrative.rrr r ON r.ba_unit_id = b.id AND r.status_code = b.status_code "
            + "JOIN administrative.rrr_type t ON t.code = r.type_code JOIN administrative.party_for_rrr pfr ON pfr.rrr_id = r.id "
            + "LEFT JOIN administrative.rrr_share s ON s.rrr_id = pfr.rrr_id AND s.id = pfr.share_id JOIN party.party p ON p.id = pfr.party_id ";

    private static final String VISIBLE = cleared("b", true) + " AND " + cleared("r", true) + " AND " + cleared("p", false);

    public static final String SELECT_HOLDERS = "SELECT " + COLUMNS + ", CASE WHEN " + cleared("p.redact_code") + " THEN p.id END AS party_id, "
            + "CASE WHEN " + cleared("p.redact_code") + " THEN concat_ws(' ', p.name, p.last_name) END AS person" + RIGHTS
            + "WHERE b.id = #{propertyId} AND " + VISIBLE + " ORDER BY r.is_primary DESC, 4, person NULLS LAST, 1 LIMIT " + (LIMIT + 1);

    /** Rights recorded under the same person record first, then those of others with the same name. */
    public static final String SELECT_HOLDINGS = "WITH who AS (SELECT p.id, " + fullName("p") + " AS full_name FROM party.party p WHERE p.id = #{partyId} AND "
            + cleared("p", true) + "), same AS (SELECT id FROM who UNION SELECT p.id FROM who JOIN party.party p ON " + fullName("p") + " = who.full_name AND who.full_name <> '') "
            + "SELECT " + COLUMNS + ", p.id AS party_id, concat_ws(' ', p.name, p.last_name) AS person, a.description AS address, p.id = #{partyId} AS same_record, "
            + "o.id AS objection_id, o.nr AS objection_nr" + RIGHTS + "JOIN same ON same.id = p.id LEFT JOIN address.address a ON a.id = p.address_id "
            + "LEFT JOIN LATERAL (SELECT o.id, o.nr FROM application.objection o JOIN application.objection_property op ON op.objection_id = o.id "
            + "WHERE o.service_id = #{taskId} AND op.ba_unit_id = b.id AND " + cleared("o", true) + " ORDER BY o.lodged_date LIMIT 1) o ON true "
            + "WHERE b.status_code <> 'historic' AND " + VISIBLE + " AND " + cleared("p.redact_code") + " ORDER BY same_record DESC, property, 1 LIMIT " + (LIMIT + 1);

    private static final String OWNERS = "FROM administrative.rrr r JOIN administrative.party_for_rrr pfr ON pfr.rrr_id = r.id JOIN party.party p ON p.id = pfr.party_id "
            + "WHERE r.ba_unit_id = b.id AND r.status_code = b.status_code AND r.is_primary AND " + cleared("r", true) + " AND " + cleared("p", true);

    /** By part of the reference, or of the name of an owner the user may see. */
    public static final String SEARCH = "SELECT b.id, b.id AS ba_unit_id, concat_ws(' ', b.name_firstpart, b.name_lastpart) AS property, "
            + "(SELECT min(concat_ws(' ', p.name, p.last_name)) " + OWNERS + ") AS person, "
            + "greatest((SELECT count(DISTINCT p.id) " + OWNERS + ") - 1, 0)::int AS others FROM administrative.ba_unit b "
            + "WHERE b.status_code <> 'historic' AND " + cleared("b", true)
            + " AND (position(lower(#{text}) IN lower(concat_ws(' ', b.name_firstpart, b.name_lastpart))) > 0 "
            + "OR EXISTS (SELECT 1 " + OWNERS + " AND position(lower(#{text}) IN lower(concat_ws(' ', p.name, p.last_name))) > 0)) "
            + "ORDER BY lower(concat_ws(' ', b.name_firstpart, b.name_lastpart)) <> lower(#{text}), property, b.id LIMIT " + (LIMIT + 1);

    public static final String COUNT_VISIBLE = "SELECT count(*)::int FROM administrative.ba_unit b WHERE b.id = #{propertyId} AND " + cleared("b", true);

    /** The property record of each line on a job. Lines typed in by hand have no link to it, so those are matched by their reference. */
    public static final String SELECT_JOB_LINES = "SELECT DISTINCT ON (line.id) line.id, b.id AS ba_unit_id FROM ("
            + "SELECT ap.id, ap.ba_unit_id FROM application.application_property ap WHERE ap.application_id = #{jobId} AND ap.ba_unit_id IS NOT NULL "
            + "UNION ALL SELECT ap.id, x.id FROM application.application_property ap JOIN administrative.ba_unit x ON x.name_firstpart = ap.name_firstpart AND x.name_lastpart = ap.name_lastpart "
            + "WHERE ap.application_id = #{jobId} AND ap.ba_unit_id IS NULL AND x.status_code <> 'historic') line JOIN administrative.ba_unit b ON b.id = line.ba_unit_id "
            + "WHERE " + cleared("b", true) + " ORDER BY line.id, b.status_code <> 'current', b.id";

    public static final String SELECT_OTHER_OBJECTIONS = "SELECT coalesce(o.nr, '') FROM application.objection o JOIN application.objection_property op ON op.objection_id = o.id "
            + "WHERE o.service_id = #{taskId} AND op.ba_unit_id = #{propertyId} AND o.id <> #{objectionId} AND " + cleared("o", true) + " ORDER BY o.lodged_date";

    private PropertySqlProvider() {
    }
}
