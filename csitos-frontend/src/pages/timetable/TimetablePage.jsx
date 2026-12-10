import { useEffect, useMemo, useState } from 'react'
import toast from 'react-hot-toast'
import { useAuth } from '../../context/AuthContext'
import { timetableService } from '../../services/timetableService'
import { classService } from '../../services/classService'
import { facultyService } from '../../services/facultyService'
import { errorMessage } from '../../services/api'
import { Empty, ErrorState, Loading } from '../../components/common/States'

const DAYS = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY']

const emptyForm = {
  academicYear: '2026-2027',
  semester: '1',
  dayOfWeek: 'MONDAY',
  startTime: '09:00',
  endTime: '10:00',
  room: '',
  className: '',
  facultyId: '',
  subjectName: '',
  labAllocated: false,
  batchName: '',
}

export default function TimetablePage() {
  const { user, studentProfile } = useAuth()
  const isAdmin = user?.role === 'ADMIN'
  const isFaculty = user?.role === 'FACULTY'
  const isStudent = user?.role === 'STUDENT'

  const [entries, setEntries] = useState([])
  const [classes, setClasses] = useState([])
  const [faculties, setFaculties] = useState([])
  const [loading, setLoading] = useState(true)
  const [facultiesLoading, setFacultiesLoading] = useState(false)
  const [error, setError] = useState('')

  const [tab, setTab] = useState('ALL')
  const [dayFilter, setDayFilter] = useState('')
  const [classFilter, setClassFilter] = useState('')
  const [yearFilter, setYearFilter] = useState('')
  const [statusFilter, setStatusFilter] = useState('')

  const [showForm, setShowForm] = useState(false)
  const [editingId, setEditingId] = useState(null)
  const [form, setForm] = useState(emptyForm)
  const [saving, setSaving] = useState(false)
  const [labModal, setLabModal] = useState(null)
  const [confirmModal, setConfirmModal] = useState(null)

  async function load({ silent = false } = {}) {
    if (!silent) setLoading(true)
    setError('')
    if (isAdmin) setFacultiesLoading(true)
    try {
      const listPromise = isAdmin
        ? timetableService.list()
        : isFaculty
          ? timetableService.mine()
          : timetableService.myStudentTimetable()

      const [tt, cls, fac] = await Promise.all([
        listPromise,
        isAdmin ? classService.list() : isFaculty ? classService.mine() : Promise.resolve([]),
        isAdmin ? facultyService.list() : Promise.resolve([]),
      ])
      let schedule = Array.isArray(tt) ? tt : []
      if (isStudent) {
        const d = new Date(); const date = `${d.getFullYear()}-${String(d.getMonth()+1).padStart(2,'0')}-${String(d.getDate()).padStart(2,'0')}`
        try { const updates = await timetableService.studentUpdates(date); const byId = new Map(updates.map(x => [x.entryId, x])); schedule = schedule.map(item => { const x = byId.get(item.id); return x ? { ...item, facultyConfirmationStatus: x.status, confirmedFacultyName: x.confirmedFaculty } : item }) } catch { /* timetable remains available while updates are temporarily unreachable */ }
      }
      setEntries(schedule)
      setClasses(Array.isArray(cls) ? cls : [])
      setFaculties(Array.isArray(fac) ? fac : [])
    } catch (e) {
      setError(errorMessage(e))
    } finally {
      setFacultiesLoading(false)
      if (!silent) setLoading(false)
    }
  }

  useEffect(() => {
    load()
  }, [user?.role])

  useEffect(() => {
    if (!isStudent) return undefined
    const timer = window.setInterval(() => load({ silent: true }), 30000)
    return () => window.clearInterval(timer)
  }, [isStudent, user?.role])

  const filtered = useMemo(() => {
    return entries.filter((item) => {
      if (tab === 'LABS' && !item.labAllocated) return false
      if (dayFilter && item.dayOfWeek !== dayFilter) return false
      if (classFilter && String(item.classSectionId) !== String(classFilter)) return false
      if (yearFilter && !item.academicYear.toLowerCase().includes(yearFilter.toLowerCase())) return false
      if (statusFilter === 'PUBLISHED' && !item.published) return false
      if (statusFilter === 'DRAFT' && item.published) return false
      return true
    })
  }, [entries, tab, dayFilter, classFilter, yearFilter, statusFilter])

  function openCreate(asLab = false) {
    setEditingId(null)
    setForm({ ...emptyForm, labAllocated: asLab })
    setShowForm(true)
  }

  function openEdit(item) {
    setEditingId(item.id)
    setForm({
      academicYear: item.academicYear,
      semester: String(item.semester),
      dayOfWeek: item.dayOfWeek,
      startTime: String(item.startTime).slice(0, 5),
      endTime: String(item.endTime).slice(0, 5),
      room: item.room,
      className: item.className,
      facultyId: String(item.facultyId),
      subjectName: item.subjectName,
      labAllocated: Boolean(item.labAllocated),
      batchName: item.batchName || '',
    })
    setShowForm(true)
  }

  async function handleSubmit(e) {
    e.preventDefault()
    if (!form.className.trim()) {
      toast.error('Class section is required')
      return
    }
    if (!form.subjectName.trim()) {
      toast.error('Subject is required')
      return
    }
    if (!form.facultyId) {
      toast.error('Faculty is required')
      return
    }
    if (form.startTime >= form.endTime) {
      toast.error('Start time must be earlier than end time')
      return
    }
    if (form.labAllocated && !form.batchName.trim()) {
      toast.error('Batch name is required for lab sessions')
      return
    }

    setSaving(true)
    try {
      const payload = {
        academicYear: form.academicYear.trim(),
        semester: Number(form.semester),
        dayOfWeek: form.dayOfWeek,
        startTime: form.startTime,
        endTime: form.endTime,
        room: form.room.trim(),
        className: form.className.trim(),
        facultyId: Number(form.facultyId),
        subjectName: form.subjectName.trim(),
        labAllocated: Boolean(form.labAllocated),
        batchName: form.labAllocated ? form.batchName.trim() : null,
      }
      if (editingId) {
        const updated = await timetableService.update(editingId, payload)
        if (!updated?.id) throw new Error('Update did not return a saved timetable entry.')
        toast.success('Timetable entry updated')
      } else {
        const created = await timetableService.create(payload)
        if (!created?.id) throw new Error('Save did not return a persisted timetable entry.')
        toast.success(payload.labAllocated ? 'Lab allocation & timetable saved' : 'Timetable entry created')
      }
      setShowForm(false)
      setEditingId(null)
      setForm(emptyForm)
      setDayFilter('')
      setClassFilter('')
      setYearFilter('')
      if (!payload.labAllocated && tab === 'LABS') {
        setTab('ALL')
      }
      await load({ silent: true })
    } catch (err) {
      toast.error(errorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  async function handleDelete(item) {
    if (!window.confirm(`Delete ${item.subjectName} (${item.dayOfWeek} ${String(item.startTime).slice(0, 5)})?`)) {
      return
    }
    try {
      await timetableService.remove(item.id)
      toast.success('Timetable entry deleted')
      await load()
    } catch (err) {
      toast.error(errorMessage(err))
    }
  }

  async function executeConfirmedPublication() {
    if (!confirmModal) return
    const action = confirmModal
    setConfirmModal(null)
    try {
      if (action.kind === 'ALL_DRAFTS') {
        const updated = await timetableService.publishDrafts()
        toast.success(updated.length ? `Published ${updated.length} draft entries` : 'No drafts to publish')
      } else {
        await timetableService.setPublished(action.item.id, !action.item.published)
        toast.success(action.item.published ? 'Timetable entry unpublished' : 'Timetable entry published')
      }
      await load({ silent: true })
    } catch (err) {
      toast.error(errorMessage(err))
    }
  }

  function togglePublication(item) {
    setConfirmModal({ kind: 'SINGLE', item })
  }

  function publishAllDrafts() {
    setConfirmModal({ kind: 'ALL_DRAFTS', count: entries.filter((e) => !e.published).length })
  }

  async function allocateLab(item) {
    try {
      const lab = await timetableService.autoAllocateLab(item.id)
      toast.success(`Allocated ${lab.name} (${lab.number})`)
      await load({ silent: true })
    } catch (err) {
      try {
        const options = await timetableService.labAlternatives(item.id)
        setLabModal({ entry: item, error: errorMessage(err), options })
      } catch (secondary) {
        toast.error(errorMessage(secondary))
      }
    }
  }

  async function chooseAlternativeLab(labId) {
    if (!labModal) return
    try {
      const chosen = await timetableService.allocateLab(labModal.entry.id, labId)
      toast.success(`Allocated ${chosen.name} (${chosen.number})`)
      setLabModal(null)
      await load({ silent: true })
    } catch (err) {
      toast.error(errorMessage(err))
    }
  }

  if (loading) return <Loading />
  if (error) return <ErrorState error={error} retry={load} />

  return (
    <div>
      <div className="mb-6 flex flex-wrap items-end justify-between gap-4">
        <div>
          <p className="text-xs font-bold uppercase tracking-widest text-brand">
            {isAdmin ? 'Admin workspace' : isFaculty ? 'Faculty workspace' : 'Student workspace'}
          </p>
          <h1 className="mt-1 text-3xl font-extrabold">Timetable &amp; Lab Allocation</h1>
          <p className="mt-2 text-sm muted">
            {isAdmin
              ? 'Manage class schedules, lab allocations, and detect faculty, room, or batch conflicts.'
              : isFaculty
                ? 'View your scheduled lectures and allocated lab sessions.'
                : 'View your class timetable and lab batch schedule.'}
          </p>
        </div>
        {isAdmin && (
          <div className="flex flex-wrap gap-2">
            {entries.some(e => !e.published) && (
              <button type="button" className="btn btn-quiet" onClick={publishAllDrafts}>
                Publish all drafts ({entries.filter(e => !e.published).length})
              </button>
            )}
            <button type="button" className="btn btn-quiet" onClick={() => openCreate(true)}>
              + Allocate Lab
            </button>
            <button
              type="button"
              className="btn btn-primary"
              onClick={() => (showForm ? setShowForm(false) : openCreate(false))}
            >
              {showForm ? 'Close form' : '+ Add Timetable Entry'}
            </button>
          </div>
        )}
      </div>

      {isAdmin && showForm && (
        <form onSubmit={handleSubmit} className="surface mb-6 grid gap-4 p-5 sm:grid-cols-2 lg:grid-cols-4">
          <div>
            <label className="label" htmlFor="tt-year">Academic Year</label>
            <input
              id="tt-year"
              className="field"
              placeholder="2026-2027"
              pattern="\d{4}-\d{4}"
              required
              value={form.academicYear}
              onChange={(e) => setForm({ ...form, academicYear: e.target.value })}
            />
          </div>
          <div>
            <label className="label" htmlFor="tt-sem">Semester</label>
            <input
              id="tt-sem"
              className="field"
              type="number"
              min="1"
              max="8"
              required
              value={form.semester}
              onChange={(e) => setForm({ ...form, semester: e.target.value })}
            />
          </div>
          <div>
            <label className="label" htmlFor="tt-day">Day of Week</label>
            <select
              id="tt-day"
              className="field"
              value={form.dayOfWeek}
              onChange={(e) => setForm({ ...form, dayOfWeek: e.target.value })}
            >
              {DAYS.map((d) => (
                <option key={d} value={d}>{d}</option>
              ))}
            </select>
          </div>
          <div>
            <label className="label" htmlFor="tt-room">Room / Lab</label>
            <input
              id="tt-room"
              className="field"
              placeholder="e.g. Lab-201 or Room-105"
              maxLength={80}
              required
              value={form.room}
              onChange={(e) => setForm({ ...form, room: e.target.value })}
            />
          </div>
          <div>
            <label className="label" htmlFor="tt-start">Start Time</label>
            <input
              id="tt-start"
              className="field"
              type="time"
              required
              value={form.startTime}
              onChange={(e) => setForm({ ...form, startTime: e.target.value })}
            />
          </div>
          <div>
            <label className="label" htmlFor="tt-end">End Time</label>
            <input
              id="tt-end"
              className="field"
              type="time"
              required
              value={form.endTime}
              onChange={(e) => setForm({ ...form, endTime: e.target.value })}
            />
          </div>
          <div>
            <label className="label" htmlFor="tt-class">Class Section</label>
            <input
              id="tt-class"
              className="field"
              placeholder="e.g. CI-1 or CS-A"
              maxLength={30}
              required
              value={form.className}
              onChange={(e) => setForm({ ...form, className: e.target.value })}
            />
          </div>
          <div>
            <label className="label" htmlFor="tt-faculty">Faculty</label>
            <select
              id="tt-faculty"
              className="field"
              required
              disabled={facultiesLoading}
              value={form.facultyId}
              onChange={(e) => setForm({ ...form, facultyId: e.target.value })}
            >
              <option value="">{facultiesLoading ? 'Loading faculty…' : 'Select faculty…'}</option>
              {faculties.map((f) => (
                <option key={f.id} value={f.id}>
                  {f.fullName} ({f.employeeId})
                </option>
              ))}
            </select>
          </div>
          <div>
            <label className="label" htmlFor="tt-subject">Subject</label>
            <input
              id="tt-subject"
              className="field"
              placeholder="e.g. Data Structures"
              maxLength={150}
              required
              value={form.subjectName}
              onChange={(e) => setForm({ ...form, subjectName: e.target.value })}
            />
          </div>
          <div className="flex items-center gap-2 pt-6">
            <input
              id="tt-lab"
              type="checkbox"
              className="h-4 w-4"
              checked={form.labAllocated}
              onChange={(e) => setForm({ ...form, labAllocated: e.target.checked })}
            />
            <label htmlFor="tt-lab" className="text-sm font-semibold">
              Allocate as Lab Session
            </label>
          </div>
          {form.labAllocated && (
            <div>
              <label className="label" htmlFor="tt-batch">Lab Batch Name</label>
              <input
                id="tt-batch"
                className="field"
                placeholder="e.g. Batch A"
                maxLength={30}
                required
                value={form.batchName}
                onChange={(e) => setForm({ ...form, batchName: e.target.value })}
              />
            </div>
          )}
          <div className="flex items-end gap-2 sm:col-span-2 lg:col-span-1">
            <button type="submit" disabled={saving} className="btn btn-primary w-full">
              {saving ? 'Saving…' : editingId ? 'Update Entry' : 'Save Entry'}
            </button>
          </div>
        </form>
      )}

      <div className="surface mb-5 flex flex-wrap items-center justify-between gap-3 p-4">
        <div className="flex gap-2">
          <button
            type="button"
            className={`btn ${tab === 'ALL' ? 'btn-primary' : 'btn-quiet'}`}
            onClick={() => setTab('ALL')}
          >
            All Timetable ({entries.length})
          </button>
          <button
            type="button"
            className={`btn ${tab === 'LABS' ? 'btn-primary' : 'btn-quiet'}`}
            onClick={() => setTab('LABS')}
          >
            Lab Allocations ({entries.filter((e) => e.labAllocated).length})
          </button>
        </div>
        <div className="flex flex-wrap gap-2">
          <select className="field" value={dayFilter} onChange={(e) => setDayFilter(e.target.value)}>
            <option value="">All Days</option>
            {DAYS.map((d) => (
              <option key={d} value={d}>{d}</option>
            ))}
          </select>
          {classes.length > 0 && (
            <select className="field" value={classFilter} onChange={(e) => setClassFilter(e.target.value)}>
              <option value="">All Classes</option>
              {classes.map((c) => (
                <option key={c.id} value={c.id}>{c.className}</option>
              ))}
            </select>
          )}
          <input
            className="field w-32"
            autoComplete="off"
            placeholder="Year (2026-2027)"
            value={yearFilter}
            onChange={(e) => setYearFilter(e.target.value)}
          />
          {isAdmin && (
            <select className="field" value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)}>
              <option value="">All Statuses</option>
              <option value="PUBLISHED">Published</option>
              <option value="DRAFT">Draft</option>
            </select>
          )}
          {(dayFilter || classFilter || yearFilter || statusFilter) && (
            <button
              type="button"
              className="btn btn-quiet"
              onClick={() => {
                setDayFilter('')
                setClassFilter('')
                setYearFilter('')
                setStatusFilter('')
              }}
            >
              Clear filters
            </button>
          )}
        </div>
      </div>

      {filtered.length === 0 ? (
        <Empty
          title={tab === 'LABS' ? 'No lab allocations found' : 'No timetable entries found'}
          detail={
            isAdmin
              ? 'Use Add Timetable Entry or Allocate Lab to create a schedule.'
              : isStudent && !studentProfile
                ? 'Your student profile or class assignment is not linked yet. Ask an administrator to assign your account to a class.'
                : 'No scheduled sessions match your current filter.'
          }
        />
      ) : (
        <div className="surface overflow-hidden">
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Day</th>
                  <th>Time</th>
                  <th>Class</th>
                  <th>Subject</th>
                  <th>Faculty</th>
                  <th>Room / Lab</th>
                  <th>Type / Batch</th>
                  {isAdmin && <th>Status</th>}
                  {isAdmin && <th>Actions</th>}
                </tr>
              </thead>
              <tbody>
                {filtered.map((item) => (
                  <tr key={item.id}>
                    <td className="font-semibold">{item.dayOfWeek}</td>
                    <td>{String(item.startTime).slice(0, 5)} – {String(item.endTime).slice(0, 5)}</td>
                    <td>{item.className} (Sem {item.semester})</td>
                    <td>{item.subjectCode} · {item.subjectName}</td>
                    <td>{item.facultyName}{isStudent && item.facultyConfirmationStatus && <div className="mt-1 text-xs muted">Confirmed: {item.confirmedFacultyName || 'Awaiting response'} · {item.facultyConfirmationStatus}</div>}</td>
                    <td>{item.room}</td>
                    <td>
                      {item.labAllocated ? (
                        <span className="badge badge-green">Lab · {item.batchName}</span>
                      ) : (
                        <span className="badge badge-gray">Lecture</span>
                      )}
                    </td>
                    {isAdmin && (
                      <td>
                        <span className={`badge ${item.published ? 'badge-green' : 'badge-yellow'}`}>
                          {item.published ? 'Published' : 'Draft'}
                        </span>
                        {item.published && item.publishedBy && (
                          <div className="mt-1 text-[11px] muted">
                            by {item.publishedBy}
                            {item.publishedAt ? ` · ${new Date(item.publishedAt).toLocaleDateString()}` : ''}
                          </div>
                        )}
                      </td>
                    )}
                    {isAdmin && (
                      <td>
                        <div className="flex flex-wrap gap-2">
                          <button type="button" className="btn btn-quiet" onClick={() => openEdit(item)}>
                            Edit
                          </button>
                          {(item.labAllocated || item.subjectType === 'PRACTICAL') && <button type="button" className="btn btn-quiet" onClick={() => allocateLab(item)}>Allocate lab</button>}
                          <button type="button" className="btn btn-quiet" onClick={() => togglePublication(item)}>{item.published ? 'Unpublish' : 'Publish'}</button>
                          <button type="button" className="btn btn-quiet text-red-700" onClick={() => handleDelete(item)}>
                            Delete
                          </button>
                        </div>
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {labModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/40 p-4" onMouseDown={e => e.target === e.currentTarget && setLabModal(null)}>
          <div className="max-h-[85vh] w-full max-w-xl overflow-auto rounded-2xl bg-white p-6 shadow-2xl">
            <div className="mb-4 flex items-center justify-between">
              <h2 className="text-lg font-bold">Select lab for {labModal.entry.subjectName} ({labModal.entry.className})</h2>
              <button type="button" className="btn btn-quiet" onClick={() => setLabModal(null)}>Close</button>
            </div>
            <p className="mb-4 rounded-lg bg-amber-50 p-3 text-sm text-amber-900">{labModal.error}</p>
            {labModal.options.length === 0 ? (
              <p className="text-sm muted">No labs are configured yet. Add labs on the Lab Availability page.</p>
            ) : (
              <div className="space-y-2">
                {labModal.options.map(opt => (
                  <div key={opt.id} className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-200 p-3">
                    <div>
                      <div className="font-semibold">{opt.name} ({opt.number})</div>
                      <div className="text-xs muted">
                        {opt.location} · Capacity {opt.capacity} vs class strength {opt.classStrength}
                      </div>
                      {!opt.suitable && opt.reason && (
                        <div className="mt-1 text-xs text-red-700">{opt.reason}</div>
                      )}
                    </div>
                    <button
                      type="button"
                      className="btn btn-primary"
                      disabled={!opt.suitable}
                      onClick={() => chooseAlternativeLab(opt.id)}
                    >
                      {opt.suitable ? 'Allocate' : 'Unavailable'}
                    </button>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}

      {confirmModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/40 p-4" onMouseDown={(e) => e.target === e.currentTarget && setConfirmModal(null)}>
          <div role="dialog" aria-modal="true" className="w-full max-w-md rounded-2xl bg-white p-6 shadow-2xl">
            <h2 className="text-lg font-bold text-ink">
              {confirmModal.kind === 'ALL_DRAFTS'
                ? 'Confirm Publish All Drafts'
                : confirmModal.item.published
                  ? 'Confirm Unpublish Entry'
                  : 'Confirm Publish Entry'}
            </h2>
            <p className="mt-2 text-sm text-slate-600">
              {confirmModal.kind === 'ALL_DRAFTS'
                ? `Publish ${confirmModal.count} draft timetable entry(s)? Assigned faculty will be notified and students will see the updated schedule.`
                : confirmModal.item.published
                  ? `Unpublish ${confirmModal.item.subjectName} (${confirmModal.item.className})? It will be hidden from students and the assigned faculty will be notified.`
                  : `Publish ${confirmModal.item.subjectName} (${confirmModal.item.className})? Assigned faculty will receive a notification.`}
            </p>
            <div className="mt-5 flex justify-end gap-2">
              <button type="button" className="btn btn-quiet" onClick={() => setConfirmModal(null)}>Cancel</button>
              <button type="button" className="btn btn-primary" onClick={executeConfirmedPublication}>Confirm</button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
