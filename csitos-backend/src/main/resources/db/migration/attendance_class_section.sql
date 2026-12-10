-- Optional association preserves historical attendance sessions with no class link.
-- New sessions submitted by the attendance workspace include classSectionId.
ALTER TABLE attendance_sessions
    ADD COLUMN IF NOT EXISTS class_section_id BIGINT;

ALTER TABLE attendance_sessions
    ADD CONSTRAINT fk_attendance_sessions_class_section
    FOREIGN KEY (class_section_id) REFERENCES class_sections(id);

CREATE INDEX IF NOT EXISTS idx_attendance_sessions_class_section
    ON attendance_sessions(class_section_id);

CREATE TABLE IF NOT EXISTS attendance_record_audits (
    id BIGSERIAL PRIMARY KEY,
    attendance_record_id BIGINT NOT NULL,
    previous_status VARCHAR(20) NOT NULL,
    new_status VARCHAR(20) NOT NULL,
    changed_by_email VARCHAR(150) NOT NULL,
    reason VARCHAR(500) NOT NULL,
    changed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_attendance_audits_record FOREIGN KEY (attendance_record_id)
        REFERENCES attendance_records(id)
);

CREATE INDEX IF NOT EXISTS idx_attendance_audits_record
    ON attendance_record_audits(attendance_record_id);
