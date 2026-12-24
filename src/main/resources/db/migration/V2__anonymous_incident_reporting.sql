-- Allow anonymous incident reports (nullable reporter_id/updated_by and explicit is_anonymous flag)
ALTER TABLE incidents ALTER COLUMN reporter_id DROP NOT NULL;
ALTER TABLE incidents ADD COLUMN IF NOT EXISTS is_anonymous BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE incident_updates ALTER COLUMN updated_by DROP NOT NULL;
