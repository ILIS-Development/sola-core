-- Email templates, and asking for information or corrections: on a job, which is then on hold, or on an objection. With a reply-by date, after which it can lapse.
-- Run as the database owner, once, after 05-email.sql.
\set ON_ERROR_STOP on
BEGIN;

CREATE TABLE application.email_template (
    code          varchar(20) PRIMARY KEY,
    display_value varchar(250) NOT NULL UNIQUE,
    description   text,
    status        character(1) NOT NULL DEFAULT 'c' CHECK (status IN ('c', 'x')),
    use_code      varchar(20) NOT NULL CHECK (use_code IN ('NOTICE', 'OBJECTION', 'JOB')),
    subject       varchar(250) NOT NULL,
    body          text NOT NULL
);
COMMENT ON TABLE application.email_template IS 'Standard texts for emails, chosen and changed by the user before sending. Fields such as #{name} are filled in.';
COMMENT ON COLUMN application.email_template.use_code IS 'Where it is offered: NOTICE (people to notify), OBJECTION (asking an objector) or JOB (asking the contact of a job).';
INSERT INTO application.email_template (code, display_value, description, use_code, subject, body) VALUES
    ('notice', 'Notice with a closing date', 'For people to notify, when the job has an objection period.', 'NOTICE', 'Notice: job #{job}',
     E'Dear #{name},\n\nThis is a notice about job #{job}. Objections can be lodged up to and including #{closingDate}.\n\nRegards,\n#{office}'),
    ('objectionInfo', 'More information on an objection', 'For asking an objector.', 'OBJECTION', 'Your objection (#{objection}): information needed',
     E'Dear #{name},\n\nTo decide on your objection (#{objection}), job #{job}, we need the following from you:\n\n#{request}\n\nPlease reply by #{replyBy}. If we have not heard from you by then, your objection may lapse.\n\nRegards,\n#{office}'),
    ('jobInfo', 'More information on an application', 'For asking the contact of a job.', 'JOB', 'Job #{job}: information needed',
     E'Dear #{name},\n\nTo go on with job #{job} we need the following from you:\n\n#{request}\n\nThe job is on hold until then. Please reply by #{replyBy}. If we have not heard from you by then, it may lapse.\n\nRegards,\n#{office}'),
    ('jobCorrect', 'Errors in the documents', 'For asking the contact of a job.', 'JOB', 'Job #{job}: documents to correct',
     E'Dear #{name},\n\nThe documents for job #{job} cannot be accepted as they are. Please correct the following:\n\n#{request}\n\nThe job is on hold until then. Please send the corrected documents by #{replyBy}. If we have not received them by then, the job may lapse.\n\nRegards,\n#{office}');

CREATE TABLE application.info_request_type (
    code          varchar(20) PRIMARY KEY,
    display_value varchar(250) NOT NULL UNIQUE,
    description   text,
    status        character(1) NOT NULL DEFAULT 'c' CHECK (status IN ('c', 'x')),
    period_length integer CHECK (period_length BETWEEN 1 AND 3650),
    length_unit   varchar(10) NOT NULL DEFAULT 'day' CHECK (length_unit IN ('day', 'month'))
);
COMMENT ON TABLE application.info_request_type IS 'Code list of the kinds of request, each with the usual time to reply. The lengths are left empty on purpose: they depend on the law of each country.';
INSERT INTO application.info_request_type (code, display_value, description) VALUES
    ('information', 'More information', 'Extra information or clarification is needed.'),
    ('correction', 'Correction of documents', 'Documents that were submitted have errors, or are incomplete.');

CREATE TABLE application.info_request (
    id              varchar(40) PRIMARY KEY,
    application_id  varchar(40) NOT NULL REFERENCES application.application (id) ON UPDATE CASCADE ON DELETE CASCADE,
    objection_id    varchar(40) REFERENCES application.objection (id) ON UPDATE CASCADE ON DELETE CASCADE,
    party_id        varchar(40) NOT NULL REFERENCES party.party (id) ON UPDATE CASCADE,
    type_code       varchar(20) NOT NULL REFERENCES application.info_request_type (code) ON UPDATE CASCADE,
    method_code     varchar(20) NOT NULL REFERENCES application.notify_method (code) ON UPDATE CASCADE,
    asked_date      timestamp NOT NULL,
    address_used    varchar(255),
    request         text NOT NULL,
    reply_by        timestamp NOT NULL,
    status_code     varchar(20) NOT NULL DEFAULT 'waiting' CHECK (status_code IN ('waiting', 'answered', 'lapsed', 'cancelled')),
    closed_date     timestamp,
    reply           text,
    message         text,
    email_id        varchar(40) UNIQUE,
    email_result    varchar(20) CHECK (email_result IN ('waiting', 'sent', 'notSent')),
    email_error     text,
    previous_status varchar(20),
    rowidentifier   varchar(40) NOT NULL DEFAULT uuid_generate_v1(),
    rowversion      integer NOT NULL DEFAULT 0,
    change_action   character(1) NOT NULL DEFAULT 'i',
    change_user     varchar(50),
    change_time     timestamp NOT NULL DEFAULT now()
);
COMMENT ON TABLE application.info_request IS 'Each request for information or corrections, to one person. Without an objection it is about the job itself, which SOLA puts on hold (requisition).';
COMMENT ON COLUMN application.info_request.reply_by IS 'The last day to reply. After it, a user can let the job or objection lapse, if the business rules allow.';
COMMENT ON COLUMN application.info_request.message IS 'The email as it was sent, if the system sent it.';
COMMENT ON COLUMN application.info_request.email_id IS 'The email sent by the system. It is in system.email only until it is sent or given up, so this is not a foreign key.';
COMMENT ON COLUMN application.info_request.previous_status IS 'The status the objection goes back to once the reply is in.';
CREATE INDEX info_request_index_on_application_id ON application.info_request (application_id);
CREATE INDEX info_request_index_on_objection_id ON application.info_request (objection_id);
CREATE INDEX info_request_index_on_reply_by ON application.info_request (reply_by) WHERE status_code = 'waiting';
CREATE INDEX info_request_index_on_rowidentifier ON application.info_request (rowidentifier);
CREATE TABLE application.info_request_historic (LIKE application.info_request, change_time_valid_until timestamp NOT NULL DEFAULT now());
CREATE INDEX info_request_historic_index_on_rowidentifier ON application.info_request_historic (rowidentifier);
CREATE TRIGGER __track_changes BEFORE INSERT OR UPDATE ON application.info_request FOR EACH ROW EXECUTE FUNCTION f_for_trg_track_changes();
CREATE TRIGGER __track_history AFTER UPDATE OR DELETE ON application.info_request FOR EACH ROW EXECUTE FUNCTION f_for_trg_track_history();

INSERT INTO application.objection_status (code, display_value, status, description) VALUES
    ('infoRequested', 'Waiting for information', 'c', 'Someone was asked for information and has still to reply. Set by the system.'),
    ('lapsed', 'Lapsed', 'c', 'No reply came in time. Set by the system when a user lets the objection lapse.');

-- A lapsed objection is settled
UPDATE system.br_definition SET body = replace(body, '''resolved'', ''closed''', '''resolved'', ''closed'', ''lapsed''') WHERE br_id = 'objections-all-settled';
UPDATE system.br SET description = 'Checks that every objection of the task is withdrawn, resolved, closed or lapsed.' WHERE id = 'objections-all-settled';

-- When a job or objection may lapse. Ordinary SOLA business rules: "critical" stops it, "warning" only says so
INSERT INTO system.br_validation_target_type (code, display_value, status, description) VALUES
    ('info_request', 'Information request', 'c', 'Checked before a job or objection lapses for want of a reply. Parameters: {id}, the id of the request, and {today}, the local date.');
INSERT INTO system.br (id, display_name, technical_type_code, feedback, description) VALUES
    ('info-request-time-is-over', 'info-request-time-is-over', 'sql', 'It cannot lapse yet: the time to reply runs up to and including _$day.', 'Checks that the last day to reply has passed.'),
    ('info-request-was-sent', 'info-request-was-sent', 'sql', 'It cannot lapse: the email asking for the information has not been sent.', 'Checks that an email from the system did go out.');
INSERT INTO system.br_definition (br_id, active_from, active_until, body) VALUES
    ('info-request-time-is-over', '2027-01-01', 'infinity', $br$SELECT reply_by::date < #{today}::date AS vl, to_char(reply_by, 'FMDD Mon YYYY') AS _$day
FROM   application.info_request
WHERE  id = #{id}$br$),
    ('info-request-was-sent', '2027-01-01', 'infinity', $br$SELECT coalesce(email_result, 'sent') = 'sent' AS vl
FROM   application.info_request
WHERE  id = #{id}$br$);
INSERT INTO system.br_validation (br_id, target_code, severity_code, order_of_execution) VALUES
    ('info-request-time-is-over', 'info_request', 'critical', 10),
    ('info-request-was-sent', 'info_request', 'critical', 20);

-- SOLA's code asks for this role, but no SOLA database has it: the desktop let those who may withdraw a job do it
INSERT INTO system.approle (code, display_value, status, description)
    SELECT 'ApplnLapse', 'Appln Action - Lapse', 'c', 'Lets a job lapse when the information asked for did not come in time.' WHERE NOT EXISTS (SELECT 1 FROM system.approle WHERE code = 'ApplnLapse');
INSERT INTO system.approle_appgroup (approle_code, appgroup_id)
    SELECT 'ApplnLapse', appgroup_id FROM system.approle_appgroup g WHERE approle_code = 'ApplnWithdraw'
    AND NOT EXISTS (SELECT 1 FROM system.approle_appgroup x WHERE x.approle_code = 'ApplnLapse' AND x.appgroup_id = g.appgroup_id);

-- Protection of code list entries that rules, deadlines or the system itself depend on, after SOLA's record security: a mark on the entry, and a role to change it.
-- The database refuses a change or deletion by any program that does not say, in the same transaction: SELECT set_config('sola.change_protected', 'yes', true)
CREATE FUNCTION application.keep_protected_code() RETURNS trigger LANGUAGE plpgsql AS $f$
BEGIN
    IF OLD.is_protected AND current_setting('sola.change_protected', true) IS DISTINCT FROM 'yes' THEN
        RAISE EXCEPTION 'The entry "%" of %.% is protected.', OLD.code, TG_TABLE_SCHEMA, TG_TABLE_NAME;
    END IF;
    RETURN CASE TG_OP WHEN 'DELETE' THEN OLD ELSE NEW END;
END $f$;
DO $do$
DECLARE t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['notify_method', 'notify_proof', 'objection_period_type', 'info_request_type', 'email_template', 'objection_status'] LOOP
        EXECUTE format('ALTER TABLE application.%I ADD COLUMN is_protected boolean NOT NULL DEFAULT false', t);
        EXECUTE format('COMMENT ON COLUMN application.%I.is_protected IS %L', t, 'Whether only users with the role ManageProtected can change this entry.');
        EXECUTE format('CREATE TRIGGER keep_protected BEFORE UPDATE OR DELETE ON application.%I FOR EACH ROW EXECUTE FUNCTION application.keep_protected_code()', t);
    END LOOP;
END $do$;
-- Deadlines with legal effect, and the codes the system itself uses
UPDATE application.objection_period_type SET is_protected = true;
UPDATE application.info_request_type SET is_protected = true;
UPDATE application.notify_method SET is_protected = true WHERE code = 'email';
UPDATE application.objection_status SET is_protected = true WHERE code IN ('infoRequested', 'lapsed');
INSERT INTO system.approle (code, display_value, status, description) VALUES
    ('ManageProtected', 'Admin - Protected Reference Data', 'c', 'With the role for reference data: lets a user change code list entries that are protected, and protect others or lift the protection.');
INSERT INTO system.approle_appgroup (approle_code, appgroup_id) SELECT 'ManageProtected', appgroup_id FROM system.approle_appgroup WHERE approle_code = 'ManageSecurity';

GRANT SELECT, INSERT, UPDATE, DELETE ON application.email_template, application.info_request_type, application.info_request, application.info_request_historic TO sola_app;
COMMIT;
