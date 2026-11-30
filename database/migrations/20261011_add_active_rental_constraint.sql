-- Run manually only after checking the target database and resolving duplicate ACTIVE rentals.
-- Legacy Node.js single-tray rentals only. Java also uses rental_trays for
-- multi-tray assignments; this index alone does not enforce that relationship.
-- This migration is additive; it does not delete or modify existing rows.
CREATE UNIQUE INDEX CONCURRENTLY IF NOT EXISTS rentals_one_active_tray_uidx
  ON rentals(tray_id) WHERE status = 'ACTIVE';
