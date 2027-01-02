-- People to notify: the agency that holds state land is its State Landholder, as in SOLA's own rights, not its owner.
-- Run once, as the database owner, after 10-addressee.sql.
\set ON_ERROR_STOP on
BEGIN;
-- The same name, with its translations, as that of the right on the property
INSERT INTO application.notify_relationship_type (code, display_value, description, status)
    SELECT 'stateLandholder', coalesce((SELECT display_value FROM administrative.rrr_type WHERE code = 'stateOwnership'), 'State Landholder'),
        'Party to notify is the state agency or other state organisation that is responsible for managing and using state land affected by the job.', 'c';
-- People already listed as owner: those who hold state land as such, and those listed for nothing but state land
UPDATE application.notify n SET relationship_type_code = 'stateLandholder' WHERE relationship_type_code = 'owner'
    AND (EXISTS (SELECT 1 FROM application.notify_property x JOIN administrative.rrr r ON r.ba_unit_id = x.ba_unit_id AND r.type_code = 'stateOwnership'
            JOIN administrative.party_for_rrr p ON p.rrr_id = r.id AND p.party_id = n.party_id WHERE x.notify_id = n.id)
        OR (SELECT bool_and(b.type_code = 'stateLand') FROM application.notify_property x JOIN administrative.ba_unit b ON b.id = x.ba_unit_id WHERE x.notify_id = n.id));
COMMIT;
