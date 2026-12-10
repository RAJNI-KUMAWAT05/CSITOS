import { useEffect, useState } from 'react'
import toast from 'react-hot-toast'
import { api, errorMessage } from '../../services/api'
import { timetableService } from '../../services/timetableService'
import { Empty } from '../../components/common/States'

const days = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY']
const conf = (value) => Number(value || 0) < 0.8

const blankRow = () => ({
  className: '',
  subjectCode: '',
  subject: '',
  facultyId: '',
  faculty: '',
  day: 'MONDAY',
  startTime: '09:00',
  endTime: '10:00',
  room: '',
  sessionType: 'LECTURE',
  labRequired: false,
  batchName: '',
  confidence: { className: 0.4, subject: 0.4, faculty: 0.4, day: 0.95, startTime: 0.95, endTime: 0.95, room: 0.4 },
  needsReview: true,
})

const uploadStatusBadge = (status) => {
  if (status === 'PUBLISHED') return 'badge-green'
  if (status === 'DRAFT' || status === 'DRAFTS_SAVED') return 'badge-blue'
  if (status === 'UNPUBLISHED') return 'badge-gray'
  return 'badge-yellow'
}

export default function TimetableUploadPage() {
  const [file, setFile] = useState(null)
  const [result, setResult] = useState(null)
  const [previewUrl, setPreviewUrl] = useState('')
  const [isImagePreview, setIsImagePreview] = useState(false)
  const [rows, setRows] = useState([])
  const [uploads, setUploads] = useState([])
  const [faculties, setFaculties] = useState([])
  const [year, setYear] = useState('2026-2027')
  const [semester, setSemester] = useState('1')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [saving, setSaving] = useState(false)
  const [validating, setValidating] = useState(false)
  const [publishing, setPublishing] = useState(false)
  const [validationReport, setValidationReport] = useState(null)
  const [confirmPublishOpen, setConfirmPublishOpen] = useState(false)

  const load = async () => {
    try {
      setUploads((await api.get('/api/timetable/uploads')).data || [])
    } catch (e) {
      setError(errorMessage(e))
    }
  }

  useEffect(() => {
    load()
    api.get('/api/faculty')
      .then((r) => setFaculties(r.data || []))
      .catch((e) => setError(errorMessage(e)))
  }, [])

  useEffect(() => {
    return () => {
      if (previewUrl) URL.revokeObjectURL(previewUrl)
    }
  }, [previewUrl])

  const matchFacultyId = (rawFaculty, facultyList) => {
    if (!rawFaculty) return ''
    const q = rawFaculty.trim().toLowerCase()
    const exact = facultyList.find((f) => f.fullName?.toLowerCase() === q)
    if (exact) return String(exact.id)
    const stripped = q.replace(/^(dr|prof|mr|ms|mrs)\.?\s*/i, '').trim()
    if (stripped.length >= 4) {
      const partial = facultyList.find((f) => f.fullName?.toLowerCase().includes(stripped))
      if (partial) return String(partial.id)
    }
    return ''
  }

  const mapRows = (rawRows, facultyList) =>
    (rawRows || []).map((row) => {
      const lab = Boolean(row.labRequired || row.sessionType === 'LAB' || row.sessionType === 'PRACTICAL')
      return {
        ...row,
        subjectCode: row.subjectCode || '',
        sessionType: row.sessionType || (lab ? 'LAB' : 'LECTURE'),
        labRequired: lab,
        facultyId: matchFacultyId(row.faculty, facultyList),
        batchName: lab ? (row.batchName || 'Full class') : '',
      }
    })

  const rowConfidencePct = (row) => {
    const vals = Object.values(row?.confidence || {}).filter((v) => typeof v === 'number' && v > 0)
    if (!vals.length) return null
    return Math.round((vals.reduce((a, b) => a + b, 0) / vals.length) * 100)
  }

  const loadPreviewBlob = async (id, fileName = '') => {
    if (previewUrl) URL.revokeObjectURL(previewUrl)
    setPreviewUrl('')
    setIsImagePreview(false)
    try {
      const response = await api.get(`/api/timetable/uploads/${id}/file`, { responseType: 'blob' })
      const url = URL.createObjectURL(response.data)
      const mime = String(response.data?.type || '').toLowerCase()
      const imageLike = mime.startsWith('image/') || /\.(png|jpe?g|gif|webp|bmp)$/i.test(fileName)
      setPreviewUrl(url)
      setIsImagePreview(imageLike)
      return url
    } catch (e) {
      setError(errorMessage(e))
      return ''
    }
  }

  const openPreviewTab = async (id) => {
    try {
      const response = await api.get(`/api/timetable/uploads/${id}/file`, { responseType: 'blob' })
      const url = URL.createObjectURL(response.data)
      window.open(url, '_blank', 'noopener,noreferrer')
      setTimeout(() => URL.revokeObjectURL(url), 60000)
    } catch (e) {
      setError(errorMessage(e))
    }
  }

  const reviewUpload = async (item) => {
    setError('')
    setValidationReport(null)
    setConfirmPublishOpen(false)
    if (item.academicYear) setYear(item.academicYear)
    if (item.semester) setSemester(String(item.semester))
    setResult(item)
    setRows(mapRows(item.rows, faculties))
    await loadPreviewBlob(item.id, item.fileName)
  }

  const upload = async (e) => {
    e.preventDefault()
    if (!file) return
    setBusy(true)
    setError('')
    setValidationReport(null)
    setConfirmPublishOpen(false)
    const data = new FormData()
    data.append('file', file)
    data.append('academicYear', year.trim())
    data.append('semester', String(Number(semester)))
    try {
      const response = await api.post('/api/timetable/uploads', data)
      const uploaded = response.data
      if (uploaded.academicYear) setYear(uploaded.academicYear)
      if (uploaded.semester) setSemester(String(uploaded.semester))
      setResult(uploaded)
      setRows(mapRows(uploaded.rows, faculties))
      await loadPreviewBlob(uploaded.id, uploaded.fileName)
      await load()
      toast.success('Timetable uploaded for review')
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  const addRow = () => {
    setValidationReport(null)
    setRows((current) => [...current, blankRow()])
  }

  const removeRow = (index) => {
    setValidationReport(null)
    setRows((current) => current.filter((_, i) => i !== index))
  }

  const update = (index, field, value) => {
    setValidationReport(null)
    setRows((current) => current.map((row, i) => {
      if (i !== index) return row
      const next = { ...row, [field]: value }
      if (field === 'sessionType') {
        const isLab = value === 'LAB'
        next.labRequired = isLab
        next.batchName = isLab ? (next.batchName || 'Full class') : ''
      }
      if (field === 'labRequired') {
        next.sessionType = value ? 'LAB' : 'LECTURE'
        next.batchName = value ? (next.batchName || 'Full class') : ''
      }
      return next
    }))
  }

  const buildPayload = () =>
    rows.map((row) => {
      const isLab = Boolean(row.labRequired || row.sessionType === 'LAB')
      return {
        academicYear: year.trim(),
        semester: Number(semester),
        dayOfWeek: row.day || null,
        startTime: row.startTime || null,
        endTime: row.endTime || null,
        room: (row.room || '').trim(),
        className: (row.className || '').trim(),
        facultyId: row.facultyId ? Number(row.facultyId) : null,
        subjectName: (row.subject || '').trim(),
        subjectCode: (row.subjectCode || '').trim() || null,
        sessionType: row.sessionType || (isLab ? 'LAB' : 'LECTURE'),
        labAllocated: isLab,
        batchName: isLab ? ((row.batchName || '').trim() || 'Full class') : null,
      }
    })

  const runValidation = async ({ silent = false } = {}) => {
    setValidating(true)
    setError('')
    try {
      const report = await timetableService.validate(result?.id || null, buildPayload())
      setValidationReport(report)
      if (!silent) {
        if (report.valid) {
          toast.success('Validation passed with zero conflicts or critical errors.')
        } else {
          toast.error(`Validation found ${report.errorCount} error(s). Review details below.`)
        }
      }
      return report
    } catch (e) {
      setError(errorMessage(e))
      return null
    } finally {
      setValidating(false)
    }
  }

  const saveDrafts = async () => {
    if (rows.some((r) => r.startTime && r.endTime && r.startTime >= r.endTime)) {
      setError('Start time must be earlier than end time for every row.')
      return
    }
    setSaving(true)
    setError('')
    try {
      await api.post(`/api/timetable/uploads/${result.id}/entries/drafts`, buildPayload())
      setResult((prev) => (prev ? { ...prev, status: 'DRAFT' } : prev))
      await load()
      toast.success('Reviewed rows saved as unpublished DRAFT entries.')
    } catch (e) {
      setError(errorMessage(e))
    } finally {
      setSaving(false)
    }
  }

  const startApproveAndPublish = async () => {
    const report = await runValidation({ silent: true })
    if (!report) return
    if (!report.valid) {
      toast.error(`Cannot publish: ${report.errorCount} validation error(s) must be fixed first.`)
      return
    }
    setConfirmPublishOpen(true)
  }

  const confirmAndPublish = async () => {
    if (!result || publishing) return
    setPublishing(true)
    setError('')
    try {
      const published = await timetableService.publishUpload(result.id, buildPayload())
      setConfirmPublishOpen(false)
      setResult((prev) => (prev ? { ...prev, status: 'PUBLISHED' } : prev))
      await load()
      toast.success(`Approved & published ${published.length} timetable entries. Faculty have been notified.`)
    } catch (e) {
      setConfirmPublishOpen(false)
      setError(errorMessage(e))
    } finally {
      setPublishing(false)
    }
  }

  const unpublishItem = async (uploadId) => {
    setError('')
    try {
      await timetableService.unpublishUpload(uploadId)
      if (result?.id === uploadId) {
        setResult((prev) => (prev ? { ...prev, status: 'UNPUBLISHED' } : prev))
      }
      await load()
      toast.success('Timetable upload unpublished and affected faculty notified.')
    } catch (e) {
      setError(errorMessage(e))
    }
  }

  const hasFieldError = (rowIdx, field) =>
    Boolean(validationReport?.errors?.some((err) => err.rowIndex === rowIdx && err.field === field))

  const allRequiredFilled =
    rows.length > 0 && !rows.some((r) => !r.className || !r.subject || !r.facultyId || !r.day || !r.startTime || !r.endTime || !r.room)

  const alreadyPublished = result?.status === 'PUBLISHED'

  return (
    <div className="space-y-5">
      <div>
        <h1 className="text-2xl font-bold text-ink">Timetable upload, OCR review &amp; approval</h1>
        <p className="mt-1 text-sm muted">
          Upload a timetable image or PDF, review extracted OCR rows, validate for conflicts, save as draft, or approve &amp; publish.
        </p>
      </div>

      {error && <div role="alert" className="rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-800">{error}</div>}
      {busy && (
        <div role="status" className="flex items-center gap-3 rounded-xl border border-blue-200 bg-blue-50 p-3 text-sm text-blue-900">
          <span className="spinner" />
          <span>Preprocessing timetable image and extracting text with Tesseract OCR…</span>
        </div>
      )}

      <form onSubmit={upload} className="surface grid gap-3 p-5 sm:grid-cols-4">
        <label className="text-sm font-semibold">
          Academic year
          <input className="field mt-1 w-full" value={year} pattern="\d{4}-\d{4}" onChange={(e) => setYear(e.target.value)} required />
        </label>
        <label className="text-sm font-semibold">
          Semester
          <input className="field mt-1 w-full" type="number" min="1" max="8" value={semester} onChange={(e) => setSemester(e.target.value)} required />
        </label>
        <label className="text-sm font-semibold sm:col-span-2">
          Timetable image or PDF (15 MB max)
          <input className="field mt-1 w-full" type="file" accept="image/*,application/pdf" required onChange={(e) => setFile(e.target.files?.[0] || null)} />
        </label>
        <button className="btn btn-primary sm:col-span-4 sm:justify-self-end" disabled={!file || busy}>
          {busy ? 'Extracting…' : 'Upload for review'}
        </button>
      </form>

      {result && (
        <section className="surface space-y-4 p-5">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div className="flex flex-wrap items-center gap-2">
              <h2 className="font-bold">Review: {result.fileName}</h2>
              <span className={`badge ${uploadStatusBadge(result.status)}`}>{result.status}</span>
            </div>
            <div className="flex flex-wrap gap-2">
              <button className="btn btn-quiet" type="button" onClick={() => openPreviewTab(result.id)}>Open source file</button>
              <button className="btn btn-quiet" type="button" onClick={addRow}>+ Add row</button>
            </div>
          </div>

          {result.reviewNotes?.map((note) => (
            <p key={note} className="rounded-lg bg-amber-50 p-3 text-sm text-amber-900">{note}</p>
          ))}

          {alreadyPublished && (
            <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-emerald-200 bg-emerald-50 p-3 text-sm text-emerald-900">
              <span>This timetable upload is already <b>PUBLISHED</b>. Unpublish it first before re-publishing changes from here.</span>
              <button type="button" className="btn btn-quiet text-xs" onClick={() => unpublishItem(result.id)}>
                Unpublish
              </button>
            </div>
          )}

          {isImagePreview && previewUrl && (
            <div className="rounded-xl border border-slate-200 bg-slate-50 p-3">
              <div className="mb-2 text-xs font-semibold uppercase tracking-wide text-slate-500">Uploaded timetable preview</div>
              <img src={previewUrl} alt={result.fileName} className="max-h-80 w-auto rounded-lg object-contain" />
            </div>
          )}

          <div>
            <h3 className="text-sm font-semibold">Raw OCR output</h3>
            <textarea
              aria-label="Raw OCR output"
              className="field mt-1 min-h-28 w-full font-mono text-sm"
              readOnly
              value={(result.rawText ?? result.extractedText) || 'No text extracted automatically. Use + Add row below while viewing the uploaded file.'}
            />
          </div>

          {validationReport && (
            <div
              role={validationReport.valid ? 'status' : 'alert'}
              className={`rounded-xl border p-4 text-sm ${
                validationReport.valid
                  ? 'border-emerald-200 bg-emerald-50 text-emerald-900'
                  : 'border-red-200 bg-red-50 text-red-900'
              }`}
            >
              <div className="font-bold">
                {validationReport.valid
                  ? `Validation passed (${validationReport.totalRows} row(s), 0 critical errors)`
                  : `Validation failed: ${validationReport.errorCount} error(s), ${validationReport.warningCount} warning(s)`}
              </div>
              {validationReport.errors?.length > 0 && (
                <ul className="mt-2 list-disc space-y-1 pl-5 text-xs">
                  {validationReport.errors.map((err, idx) => (
                    <li key={idx}>
                      {err.rowIndex >= 0 ? <b>Row {err.rowIndex + 1} ({err.field}): </b> : null}
                      {err.message}
                    </li>
                  ))}
                </ul>
              )}
              {validationReport.warnings?.length > 0 && (
                <ul className="mt-2 list-disc space-y-1 pl-5 text-xs text-amber-800">
                  {validationReport.warnings.map((w, idx) => (
                    <li key={idx}>
                      {w.rowIndex >= 0 ? <b>Row {w.rowIndex + 1} ({w.field}): </b> : null}
                      {w.message}
                    </li>
                  ))}
                </ul>
              )}
            </div>
          )}

          <div>
            <div className="mb-2 flex items-center justify-between gap-2">
              <h3 className="text-sm font-semibold">Editable timetable review table · amber fields need review, red fields failed validation</h3>
              <button className="btn btn-quiet text-xs" type="button" onClick={addRow}>+ Add row</button>
            </div>
            {rows.length === 0 ? (
              <Empty
                title="No structured rows detected"
                detail="Click '+ Add row' above to enter timetable entries manually from the uploaded preview."
              />
            ) : (
              <div className="table-wrap">
                <table className="data-table min-w-[1520px]">
                  <thead>
                    <tr>
                      <th>#</th>
                      <th>Class / section</th>
                      <th>Subject code</th>
                      <th>Subject</th>
                      <th>Type</th>
                      <th>Faculty</th>
                      <th>Day</th>
                      <th>Start</th>
                      <th>End</th>
                      <th>Room / Lab</th>
                      <th>Batch</th>
                      <th>Review</th>
                      <th>Action</th>
                    </tr>
                  </thead>
                  <tbody>
                    {rows.map((row, i) => {
                      const pct = rowConfidencePct(row)
                      const needsRev = Boolean(row.needsReview || (row.uncertainFields && row.uncertainFields.length > 0))
                      return (
                        <tr key={i}>
                          <td className="text-xs font-semibold text-slate-500">{i + 1}</td>
                          <td>
                            <input
                              aria-label="className"
                              placeholder="e.g. CI-1"
                              className={`field min-w-28 ${
                                hasFieldError(i, 'className')
                                  ? 'border-red-500 bg-red-50'
                                  : conf(row.confidence?.className)
                                    ? 'border-amber-400 bg-amber-50'
                                    : ''
                              }`}
                              value={row.className || ''}
                              onChange={(e) => update(i, 'className', e.target.value)}
                            />
                          </td>
                          <td>
                            <input
                              aria-label="subjectCode"
                              placeholder="e.g. CSIT-601"
                              className="field min-w-28"
                              value={row.subjectCode || ''}
                              onChange={(e) => update(i, 'subjectCode', e.target.value)}
                            />
                          </td>
                          <td>
                            <input
                              aria-label="subject"
                              placeholder="e.g. Data Structures"
                              className={`field min-w-36 ${
                                hasFieldError(i, 'subject')
                                  ? 'border-red-500 bg-red-50'
                                  : conf(row.confidence?.subject)
                                    ? 'border-amber-400 bg-amber-50'
                                    : ''
                              }`}
                              value={row.subject || ''}
                              onChange={(e) => update(i, 'subject', e.target.value)}
                            />
                          </td>
                          <td>
                            <select
                              aria-label="Session type"
                              className="field min-w-28"
                              value={row.sessionType || (row.labRequired ? 'LAB' : 'LECTURE')}
                              onChange={(e) => update(i, 'sessionType', e.target.value)}
                            >
                              <option value="LECTURE">LECTURE</option>
                              <option value="LAB">LAB</option>
                            </select>
                          </td>
                          <td>
                            <select
                              aria-label="Faculty"
                              className={`field min-w-44 ${
                                hasFieldError(i, 'facultyId')
                                  ? 'border-red-500 bg-red-50'
                                  : conf(row.confidence?.faculty) || !row.facultyId
                                    ? 'border-amber-400 bg-amber-50'
                                    : ''
                              }`}
                              value={row.facultyId}
                              onChange={(e) => update(i, 'facultyId', e.target.value)}
                            >
                              <option value="">Select faculty</option>
                              {faculties.map((f) => <option key={f.id} value={f.id}>{f.fullName}</option>)}
                            </select>
                            {row.faculty && !row.facultyId && (
                              <div className="mt-1 text-[11px] text-amber-800">OCR: {row.faculty}</div>
                            )}
                          </td>
                          <td>
                            <select
                              aria-label="Day"
                              className={`field ${
                                hasFieldError(i, 'day')
                                  ? 'border-red-500 bg-red-50'
                                  : conf(row.confidence?.day)
                                    ? 'border-amber-400 bg-amber-50'
                                    : ''
                              }`}
                              value={row.day || ''}
                              onChange={(e) => update(i, 'day', e.target.value)}
                            >
                              <option value="">Select day</option>
                              {days.map((d) => <option key={d}>{d}</option>)}
                            </select>
                          </td>
                          {['startTime', 'endTime'].map((field) => (
                            <td key={field}>
                              <input
                                aria-label={field}
                                type="time"
                                className={`field ${
                                  hasFieldError(i, field)
                                    ? 'border-red-500 bg-red-50'
                                    : conf(row.confidence?.[field])
                                      ? 'border-amber-400 bg-amber-50'
                                      : ''
                                }`}
                                value={row[field] || ''}
                                onChange={(e) => update(i, field, e.target.value)}
                              />
                            </td>
                          ))}
                          <td>
                            <input
                              aria-label="Room"
                              placeholder="e.g. C-101 or 340"
                              className={`field min-w-28 ${
                                hasFieldError(i, 'room')
                                  ? 'border-red-500 bg-red-50'
                                  : conf(row.confidence?.room)
                                    ? 'border-amber-400 bg-amber-50'
                                    : ''
                              }`}
                              value={row.room || ''}
                              onChange={(e) => update(i, 'room', e.target.value)}
                            />
                          </td>
                          <td>
                            {row.labRequired ? (
                              <input
                                aria-label="Batch"
                                placeholder="Full class"
                                className="field min-w-28"
                                value={row.batchName || ''}
                                onChange={(e) => update(i, 'batchName', e.target.value)}
                              />
                            ) : (
                              <span className="text-xs muted">—</span>
                            )}
                          </td>
                          <td>
                            <span className={`badge ${needsRev ? 'badge-yellow' : 'badge-green'}`}>
                              {needsRev ? 'Needs review' : 'Verified'}{pct !== null ? ` · ${pct}%` : ''}
                            </span>
                          </td>
                          <td>
                            <button type="button" className="btn btn-quiet text-xs text-red-700" onClick={() => removeRow(i)}>
                              Remove
                            </button>
                          </td>
                        </tr>
                      )
                    })}
                  </tbody>
                </table>
              </div>
            )}
          </div>

          {rows.length > 0 && (
            <div className="flex flex-wrap items-center gap-3 pt-2">
              <button
                className="btn btn-quiet"
                type="button"
                disabled={validating}
                onClick={() => runValidation()}
              >
                {validating ? 'Validating…' : 'Validate Timetable'}
              </button>
              <button
                className="btn btn-quiet"
                type="button"
                disabled={saving || alreadyPublished || !allRequiredFilled}
                onClick={saveDrafts}
              >
                {saving ? 'Saving draft…' : 'Save as Draft'}
              </button>
              <button
                className="btn btn-primary"
                type="button"
                disabled={publishing || validating || alreadyPublished || !allRequiredFilled}
                onClick={startApproveAndPublish}
              >
                {publishing ? 'Publishing…' : 'Approve and Publish'}
              </button>
            </div>
          )}
        </section>
      )}

      {confirmPublishOpen && result && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/40 p-4"
          onMouseDown={(e) => e.target === e.currentTarget && !publishing && setConfirmPublishOpen(false)}
        >
          <div role="dialog" aria-modal="true" className="w-full max-w-md rounded-2xl bg-white p-6 shadow-2xl">
            <h2 className="text-lg font-bold text-ink">Confirm Timetable Publication</h2>
            <p className="mt-2 text-sm text-slate-600">
              Approve and publish <b>{rows.length} timetable row(s)</b> for Academic Year <b>{year}</b>, Semester <b>{semester}</b>?
            </p>
            <p className="mt-2 rounded-lg bg-blue-50 p-3 text-xs text-blue-900">
              Publishing will make this schedule visible to assigned faculty and enrolled students, and send publication notifications to assigned faculty.
            </p>
            <div className="mt-5 flex justify-end gap-2">
              <button
                type="button"
                className="btn btn-quiet"
                disabled={publishing}
                onClick={() => setConfirmPublishOpen(false)}
              >
                Cancel
              </button>
              <button
                type="button"
                className="btn btn-primary"
                disabled={publishing}
                onClick={confirmAndPublish}
              >
                {publishing ? 'Publishing…' : 'Confirm Publish'}
              </button>
            </div>
          </div>
        </div>
      )}

      <section className="surface p-5">
        <h2 className="font-bold">Previous uploads</h2>
        {uploads.length === 0 ? (
          <p className="mt-3 text-sm muted">No uploaded timetable files.</p>
        ) : (
          <ul className="mt-3 divide-y">
            {uploads.map((item) => (
              <li className="flex flex-wrap items-center justify-between gap-2 py-3" key={item.id}>
                <div>
                  <span className="font-medium">{item.fileName}</span>{' '}
                  <span className={`badge ${uploadStatusBadge(item.status)}`}>{item.status}</span>
                  {(item.academicYear || item.semester) && (
                    <span className="ml-2 text-xs muted">
                      {item.academicYear || '—'} {item.semester ? `· Sem ${item.semester}` : ''}
                    </span>
                  )}
                  {item.publishedBy && (
                    <div className="mt-0.5 text-xs muted">
                      Published by {item.publishedBy}{item.publishedAt ? ` on ${new Date(item.publishedAt).toLocaleString()}` : ''}
                    </div>
                  )}
                </div>
                <div className="flex flex-wrap items-center gap-3">
                  <button type="button" className="text-sm font-medium text-brand underline" onClick={() => reviewUpload(item)}>Review</button>
                  <button type="button" className="text-sm text-blue-700 underline" onClick={() => openPreviewTab(item.id)}>Preview</button>
                  {item.status === 'PUBLISHED' && (
                    <button type="button" className="text-sm text-amber-800 underline" onClick={() => unpublishItem(item.id)}>
                      Unpublish
                    </button>
                  )}
                </div>
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  )
}
