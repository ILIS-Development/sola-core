package org.sola.services.ejb.application.repository;

import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** Finds the properties of a job and the people with rights over them. */
public final class WorkflowSqlProvider {

    public static final String JOB_ID = "jobId";
    public static final String TASK_ID = "taskId";
    public static final String USERNAME = "username";
    public static final String STATE_LAND = "stateLand";

    /**
     * The properties a user listed on the job, whatever their type, and those the job's tasks changed: state land for State Land, other property for
     * Registry, as in SOLA. A listed property is known by its link or, as the desktop's "verify" did, by its name.
     */
    private static final String PROPERTIES = """
            WITH trans AS (
                SELECT t.id FROM transaction.transaction t JOIN application.service s ON s.id = t.from_service_id WHERE s.application_id = #{jobId}
            ), changed AS (
                SELECT id FROM administrative.ba_unit WHERE transaction_id IN (SELECT id FROM trans)
                UNION SELECT ba_unit_id FROM administrative.ba_unit_target WHERE transaction_id IN (SELECT id FROM trans)
                UNION SELECT ba_unit_id FROM administrative.rrr WHERE transaction_id IN (SELECT id FROM trans)
                UNION SELECT ba_unit_id FROM administrative.notation WHERE transaction_id IN (SELECT id FROM trans)
            ), listed AS (
                SELECT ba_unit_id AS id FROM application.application_property WHERE application_id = #{jobId} AND ba_unit_id IS NOT NULL
                UNION SELECT b.id FROM application.application_property ap
                    JOIN administrative.ba_unit b ON b.name_firstpart = ap.name_firstpart AND b.name_lastpart = ap.name_lastpart
                    WHERE ap.application_id = #{jobId} AND ap.ba_unit_id IS NULL AND b.status_code <> 'historic'
            ), property AS (
                SELECT b.id, b.status_code FROM administrative.ba_unit b
                WHERE (b.id IN (SELECT id FROM listed) OR b.id IN (SELECT id FROM changed) AND (b.type_code = 'stateLand') = #{stateLand})
                AND system.has_security_clearance(#{username}, b.classification_code)
            )
            """;

    public static final String SELECT_PROPERTY_IDS = PROPERTIES + "SELECT id FROM property";

    /**
     * Pending property has no current rights of its own yet, so the people come from its underlying titles. Someone on the list already, or taken off it
     * by a user, is not added. Each person is added once, with their strongest relationship and all their properties.
     * The agency that holds state land is its State Landholder; other land has an owner.
     */
    public static final String INSERT_PEOPLE = PROPERTIES + """
            , source AS (
                SELECT id FROM property WHERE status_code = 'current'
                UNION SELECT q.from_ba_unit_id FROM property p JOIN administrative.required_relationship_baunit q
                    ON q.to_ba_unit_id = p.id AND q.relation_code = 'underlyingTitle' WHERE p.status_code <> 'current'
            ), person AS (
                SELECT pfr.party_id, b.id AS ba_unit_id, CASE WHEN r.type_code = 'stateOwnership' THEN 1 WHEN r.is_primary THEN 2 WHEN r.type_code = 'occupation' THEN 3 ELSE 4 END AS strength
                FROM source JOIN administrative.ba_unit b ON b.id = source.id
                JOIN administrative.rrr r ON r.ba_unit_id = b.id AND r.status_code = b.status_code
                JOIN administrative.party_for_rrr pfr ON pfr.rrr_id = r.id
                WHERE NOT EXISTS (SELECT 1 FROM application.notify n WHERE n.service_id = #{taskId} AND n.party_id = pfr.party_id)
                AND NOT EXISTS (SELECT 1 FROM application.notify_historic h
                    WHERE h.service_id = #{taskId} AND h.party_id = pfr.party_id AND h.change_action = 'd')
            ), added AS (
                INSERT INTO application.notify (id, service_id, party_id, relationship_type_code, change_user)
                SELECT uuid_generate_v1()::text, #{taskId}, party_id, CASE min(strength) WHEN 1 THEN 'stateLandholder' WHEN 2 THEN 'owner' WHEN 3 THEN 'occupier' ELSE 'rightHolder' END,
                    #{username} FROM person GROUP BY party_id
                RETURNING id, party_id
            )
            INSERT INTO application.notify_property (notify_id, ba_unit_id, change_user)
            SELECT DISTINCT added.id, person.ba_unit_id, #{username} FROM added JOIN person ON person.party_id = added.party_id
            """;

    public static final String COUNT_PEOPLE = "SELECT count(*)::int FROM application.notify WHERE service_id = #{taskId}";

    public static final String NAME = "name";

    /** The task's people the user may see, by name if one is given. A protected person cannot be found by name. */
    public static final String WHERE_PEOPLE = "service_id = #{taskId} AND system.has_security_clearance(#{username}, classification_code) "
            + "AND (#{name} = '' OR EXISTS (SELECT 1 FROM party.party p WHERE p.id = party_id "
            + "AND system.has_security_clearance(#{username}, p.classification_code) AND system.has_security_clearance(#{username}, p.redact_code) "
            + "AND position(lower(#{name}) IN lower(concat_ws(' ', p.name, p.last_name))) > 0))";

    /** By name, with protected people first, so that their place in the list says nothing about their name. */
    public static final String ORDER_PEOPLE = "(SELECT CASE WHEN p.classification_code IS NULL AND p.redact_code IS NULL "
            + "THEN lower(concat_ws(' ', p.name, p.last_name)) ELSE '' END FROM party.party p WHERE p.id = party_id), id";

    public static final String PERSON = "person";

    private static final String VISIBLE = "n.service_id = #{taskId} AND system.has_security_clearance(#{username}, n.classification_code)";

    /** The attempts for this many people of the task, given as person0, person1 and so on. */
    public static String whereAttempts(int people) {
        return "notify_id IN (SELECT n.id FROM application.notify n WHERE " + VISIBLE + " AND n.id IN ("
                + IntStream.range(0, people).mapToObj(i -> "#{" + PERSON + i + "}").collect(Collectors.joining(", ")) + "))";
    }

    public static final String COUNT_SERVED = "SELECT count(*)::int FROM application.notify n WHERE " + VISIBLE
            + " AND EXISTS (SELECT 1 FROM application.notify_attempt a WHERE a.notify_id = n.id AND a.result_code = 'served')";

    /** The task's people whose details this user may not see. */
    public static final String SELECT_PROTECTED_PEOPLE = "SELECT n.id FROM application.notify n JOIN party.party p ON p.id = n.party_id "
            + "WHERE n.service_id = #{taskId} AND NOT (system.has_security_clearance(#{username}, p.classification_code) "
            + "AND system.has_security_clearance(#{username}, p.redact_code))";

    private WorkflowSqlProvider() {
    }
}
