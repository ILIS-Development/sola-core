-- Limited database user for the web application: it can read and change records, but not the structure of the database.
-- Run as the database owner, with the password given as a psql variable:  psql -v app_password=... -f 01-app-user.sql
\set ON_ERROR_STOP on
CREATE ROLE sola_app LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD :'app_password';
SELECT format('GRANT USAGE ON SCHEMA %1$I TO sola_app; GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA %1$I TO sola_app; GRANT USAGE, SELECT, UPDATE ON ALL SEQUENCES IN SCHEMA %1$I TO sola_app;', nspname)
FROM pg_namespace WHERE nspname NOT LIKE 'pg\_%' AND nspname <> 'information_schema' \gexec
