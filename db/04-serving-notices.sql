-- Serving notices on people and companies, the objection period of a job, and late objections. Run as the database owner, once, after 01-app-user.sql.
-- The means and proof of service are ordinary SOLA code lists: each implementation chooses its own by switching codes on or off, and can add more.
\set ON_ERROR_STOP on
BEGIN;

CREATE TABLE application.notify_method (
    code          varchar(20) PRIMARY KEY,
    display_value varchar(250) NOT NULL UNIQUE,
    description   text,
    status        character(1) NOT NULL DEFAULT 'c' CHECK (status IN ('c', 'x'))
);
COMMENT ON TABLE application.notify_method IS 'Code list of the means by which a notice can be served on a person or company, on paper or digitally.';
INSERT INTO application.notify_method (code, display_value, description) VALUES
    ('hand', 'By hand', 'Given to the person, or to someone acting for the company.'),
    ('post', 'Post', 'Ordinary post.'),
    ('registeredPost', 'Registered post', 'Post that is recorded or signed for.'),
    ('courier', 'Courier', 'Delivered by a courier.'),
    ('leftAtAddress', 'Left at the address', 'Left at the home, office or other address of the person or company.'),
    ('fixedToProperty', 'Fixed to the property', 'Fixed in a place on the property where it can be seen.'),
    ('fax', 'Fax', 'Sent by fax.'),
    ('phone', 'Phone', 'Told by phone.'),
    ('email', 'Email', 'Sent by email.'),
    ('sms', 'SMS', 'Sent as a text message to a mobile phone.'),
    ('messagingApp', 'Messaging app', 'Sent through a messaging app, such as WhatsApp or Viber.'),
    ('onlinePortal', 'Online portal', 'Made available to the person in an online service.'),
    ('other', 'Other', 'Another means. Describe it in the notes.');

CREATE TABLE application.notify_proof (
    code          varchar(20) PRIMARY KEY,
    display_value varchar(250) NOT NULL UNIQUE,
    description   text,
    status        character(1) NOT NULL DEFAULT 'c' CHECK (status IN ('c', 'x'))
);
COMMENT ON TABLE application.notify_proof IS 'Code list of the kinds of proof that a notice was served.';
INSERT INTO application.notify_proof (code, display_value, description) VALUES
    ('signedReceipt', 'Signed receipt', 'Signed by the person who received the notice.'),
    ('postalReceipt', 'Postal or courier receipt', 'Receipt or tracking record of the postal or courier service.'),
    ('serverStatement', 'Statement of the server', 'Statement by the person who served the notice.'),
    ('photo', 'Photo', 'Photo of the notice where it was left or fixed.'),
    ('deliveryReport', 'Delivery report', 'Email, SMS or fax report that the message was delivered.'),
    ('reply', 'Reply from the person', 'The person or company answered the notice.'),
    ('other', 'Other', 'Other proof. Describe it in the notes.');

CREATE TABLE application.notify_attempt (
    id            varchar(40) PRIMARY KEY,
    notify_id     varchar(40) NOT NULL REFERENCES application.notify (id) ON UPDATE CASCADE ON DELETE CASCADE,
    method_code   varchar(20) NOT NULL REFERENCES application.notify_method (code) ON UPDATE CASCADE,
    served_date   timestamp NOT NULL,
    address_used  varchar(255),
    served_by     varchar(255),
    result_code   varchar(20) NOT NULL DEFAULT 'sent' CHECK (result_code IN ('sent', 'served', 'returned', 'refused', 'notFound')),
    proof_code    varchar(20) REFERENCES application.notify_proof (code) ON UPDATE CASCADE,
    source_id     varchar(40) REFERENCES source.source (id) ON UPDATE CASCADE ON DELETE SET NULL,
    notes         text,
    rowidentifier varchar(40) NOT NULL DEFAULT uuid_generate_v1(),
    rowversion    integer NOT NULL DEFAULT 0,
    change_action character(1) NOT NULL DEFAULT 'i',
    change_user   varchar(50),
    change_time   timestamp NOT NULL DEFAULT now()
);
COMMENT ON TABLE application.notify_attempt IS 'Each attempt at serving a notice on a person or company to notify. A second attempt is a new row.';
COMMENT ON COLUMN application.notify_attempt.address_used IS 'The address or number used, kept because the person''s own record can change later.';
COMMENT ON COLUMN application.notify_attempt.served_by IS 'Who served or sent the notice, which need not be a user of the system.';
COMMENT ON COLUMN application.notify_attempt.result_code IS 'sent (result not known yet), served, returned, refused or notFound. Whether a refused notice counts as served is for the law of each country.';
COMMENT ON COLUMN application.notify_attempt.source_id IS 'Document of the job that proves the service, such as a scanned receipt or a photo.';
CREATE INDEX notify_attempt_index_on_notify_id ON application.notify_attempt (notify_id);
CREATE INDEX notify_attempt_index_on_rowidentifier ON application.notify_attempt (rowidentifier);

CREATE TABLE application.objection_period_type (
    code          varchar(20) PRIMARY KEY,
    display_value varchar(250) NOT NULL UNIQUE,
    description   text,
    status        character(1) NOT NULL DEFAULT 'c' CHECK (status IN ('c', 'x')),
    period_length integer CHECK (period_length BETWEEN 1 AND 3650),
    length_unit   varchar(10) NOT NULL DEFAULT 'day' CHECK (length_unit IN ('day', 'month'))
);
COMMENT ON TABLE application.objection_period_type IS 'Code list of the processes that allow objections, each with its usual period. The lengths are left empty on purpose: they depend on the law of each country.';
INSERT INTO application.objection_period_type (code, display_value, description) VALUES
    ('valuationRevision', 'Valuation roll revision', 'Objections to the values in a revised valuation roll.'),
    ('landAcquisition', 'Compulsory acquisition of land', 'Objections or appeals when land is acquired for a public purpose.');

CREATE TABLE application.objection_period (
    application_id varchar(40) PRIMARY KEY REFERENCES application.application (id) ON UPDATE CASCADE ON DELETE CASCADE,
    type_code      varchar(20) REFERENCES application.objection_period_type (code) ON UPDATE CASCADE,
    start_date     timestamp,
    period_length  integer CHECK (period_length BETWEEN 1 AND 3650),
    length_unit    varchar(10) NOT NULL DEFAULT 'day' CHECK (length_unit IN ('day', 'month')),
    closing_date   timestamp NOT NULL,
    rowidentifier  varchar(40) NOT NULL DEFAULT uuid_generate_v1(),
    rowversion     integer NOT NULL DEFAULT 0,
    change_action  character(1) NOT NULL DEFAULT 'i',
    change_user    varchar(50),
    change_time    timestamp NOT NULL DEFAULT now(),
    CHECK (closing_date >= start_date)
);
COMMENT ON TABLE application.objection_period IS 'The period in which objections can be lodged on a job. The closing date is the last day.';
COMMENT ON COLUMN application.objection_period.period_length IS 'If given, the closing date is the start date plus this many days or months. Copied from the process, so a later change there does not move the dates of jobs.';
CREATE INDEX objection_period_index_on_rowidentifier ON application.objection_period (rowidentifier);

-- History, as SOLA keeps it for its other tables
CREATE TABLE application.notify_attempt_historic (LIKE application.notify_attempt, change_time_valid_until timestamp NOT NULL DEFAULT now());
CREATE TABLE application.objection_period_historic (LIKE application.objection_period, change_time_valid_until timestamp NOT NULL DEFAULT now());
CREATE INDEX notify_attempt_historic_index_on_rowidentifier ON application.notify_attempt_historic (rowidentifier);
CREATE INDEX objection_period_historic_index_on_rowidentifier ON application.objection_period_historic (rowidentifier);
CREATE TRIGGER __track_changes BEFORE INSERT OR UPDATE ON application.notify_attempt FOR EACH ROW EXECUTE FUNCTION f_for_trg_track_changes();
CREATE TRIGGER __track_history AFTER UPDATE OR DELETE ON application.notify_attempt FOR EACH ROW EXECUTE FUNCTION f_for_trg_track_history();
CREATE TRIGGER __track_changes BEFORE INSERT OR UPDATE ON application.objection_period FOR EACH ROW EXECUTE FUNCTION f_for_trg_track_changes();
CREATE TRIGGER __track_history AFTER UPDATE OR DELETE ON application.objection_period FOR EACH ROW EXECUTE FUNCTION f_for_trg_track_history();

ALTER TABLE application.objection
    ADD COLUMN late_decision varchar(20) CHECK (late_decision IN ('accepted', 'declined')),
    ADD COLUMN late_reason text;
ALTER TABLE application.objection_historic ADD COLUMN late_decision varchar(20), ADD COLUMN late_reason text;
COMMENT ON COLUMN application.objection.late_decision IS 'For an objection lodged after the closing date: whether it was accepted or declined all the same.';
COMMENT ON COLUMN application.objection.late_reason IS 'The reason for accepting or declining a late objection.';

GRANT SELECT, INSERT, UPDATE, DELETE ON application.objection_period_type, application.notify_method, application.notify_proof, application.notify_attempt, application.notify_attempt_historic,
    application.objection_period, application.objection_period_historic TO sola_app;
COMMIT;
