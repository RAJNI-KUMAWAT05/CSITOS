-- Reference migration for deployments that manage schema outside Hibernate.
-- Hibernate update also creates these mapped tables in the current project setup.
CREATE TABLE IF NOT EXISTS department_labs (
  id BIGSERIAL PRIMARY KEY,
  lab_name VARCHAR(100) NOT NULL,
  lab_number VARCHAR(40) NOT NULL UNIQUE,
  location VARCHAR(120) NOT NULL,
  capacity INTEGER NOT NULL CHECK (capacity > 0),
  equipment VARCHAR(1000),
  supported_subjects VARCHAR(1000),
  available BOOLEAN NOT NULL DEFAULT TRUE
);
ALTER TABLE timetable_entries ADD COLUMN IF NOT EXISTS published BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE timetable_entries ADD COLUMN IF NOT EXISTS faculty_id BIGINT;
ALTER TABLE timetable_entries ADD COLUMN IF NOT EXISTS subject_id BIGINT;
ALTER TABLE timetable_entries ADD COLUMN IF NOT EXISTS room VARCHAR(80);

-- Backfill legacy rows (which referenced faculty_subject_assignments and schedule_resources) without deleting data.
DO $$
BEGIN
  IF EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_name = 'timetable_entries' AND column_name = 'faculty_subject_id'
  ) THEN
    UPDATE timetable_entries te
    SET faculty_id = COALESCE(te.faculty_id, fsa.faculty_id),
        subject_id = COALESCE(te.subject_id, fsa.subject_id)
    FROM faculty_subject_assignments fsa
    WHERE te.faculty_subject_id = fsa.id
      AND (te.faculty_id IS NULL OR te.subject_id IS NULL);
  END IF;

  IF EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_name = 'timetable_entries' AND column_name = 'resource_id'
  ) THEN
    UPDATE timetable_entries te
    SET room = COALESCE(te.room, sr.room_code, sr.room_name)
    FROM schedule_resources sr
    WHERE te.resource_id = sr.id
      AND te.room IS NULL;
  END IF;

  IF EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_name = 'timetable_entries' AND column_name = 'faculty_subject_id'
  ) THEN
    ALTER TABLE timetable_entries ALTER COLUMN faculty_subject_id DROP NOT NULL;
  END IF;
  IF EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_name = 'timetable_entries' AND column_name = 'resource_id'
  ) THEN
    ALTER TABLE timetable_entries ALTER COLUMN resource_id DROP NOT NULL;
  END IF;
  IF EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_name = 'timetable_entries' AND column_name = 'session_type'
  ) THEN
    ALTER TABLE timetable_entries ALTER COLUMN session_type DROP NOT NULL;
  END IF;
  IF EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_name = 'timetable_entries' AND column_name = 'status'
  ) THEN
    ALTER TABLE timetable_entries ALTER COLUMN status DROP NOT NULL;
  END IF;
END $$;

DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM timetable_entries WHERE faculty_id IS NULL) THEN
    ALTER TABLE timetable_entries ALTER COLUMN faculty_id SET NOT NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM timetable_entries WHERE subject_id IS NULL) THEN
    ALTER TABLE timetable_entries ALTER COLUMN subject_id SET NOT NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM timetable_entries WHERE room IS NULL) THEN
    ALTER TABLE timetable_entries ALTER COLUMN room SET NOT NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_timetable_faculty') THEN
    ALTER TABLE timetable_entries ADD CONSTRAINT fk_timetable_faculty FOREIGN KEY (faculty_id) REFERENCES faculty_profiles(id);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_timetable_subject') THEN
    ALTER TABLE timetable_entries ADD CONSTRAINT fk_timetable_subject FOREIGN KEY (subject_id) REFERENCES subjects(id);
  END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_timetable_faculty ON timetable_entries(faculty_id);
CREATE INDEX IF NOT EXISTS idx_timetable_room ON timetable_entries(room);
CREATE TABLE IF NOT EXISTS timetable_uploads (
  id BIGSERIAL PRIMARY KEY,
  file_name VARCHAR(255) NOT NULL,
  content_type VARCHAR(120) NOT NULL,
  content BYTEA NOT NULL,
  extracted_text TEXT,
  status VARCHAR(20) NOT NULL DEFAULT 'REVIEW_REQUIRED',
  uploaded_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE IF NOT EXISTS faculty_availability_responses (
  id BIGSERIAL PRIMARY KEY,
  timetable_entry_id BIGINT NOT NULL REFERENCES timetable_entries(id) ON DELETE CASCADE,
  class_date DATE NOT NULL,
  status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
  confirmed_faculty_id BIGINT REFERENCES faculty_profiles(id),
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT uk_faculty_entry_date UNIQUE (timetable_entry_id, class_date)
);
CREATE TABLE IF NOT EXISTS substitute_requests (
  id BIGSERIAL PRIMARY KEY,
  timetable_entry_id BIGINT NOT NULL REFERENCES timetable_entries(id) ON DELETE CASCADE,
  class_date DATE NOT NULL,
  original_faculty_id BIGINT NOT NULL REFERENCES faculty_profiles(id),
  substitute_faculty_id BIGINT NOT NULL REFERENCES faculty_profiles(id),
  reason VARCHAR(500),
  status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  responded_at TIMESTAMP
);
CREATE TABLE IF NOT EXISTS notifications (
  id BIGSERIAL PRIMARY KEY,
  recipient_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  category VARCHAR(80) NOT NULL,
  title VARCHAR(180) NOT NULL,
  message VARCHAR(1600) NOT NULL,
  event_key VARCHAR(180) NOT NULL UNIQUE,
  reference_type VARCHAR(60),
  reference_id BIGINT,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  read_at TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_notifications_recipient_created ON notifications(recipient_id, created_at);

ALTER TABLE timetable_entries ADD COLUMN IF NOT EXISTS upload_id BIGINT;
ALTER TABLE timetable_entries ADD COLUMN IF NOT EXISTS status VARCHAR(20);
ALTER TABLE timetable_entries ADD COLUMN IF NOT EXISTS published_by VARCHAR(150);
ALTER TABLE timetable_entries ADD COLUMN IF NOT EXISTS published_at TIMESTAMP;
UPDATE timetable_entries SET status = CASE WHEN published THEN 'PUBLISHED' ELSE 'DRAFT' END WHERE status IS NULL;
CREATE INDEX IF NOT EXISTS idx_timetable_upload ON timetable_entries(upload_id);

ALTER TABLE timetable_uploads ADD COLUMN IF NOT EXISTS academic_year VARCHAR(9);
ALTER TABLE timetable_uploads ADD COLUMN IF NOT EXISTS semester INTEGER;
ALTER TABLE timetable_uploads ADD COLUMN IF NOT EXISTS published_by VARCHAR(150);
ALTER TABLE timetable_uploads ADD COLUMN IF NOT EXISTS published_at TIMESTAMP;
ALTER TABLE timetable_uploads ALTER COLUMN status TYPE VARCHAR(30);
