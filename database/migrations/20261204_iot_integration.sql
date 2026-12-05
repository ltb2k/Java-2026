-- Java database only. Run before starting the new backend on an existing database.
-- Duplicate non-null message_id values must be investigated, never silently deleted.
BEGIN;
ALTER TABLE devices ADD COLUMN IF NOT EXISTS auto_enabled BOOLEAN DEFAULT FALSE;
ALTER TABLE devices ADD COLUMN IF NOT EXISTS temperature_on NUMERIC(38,2);
ALTER TABLE devices ADD COLUMN IF NOT EXISTS temperature_off NUMERIC(38,2);
ALTER TABLE devices ADD COLUMN IF NOT EXISTS manual_override BOOLEAN DEFAULT FALSE;
ALTER TABLE sensor_readings ADD COLUMN IF NOT EXISTS source VARCHAR(32);
CREATE UNIQUE INDEX IF NOT EXISTS uq_sensor_message_id ON sensor_readings(message_id);
COMMIT;
