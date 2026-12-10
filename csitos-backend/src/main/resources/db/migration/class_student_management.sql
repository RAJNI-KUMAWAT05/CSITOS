-- Apply manually after reviewing. This script does not migrate existing students or create demo data.
CREATE TABLE class_sections (
    id BIGSERIAL PRIMARY KEY,
    class_name VARCHAR(30) NOT NULL,
    semester INTEGER NOT NULL CHECK (semester BETWEEN 1 AND 8),
    academic_year VARCHAR(9) NOT NULL CHECK (academic_year ~ '^[0-9]{4}-[0-9]{4}$'),
    faculty_in_charge_id BIGINT NULL REFERENCES faculty_profiles(id),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_class_sections_name_year UNIQUE (class_name, academic_year)
);
CREATE INDEX idx_class_sections_faculty ON class_sections(faculty_in_charge_id);
CREATE TABLE student_class_assignments (
    id BIGSERIAL PRIMARY KEY,
    student_id BIGINT NOT NULL REFERENCES students(id),
    class_section_id BIGINT NOT NULL REFERENCES class_sections(id),
    academic_year VARCHAR(9) NOT NULL CHECK (academic_year ~ '^[0-9]{4}-[0-9]{4}$'),
    assigned_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uk_student_class_year_history UNIQUE (student_id, academic_year, class_section_id)
);
CREATE INDEX idx_student_class_student ON student_class_assignments(student_id);
CREATE INDEX idx_student_class_class_year ON student_class_assignments(class_section_id, academic_year, active);
CREATE UNIQUE INDEX uq_student_class_one_active_per_year ON student_class_assignments(student_id, academic_year) WHERE active = TRUE;
