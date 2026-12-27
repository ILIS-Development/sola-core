-- Limits repeated login attempts: after 5 wrong passwords in 15 minutes, that user name has to wait. Run as the database owner, once, after 02-login.sql.
-- Kept in the database so that a restart, or a second server, does not reset the count. Unknown user names are counted too, so the answer never shows
-- whether a user exists.
\set ON_ERROR_STOP on
BEGIN;
CREATE TABLE system.login_attempt (
    username     varchar(40) NOT NULL,
    attempted_at timestamp NOT NULL DEFAULT now()
);
CREATE INDEX login_attempt_username ON system.login_attempt (username, attempted_at);
COMMENT ON TABLE system.login_attempt IS 'Recent login attempts, removed at a successful login or after 15 minutes.';

-- Records the attempt before the password is checked, so that many attempts sent at once are counted too.
CREATE FUNCTION system.start_login(_username varchar) RETURNS boolean LANGUAGE plpgsql AS $$
BEGIN
    DELETE FROM system.login_attempt WHERE attempted_at < now() - interval '15 minutes';
    PERFORM pg_advisory_xact_lock(hashtext('login:' || _username));
    IF (SELECT count(*) FROM system.login_attempt WHERE username = left(_username, 40)) >= 5 THEN
        RETURN false;
    END IF;
    INSERT INTO system.login_attempt (username) VALUES (left(_username, 40));
    RETURN true;
END;
$$;
GRANT SELECT, INSERT, UPDATE, DELETE ON system.login_attempt TO sola_app;
COMMIT;
