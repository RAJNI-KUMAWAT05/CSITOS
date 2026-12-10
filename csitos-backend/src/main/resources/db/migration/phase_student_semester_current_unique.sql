-- Manual PostgreSQL migration. Run only after student_semesters has been created
-- from the StudentSemester entity and after reviewing the preflight result.
-- This index is required because JPA does not express a portable partial unique index.
BEGIN;

DO $$
BEGIN
    IF to_regclass('public.student_semesters') IS NULL THEN
        RAISE EXCEPTION 'student_semesters table does not exist; create the entity table before applying this index';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM public.student_semesters
        WHERE status = 'CURRENT'
        GROUP BY student_id
        HAVING COUNT(*) > 1
    ) THEN
        RAISE EXCEPTION 'multiple CURRENT student-semester assignments exist; resolve them before applying the unique index';
    END IF;
END $$;

CREATE UNIQUE INDEX uq_student_semesters_one_current_per_student
    ON public.student_semesters (student_id)
    WHERE status = 'CURRENT';

COMMIT;
