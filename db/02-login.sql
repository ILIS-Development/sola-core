-- Stores passwords salted and slow to crack, in place of SOLA's unsalted SHA-256.
-- Each user's password is upgraded the first time they log in, so nobody has to reset. Run as the database owner, once.
\set ON_ERROR_STOP on
BEGIN;

CREATE TABLE system.appuser_password (
    appuser_id    varchar(40) PRIMARY KEY REFERENCES system.appuser (id) ON UPDATE CASCADE ON DELETE CASCADE,
    password_hash varchar(255) NOT NULL,
    changed_at    timestamp NOT NULL,
    changed_by    varchar(50)
);
COMMENT ON TABLE system.appuser_password IS 'Salted password hashes. A user with no row here still has an old hash in appuser.passwd, replaced at their next login.';

-- As before, except that the date of the last change comes from the new table once a user has a row there.
CREATE OR REPLACE VIEW system.user_pword_expiry AS
 WITH pw_change_all AS (
         SELECT u.username, u.change_time, u.change_user, u.rowversion
           FROM system.appuser u
          WHERE NOT EXISTS (SELECT uh2.id FROM system.appuser_historic uh2
                  WHERE uh2.username = u.username AND uh2.rowversion = u.rowversion - 1 AND uh2.passwd = u.passwd)
        UNION
         SELECT uh.username, uh.change_time, uh.change_user, uh.rowversion
           FROM system.appuser_historic uh
          WHERE NOT EXISTS (SELECT uh2.id FROM system.appuser_historic uh2
                  WHERE uh2.username = uh.username AND uh2.rowversion = uh.rowversion - 1 AND uh2.passwd = uh.passwd)
        ), pw_change AS (
         SELECT pall.username AS uname,
            COALESCE(np.changed_at, pall.change_time) AS last_pword_change,
            CASE WHEN np.appuser_id IS NULL THEN pall.change_user ELSE np.changed_by END AS pword_change_user
           FROM pw_change_all pall
             LEFT JOIN system.appuser au ON au.username = pall.username
             LEFT JOIN system.appuser_password np ON np.appuser_id = au.id
          WHERE pall.rowversion = (SELECT max(p2.rowversion) FROM pw_change_all p2 WHERE p2.username = pall.username)
        )
 SELECT p.uname, p.last_pword_change, p.pword_change_user,
        EXISTS (SELECT 1 FROM system.user_roles r
                 WHERE r.username = p.uname AND r.rolename IN ('ManageSecurity', 'NoPasswordExpiry')) AS no_pword_expiry,
        CASE WHEN s.vl IS NULL THEN NULL::integer
             ELSE p.last_pword_change::date - now()::date + s.vl::integer END AS pword_expiry_days
   FROM pw_change p
     LEFT JOIN system.setting s ON s.name = 'pword-expiry-days' AND s.active;

-- Stores a new hash and wipes the old one, including the copies in the history.
-- _legacy_hash given: an upgrade at login. It keeps the date of the last change, so expiry is not reset, and does nothing
-- if the password was changed in the meantime. _legacy_hash null: a real password change.
CREATE FUNCTION system.store_password(_username varchar, _password_hash varchar, _change_user varchar, _legacy_hash varchar DEFAULT NULL)
RETURNS boolean LANGUAGE plpgsql AS $$
DECLARE
    _id varchar;
    _changed timestamp := now();
    _changed_by varchar := _change_user;
BEGIN
    SELECT id INTO _id FROM system.appuser
     WHERE username = _username AND (_legacy_hash IS NULL OR passwd = _legacy_hash) FOR UPDATE;
    IF _id IS NULL THEN
        RETURN false;
    END IF;
    IF _legacy_hash IS NOT NULL THEN
        SELECT last_pword_change, pword_change_user INTO _changed, _changed_by FROM system.user_pword_expiry WHERE uname = _username;
        _changed := COALESCE(_changed, now());
    END IF;
    INSERT INTO system.appuser_password VALUES (_id, _password_hash, _changed, _changed_by)
    ON CONFLICT (appuser_id) DO UPDATE
       SET password_hash = EXCLUDED.password_hash, changed_at = EXCLUDED.changed_at, changed_by = EXCLUDED.changed_by;
    UPDATE system.appuser SET passwd = '*', change_user = _change_user WHERE id = _id AND passwd <> '*';
    UPDATE system.appuser_historic SET passwd = '*' WHERE id = _id AND passwd <> '*';
    RETURN true;
END;
$$;
COMMENT ON FUNCTION system.store_password IS 'Stores a salted password hash and wipes the old unsalted one, including from the history.';

DROP FUNCTION system.setpassword(varchar, varchar, varchar);
GRANT SELECT, INSERT, UPDATE, DELETE ON system.appuser_password TO sola_app;
COMMIT;
