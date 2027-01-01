-- Finding a person's other properties by name, as the same person is often recorded again for each property.
-- Run once, as the database owner, after 06-information-requests.sql.
\set ON_ERROR_STOP on
BEGIN;
-- The same expression as in PropertySqlProvider
CREATE INDEX party_full_name_ind ON party.party (lower(regexp_replace(btrim(coalesce(name, '') || ' ' || coalesce(last_name, '')), '\s+', ' ', 'g')));
COMMIT;
