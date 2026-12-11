-- Rollback: DROP INDEX uq_test_sett_normalized_navn;
CREATE UNIQUE INDEX uq_test_sett_normalized_navn ON test_sett (LOWER(BTRIM(navn)));
