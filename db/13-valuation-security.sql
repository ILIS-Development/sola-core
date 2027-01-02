-- Who may see a valuation: a record of every change of its level, with the reason. The levels themselves are in SOLA's own columns.
-- Run as the database owner, once, after 12-valuations.sql.
\set ON_ERROR_STOP on
BEGIN;
CREATE TABLE administrative.valuation_level_change (
    id                 varchar(40) NOT NULL PRIMARY KEY,
    valuation_id       varchar(40) NOT NULL,
    from_code          varchar(20),
    from_redact_code   varchar(20),
    to_code            varchar(20),
    reason             varchar(500) NOT NULL,
    documents_changed  integer NOT NULL DEFAULT 0,
    documents_kept     integer NOT NULL DEFAULT 0,
    rowidentifier      varchar(40) NOT NULL DEFAULT uuid_generate_v1(),
    rowversion         integer NOT NULL DEFAULT 0,
    change_action      character(1) NOT NULL DEFAULT 'i',
    change_user        varchar(50),
    change_time        timestamp NOT NULL DEFAULT now()
);
COMMENT ON TABLE administrative.valuation_level_change IS 'Each change of who may see a valuation, its amount and its documents: who, when and why.';
COMMENT ON COLUMN administrative.valuation_level_change.valuation_id IS 'Not a foreign key, so that the record stays if the valuation is deleted.';
COMMENT ON COLUMN administrative.valuation_level_change.from_redact_code IS 'The level for the amount before the change. Empty means Confidential, the least SOLA asks for an amount.';
COMMENT ON COLUMN administrative.valuation_level_change.to_code IS 'The new level, also for the amount. Empty means everyone who can see the job.';
COMMENT ON COLUMN administrative.valuation_level_change.documents_kept IS 'Documents that did not follow: they have a higher level of their own, serve another valuation, or are hidden from this user.';
CREATE INDEX valuation_level_change_index_on_valuation_id ON administrative.valuation_level_change (valuation_id);
CREATE TRIGGER __track_changes BEFORE INSERT OR UPDATE ON administrative.valuation_level_change FOR EACH ROW EXECUTE FUNCTION f_for_trg_track_changes();
-- The program can add to this record, but not change or remove what is in it
GRANT SELECT, INSERT ON administrative.valuation_level_change TO sola_app;
COMMIT;
