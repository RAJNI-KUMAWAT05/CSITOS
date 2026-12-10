# CSITOS backend integration reference

This file was derived from the backend controllers, DTOs, security configuration, and application properties in this checkout. The frontend sends requests to `VITE_API_BASE_URL` (default Spring Boot address: `http://localhost:8080`) and appends the `/api/...` paths below. There is no configured servlet context path. JWTs are sent as `Authorization: Bearer <token>`.

## Authentication

| Method / path | Access | Request | Response |
|---|---|---|---|
| `POST /api/auth/login` | Public | `{email,password}` | `{id,fullName,email,role,token,message}` |
| `POST /api/auth/register` | Public; creates STUDENT only | `{fullName,email,password}`; password min 8 | `{id,fullName,email,role,message}` |

Role values: `ADMIN`, `FACULTY`, `STUDENT`. Registration creates a User, not a Student profile. There is no current-user endpoint, user directory, Faculty/Admin provisioning endpoint, or profile update endpoint. Login user `id` is a User ID and must not be treated as a Student/Faculty profile ID.

## Student and faculty profiles

| Method / path | Access | Contract |
|---|---|---|
| `GET /api/students`, `GET /api/students/{id}` | ADMIN, FACULTY | StudentResponse list / one |
| `POST /api/students`, `PUT /api/students/{id}` | ADMIN | `{enrollmentNumber,semester,academicYear,phoneNumber,userId}`; response `{id,enrollmentNumber,departmentName,semester,academicYear,phoneNumber,userId,fullName,email}` |
| `DELETE /api/students/{id}` | ADMIN | 204 |
| `GET /api/faculty`, `GET /api/faculty/{id}` | ADMIN, FACULTY | FacultyResponse `{id,employeeId,fullName,email,designation,specialization,phoneNumber,joiningDate,createdAt,updatedAt}` |
| `POST /api/faculty` | ADMIN | `{employeeId,designation,specialization,phoneNumber,joiningDate,userId}` |
| `PUT /api/faculty/{id}` | ADMIN | `{employeeId,designation,specialization,phoneNumber,joiningDate}` (linked user is immutable) |
| `DELETE /api/faculty/{id}` | ADMIN | 204 |

## Subjects

All authenticated roles can GET `/api/subjects`, `/api/subjects/{id}`, `/api/subjects/semester/{semester}`, and `/api/subjects/semester/{semester}/active`. ADMIN can create (`POST /api/subjects`), update (`PUT /api/subjects/{id}`), change status (`PATCH /api/subjects/{id}/status`, `{active}`), and delete (`DELETE /api/subjects/{id}`). Subject request: `{subjectCode,subjectName,subjectType,semester,credits,description}`. `subjectType` is `THEORY` or `PRACTICAL`; semester is 1–8; credits > 0.

## Faculty–Subject assignments

ADMIN: list `GET /api/faculty-subjects`, create `POST /api/faculty-subjects` with `{facultyId,subjectId,academicYear,semester}`, delete `DELETE /api/faculty-subjects/{id}`. ADMIN/FACULTY can use `GET /api/faculty-subjects/{id}`, `/faculty/{facultyId}`, `/subject/{subjectId}`, `/academic-year/{academicYear}`; faculty queries are ownership checked. Response fields: `{id,facultyId,facultyName,employeeId,subjectId,subjectCode,subjectName,subjectType,academicYear,semester,assignedAt}`. Academic year format: `YYYY-YYYY`; subject must be active and the semester must match.

## Student–Semester assignments

ADMIN can list `GET /api/student-semesters`, create `POST /api/student-semesters` with `{studentId,academicYear,semester,enrollmentDate}`, patch `PATCH /api/student-semesters/{id}/status` with `{status}`, promote `POST /api/student-semesters/student/{studentId}/promote` with optional `{academicYear}`, and delete `DELETE /api/student-semesters/{id}`. Status enum: `CURRENT`, `COMPLETED`, `WITHDRAWN`. ADMIN/STUDENT can GET `/{id}`, `/student/{studentId}`, `/student/{studentId}/current`, `/academic-year/{academicYear}`, `/semester/{semester}`; student ownership is enforced. Response fields: `{id,studentId,studentName,enrollmentNumber,academicYear,semester,enrollmentDate,status,createdAt,updatedAt}`. The backend enforces promotion constraints, including semester 8.

## Attendance

| Method / path | Access | Contract |
|---|---|---|
| `GET/POST /api/attendance/sessions` | ADMIN, FACULTY (faculty is scoped to own sessions) | Create `{facultySubjectId,sessionDate,sessionNumber,startTime,endTime?}`; response includes assignment/faculty/subject/year/semester/date/times/status and counts |
| `GET /api/attendance/sessions/{id}`, `/{id}/roster`, `/{id}/records` | ADMIN, owning FACULTY | Session, eligible roster, marked records |
| `GET /api/attendance/sessions/faculty/{facultyId}`, `/subject/{subjectId}`, `/date/{date}` | ADMIN, FACULTY (ownership enforced) | Session lists |
| `PATCH /api/attendance/sessions/{id}/status` | ADMIN, owning FACULTY | `{status}` where `OPEN` or `CLOSED` |
| `POST /api/attendance/sessions/{id}/records` | ADMIN, owning FACULTY | `{studentSemesterId,status,remarks?}` |
| `POST /api/attendance/sessions/{id}/records/bulk` | ADMIN, owning FACULTY | `{records:[{studentSemesterId,status,remarks?}]}`; max 500 |
| `PUT /api/attendance/records/{recordId}` | ADMIN, owning FACULTY | `{studentSemesterId,status,remarks?}` |
| `GET /api/attendance/students/{studentId}/records`, `/summary` | ADMIN, owning STUDENT | Own records / summary `{studentId,studentName,enrollmentNumber,totalSessions,presentCount,absentCount,lateCount,attendancePercentage}` |
| `GET /api/attendance/subjects/{subjectId}/report` | ADMIN | `{subjectId,subjectCode,subjectName,sessionsConducted,totalMarkedRecords,presentCount,absentCount,lateCount,attendancePercentage}` |

Attendance status: `PRESENT`, `ABSENT`, `LATE`; session status: `OPEN`, `CLOSED`. Roster only includes eligible students. Missing records are shown as Pending / Not marked. Backend session and record services enforce owner and status rules.

## Errors, CORS and runtime

Spring Security is stateless. CORS allows `http://localhost:5173`, standard CRUD methods, and `Authorization`/`Content-Type` headers. The backend does not define a custom error DTO in this checkout; Spring errors may expose fields such as `status`, `error`, `message`, `path`, or validation details depending on the failure. Frontend error parsing checks `message`, `detail`, and `error`, then falls back to Axios' message. HTTP 401 clears local auth; 403 remains a visible request error.

Known workflow gaps: no User lookup/provisioning, no logged-in profile lookup, no profile editing, and no dashboard aggregate endpoint. This prevents safe automatic profile linking for a newly registered student and prevents self-service Student/Faculty pages from resolving their profile IDs. Admin may enter IDs already obtained through the approved provisioning process.
