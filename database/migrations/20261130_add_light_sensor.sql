-- Extend the checks created by Hibernate on existing PostgreSQL databases.
-- CO2 remains valid for historical rows. Fresh schemas include LIGHT from SensorType.
BEGIN;
ALTER TABLE env_thresholds DROP CONSTRAINT IF EXISTS env_thresholds_metric_check,
  ADD CONSTRAINT env_thresholds_metric_check CHECK (metric IN ('TEMPERATURE','HUMIDITY','LIGHT','CO2'));
ALTER TABLE sensor_readings DROP CONSTRAINT IF EXISTS sensor_readings_sensor_type_check,
  ADD CONSTRAINT sensor_readings_sensor_type_check CHECK (sensor_type IN ('TEMPERATURE','HUMIDITY','LIGHT','CO2'));
ALTER TABLE consecutive_violations DROP CONSTRAINT IF EXISTS consecutive_violations_metric_check,
  ADD CONSTRAINT consecutive_violations_metric_check CHECK (metric IN ('TEMPERATURE','HUMIDITY','LIGHT','CO2'));
COMMIT;
