-- Notices to an office holder: the title of the person to whom an organisation's notices are addressed, such as The Permanent Secretary.
-- Run once, as the database owner, after 09-letters.sql.
\set ON_ERROR_STOP on
BEGIN;
ALTER TABLE party.party ADD COLUMN addressee varchar(100);
ALTER TABLE party.party_historic ADD COLUMN addressee varchar(100);
COMMENT ON COLUMN party.party.addressee IS 'SOLA Extension: For an organisation, the office holder to whom its notices are addressed, such as The Permanent Secretary. A title, not the name of a person.';
ALTER TABLE application.notify ADD COLUMN addressee varchar(100);
ALTER TABLE application.notify_historic ADD COLUMN addressee varchar(100);
COMMENT ON COLUMN application.notify.addressee IS 'The office holder to whom this notice is addressed, if not the one in the record of the organisation.';
-- The greeting is now a field of its own. Without an office holder it is the name, so nothing changes for other people.
UPDATE application.email_template SET body = replace(body, 'Dear #{name}', 'Dear #{addressee}') WHERE body LIKE '%Dear #{name}%';
COMMIT;
