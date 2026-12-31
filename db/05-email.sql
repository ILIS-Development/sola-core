-- Sending notices by email through SOLA's own queue (system.email), and a warning when the objections task is completed with objections unsettled.
-- Run as the database owner, once, after 04-serving-notices.sql.
\set ON_ERROR_STOP on
BEGIN;

ALTER TABLE application.notify_attempt ADD COLUMN email_id varchar(40);
ALTER TABLE application.notify_attempt_historic ADD COLUMN email_id varchar(40);
COMMENT ON COLUMN application.notify_attempt.email_id IS 'The email sent by the system for this attempt. It is in system.email only until it is sent or given up, so this is not a foreign key.';
CREATE UNIQUE INDEX notify_attempt_index_on_email_id ON application.notify_attempt (email_id);
ALTER TABLE application.notify_attempt DROP CONSTRAINT notify_attempt_result_code_check;
ALTER TABLE application.notify_attempt ADD CONSTRAINT notify_attempt_result_code_check
    CHECK (result_code IN ('waiting', 'sent', 'notSent', 'served', 'returned', 'refused', 'notFound'));
COMMENT ON COLUMN application.notify_attempt.result_code IS 'waiting (an email the system has still to send), sent (result not known yet), notSent, served, returned, refused or notFound. Whether a refused notice counts as served is for the law of each country.';

ALTER TABLE system.email ALTER COLUMN body TYPE text;
CREATE INDEX email_index_on_time_to_send ON system.email (time_to_send);
GRANT SELECT, INSERT, UPDATE, DELETE ON system.email TO sola_app;

-- An ordinary SOLA business rule: severity "warning" lets the task be completed, "critical" would stop it
INSERT INTO system.br (id, display_name, technical_type_code, feedback, description) VALUES
    ('objections-all-settled', 'objections-all-settled', 'sql', 'Objections that are not settled yet: _$unsettled of _$total.',
     'Checks that every objection of the task is withdrawn, resolved or closed.');
INSERT INTO system.br_definition (br_id, active_from, active_until, body) VALUES
    ('objections-all-settled', '2027-01-01', 'infinity', $br$SELECT count(*) FILTER (WHERE status_code NOT IN ('withdrawn', 'resolved', 'closed')) = 0 AS vl,
       count(*) FILTER (WHERE status_code NOT IN ('withdrawn', 'resolved', 'closed')) AS _$unsettled, count(*) AS _$total
FROM   application.objection
WHERE  service_id = #{id}$br$);
INSERT INTO system.br_validation (br_id, target_code, target_service_moment, target_request_type_code, severity_code, order_of_execution)
    SELECT 'objections-all-settled', 'service', 'complete', code, 'warning', 10 FROM application.request_type WHERE code = 'slObjection';
COMMIT;
