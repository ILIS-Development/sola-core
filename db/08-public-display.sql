-- The public display task: where something was displayed, kinds of display edited on screen, and a warning when the task is completed with items unfinished.
-- Run as the database owner, once, after 07-objection-property.sql.
\set ON_ERROR_STOP on
BEGIN;
ALTER TABLE application.public_display_item ADD COLUMN place varchar(255);
ALTER TABLE application.public_display_item_historic ADD COLUMN place varchar(255);
COMMENT ON COLUMN application.public_display_item.place IS 'Where it is displayed: the office, noticeboard, newspaper, gazette, station or web page. One item for each place, as dates and proof can differ.';

INSERT INTO application.public_display_type (code, display_value, description, status)
    SELECT v.* FROM (VALUES ('noticeboard', 'Noticeboard or poster', 'Notice or poster at an office, on a noticeboard or in another public place.', 'c'),
        ('radio', 'Radio', 'Notice read out on the radio.', 'c')) v (code, display_value, description, status)
    WHERE NOT EXISTS (SELECT 1 FROM application.public_display_type t WHERE t.code = v.code);

-- Edited with the other code lists, so it can have protected entries too
ALTER TABLE application.public_display_type ADD COLUMN is_protected boolean NOT NULL DEFAULT false;
COMMENT ON COLUMN application.public_display_type.is_protected IS 'Whether only users with the role ManageProtected can change this entry.';
CREATE TRIGGER keep_protected BEFORE UPDATE OR DELETE ON application.public_display_type FOR EACH ROW EXECUTE FUNCTION application.keep_protected_code();

-- A typing slip in the demo data, shown on screen
UPDATE application.request_type SET display_value = replace(display_value, 'Mangage', 'Manage') WHERE code = 'publicDisplay' AND display_value LIKE 'Mangage%';

-- An ordinary SOLA business rule: severity "warning" lets the task be completed, "critical" would stop it. The same test as PublicDisplayItem.getStanding
INSERT INTO system.br (id, display_name, technical_type_code, feedback, description) VALUES
    ('display-all-finished', 'display-all-finished', 'sql', 'Display items that are not finished yet: _$unfinished of _$total.',
     'Checks that the display of every item of the task has ended, or that the item is withdrawn.');
INSERT INTO system.br_definition (br_id, active_from, active_until, body) VALUES
    ('display-all-finished', '2027-01-01', 'infinity', $br$SELECT count(*) FILTER (WHERE NOT finished) = 0 AS vl, count(*) FILTER (WHERE NOT finished) AS _$unfinished, count(*) AS _$total
FROM (SELECT status_code = 'withdrawn' OR status_code = 'ready' AND coalesce(display_to::date < (now() AT TIME ZONE
             coalesce((SELECT vl FROM system.setting WHERE name = 'time-zone' AND active), current_setting('TimeZone')))::date, false) AS finished
      FROM   application.public_display_item
      WHERE  service_id = #{id}) item$br$);
INSERT INTO system.br_validation (br_id, target_code, target_service_moment, target_request_type_code, severity_code, order_of_execution)
    SELECT 'display-all-finished', 'service', 'complete', code, 'warning', 10 FROM application.request_type WHERE code = 'publicDisplay';
COMMIT;
