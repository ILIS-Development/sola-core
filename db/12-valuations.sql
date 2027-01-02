-- The valuations task: types of valuation edited on screen with the other code lists. The tables are those of SOLA State Land.
-- Run as the database owner, once, after 11-state-landholder.sql.
\set ON_ERROR_STOP on
BEGIN;
ALTER TABLE administrative.valuation_type ADD COLUMN is_protected boolean NOT NULL DEFAULT false;
COMMENT ON COLUMN administrative.valuation_type.is_protected IS 'Whether only users with the role ManageProtected can change this entry.';
CREATE TRIGGER keep_protected BEFORE UPDATE OR DELETE ON administrative.valuation_type FOR EACH ROW EXECUTE FUNCTION application.keep_protected_code();
COMMIT;
