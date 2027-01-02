-- Letters: the details of the office for the letterhead, and standard texts for letters next to those for emails.
-- Run once, as the database owner, after 08-public-display.sql.
\set ON_ERROR_STOP on
BEGIN;
CREATE TABLE system.office (
    id            varchar(10) PRIMARY KEY DEFAULT 'office' CHECK (id = 'office'),
    name          varchar(100) NOT NULL,
    address       varchar(500),
    phone         varchar(100),
    email         varchar(250),
    logo          bytea,
    rowidentifier varchar(40) NOT NULL DEFAULT uuid_generate_v1(),
    rowversion    integer NOT NULL DEFAULT 0,
    change_action character(1) NOT NULL DEFAULT 'i',
    change_user   varchar(50),
    change_time   timestamp NOT NULL DEFAULT now()
);
COMMENT ON TABLE system.office IS 'The office that uses this system, as it appears at the top of its letters. One row at most.';
COMMENT ON COLUMN system.office.logo IS 'A PNG picture. Without one, letters have the SOLA logo.';
CREATE TABLE system.office_historic (LIKE system.office, change_time_valid_until timestamp NOT NULL DEFAULT now());
CREATE INDEX office_historic_index_on_rowidentifier ON system.office_historic (rowidentifier);
CREATE TRIGGER __track_changes BEFORE INSERT OR UPDATE ON system.office FOR EACH ROW EXECUTE FUNCTION f_for_trg_track_changes();
CREATE TRIGGER __track_history AFTER UPDATE OR DELETE ON system.office FOR EACH ROW EXECUTE FUNCTION f_for_trg_track_history();
GRANT SELECT, INSERT, UPDATE, DELETE ON system.office, system.office_historic TO sola_app;

ALTER TABLE application.email_template DROP CONSTRAINT email_template_use_code_check,
    ADD CONSTRAINT email_template_use_code_check CHECK (use_code IN ('NOTICE', 'OBJECTION', 'JOB', 'LETTER'));
COMMENT ON TABLE application.email_template IS 'Standard texts for emails and letters, chosen and changed by the user before sending. Fields such as #{name} are filled in.';
COMMENT ON COLUMN application.email_template.use_code IS 'Where it is offered: NOTICE (people to notify, by email), LETTER (people to notify, by letter), OBJECTION (asking an objector) or JOB (asking the contact of a job).';
INSERT INTO application.email_template (code, display_value, description, use_code, subject, body) VALUES
    ('noticeLetter', 'Notice with a closing date, as a letter', 'For people to notify, when the job has an objection period.', 'LETTER', 'Notice about your property: #{property}',
     E'Dear #{name},\n\nThis is a notice about the property named above, which is recorded in your name or in which you have an interest. It is part of job #{job}.\n\nIf you do not agree, you can lodge an objection with this office. Objections can be lodged up to and including #{closingDate}. Please say which property the objection is about, and why you object.\n\nYours sincerely,\n\n\n\n#{office}');
COMMIT;
