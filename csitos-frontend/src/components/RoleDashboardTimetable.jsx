import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import toast from 'react-hot-toast'
import { timetableService } from '../services/timetableService'
import { errorMessage } from '../services/api'
import { Empty, Loading } from './common/States'

function localDateIso() {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

const statusBadgeClass = (status) => {
  if (status === 'CONFIRMED' || status === 'SUBSTITUTE_CONFIRMED' || status === 'ACCEPTED') return 'badge-green'
  if (status === 'SUBSTITUTE_PENDING' || status === 'PENDING') return 'badge-yellow'
  if (status === 'SUBSTITUTE_REJECTED' || status === 'SUBSTITUTE_TIMED_OUT' || status === 'REJECTED') return 'badge-red'
  return 'badge-gray'
}

export default function RoleDashboardTimetable({ role }) {
  const isFaculty = role === 'FACULTY'
  const isStudent = role === 'STUDENT'
  const today = localDateIso()

  const [entries, setEntries] = useState([])
  const [todayUpdates, setTodayUpdates] = useState([])
  const [subRequests, setSubRequests] = useState([])
  const [candidates, setCandidates] = useState({})
  const [selectedSub, setSelectedSub] = useState({})
  const [subReason, setSubReason] = useState({})
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [busyId, setBusyId] = useState(null)

  const load = async ({ silent = false } = {}) => {
    if (!silent) setLoading(true)
    setError('')
    try {
      if (isFaculty) {
        const [mine, avail, reqs] = await Promise.all([
          timetableService.mine(),
          timetableService.myAvailability(today),
          timetableService.mySubstituteRequests(),
        ])
        setEntries(Array.isArray(mine) ? mine : [])
        setTodayUpdates(Array.isArray(avail) ? avail : [])
        setSubRequests(Array.isArray(reqs) ? reqs : [])
      } else if (isStudent) {
        const [tt, updates] = await Promise.all([
          timetableService.myStudentTimetable(),
          timetableService.studentUpdates(today).catch(() => []),
        ])
        setEntries(Array.isArray(tt) ? tt : [])
        setTodayUpdates(Array.isArray(updates) ? updates : [])
      }
    } catch (e) {
      setError(errorMessage(e))
    } finally {
      if (!silent) setLoading(false)
    }
  }

  useEffect(() => {
    if (isFaculty || isStudent) {
      load()
      const timer = window.setInterval(() => load({ silent: true }), 30000)
      return () => window.clearInterval(timer)
    }
    return undefined
  }, [role])

  const loadCandidates = async (entryId) => {
    try {
      const list = await timetableService.substitutionCandidates(entryId, today)
      setCandidates((prev) => ({ ...prev, [entryId]: list || [] }))
    } catch (e) {
      toast.error(errorMessage(e))
    }
  }

  const confirmClass = async (entryId) => {
    setBusyId(entryId)
    try {
      await timetableService.respondAvailability(entryId, { classDate: today })
      toast.success('Class confirmation saved')
      await load({ silent: true })
    } catch (e) {
      toast.error(errorMessage(e))
    } finally {
      setBusyId(null)
    }
  }

  const requestSubstitute = async (entryId) => {
    const subId = selectedSub[entryId]
    if (!subId) return
    setBusyId(entryId)
    try {
      await timetableService.respondAvailability(entryId, {
        classDate: today,
        substituteFacultyId: Number(subId),
        reason: subReason[entryId] || null,
      })
      toast.success('Substitute request sent')
      await load({ silent: true })
    } catch (e) {
      toast.error(errorMessage(e))
    } finally {
      setBusyId(null)
    }
  }

  const decideSub = async (requestId, accepted) => {
    setBusyId(`req-${requestId}`)
    try {
      await timetableService.decideSubstitution(requestId, accepted)
      toast.success(accepted ? 'Substitute assignment accepted' : 'Substitute request rejected')
      await load({ silent: true })
    } catch (e) {
      toast.error(errorMessage(e))
    } finally {
      setBusyId(null)
    }
  }

  if (!isFaculty && !isStudent) return null
  if (loading) return <div className="mt-6"><Loading /></div>

  const updatesByEntryId = new Map(todayUpdates.map((u) => [u.entryId, u]))

  return (
    <div className="mt-6 space-y-6">
      {error && (
        <div role="alert" className="rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-800">
          {error}
        </div>
      )}

      {isFaculty && (
        <>
          <section className="surface p-6">
            <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
              <div>
                <h2 className="font-bold">Today’s Upcoming Classes ({today})</h2>
                <p className="text-xs muted">Confirm your scheduled session or request an available substitute.</p>
              </div>
              <Link to="/class-responses" className="text-sm font-semibold text-brand hover:underline">
                Open Class Availability →
              </Link>
            </div>
            {todayUpdates.length === 0 ? (
              <p className="text-sm muted">No published classes scheduled for today.</p>
            ) : (
              <div className="grid gap-3 md:grid-cols-2">
                {todayUpdates.map((c) => (
                  <article key={c.entryId} className="rounded-xl border border-slate-200 p-4">
                    <div className="flex flex-wrap items-start justify-between gap-2">
                      <div>
                        <div className="font-bold text-ink">{c.subject} · {c.className}</div>
                        <div className="mt-1 text-xs muted">
                          {String(c.startTime).slice(0, 5)}–{String(c.endTime).slice(0, 5)} · {c.room}
                        </div>
                        {c.confirmedFaculty && (
                          <div className="mt-1 text-xs font-medium text-emerald-700">
                            Confirmed Faculty: {c.confirmedFaculty}
                          </div>
                        )}
                      </div>
                      <span className={`badge ${statusBadgeClass(c.status)}`}>{c.status}</span>
                    </div>

                    {['PENDING', 'SUBSTITUTE_REJECTED', 'SUBSTITUTE_TIMED_OUT'].includes(c.status) && (
                      <div className="mt-3 flex flex-wrap gap-2">
                        <button
                          type="button"
                          disabled={busyId === c.entryId}
                          onClick={() => confirmClass(c.entryId)}
                          className="btn btn-primary text-xs"
                        >
                          I will take the class
                        </button>
                        <button
                          type="button"
                          onClick={() => loadCandidates(c.entryId)}
                          className="btn btn-quiet text-xs"
                        >
                          Find substitute
                        </button>
                      </div>
                    )}

                    {candidates[c.entryId] && (
                      <div className="mt-3 flex flex-wrap items-end gap-2 rounded-lg bg-slate-50 p-3">
                        <label className="text-xs font-semibold">
                          Substitute faculty
                          <select
                            className="field mt-1"
                            value={selectedSub[c.entryId] || ''}
                            onChange={(e) => setSelectedSub((p) => ({ ...p, [c.entryId]: e.target.value }))}
                          >
                            <option value="">Select faculty</option>
                            {candidates[c.entryId].map((f) => (
                              <option key={f.id} value={f.id}>
                                {f.name}{f.specialization ? ` · ${f.specialization}` : ''}
                              </option>
                            ))}
                          </select>
                        </label>
                        <label className="text-xs font-semibold">
                          Reason (optional)
                          <input
                            className="field mt-1"
                            value={subReason[c.entryId] || ''}
                            onChange={(e) => setSubReason((p) => ({ ...p, [c.entryId]: e.target.value }))}
                          />
                        </label>
                        <button
                          type="button"
                          disabled={!selectedSub[c.entryId] || busyId === c.entryId}
                          onClick={() => requestSubstitute(c.entryId)}
                          className="btn btn-primary text-xs"
                        >
                          Request substitute
                        </button>
                      </div>
                    )}
                  </article>
                ))}
              </div>
            )}
          </section>

          {subRequests.length > 0 && (
            <section className="surface p-6">
              <h2 className="mb-3 font-bold">Incoming Substitute Requests</h2>
              <div className="space-y-3">
                {subRequests.map((r) => (
                  <div key={r.requestId} className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-200 p-4">
                    <div>
                      <div className="font-semibold">{r.subject} · {r.className}</div>
                      <div className="text-xs muted">
                        {r.date} · {String(r.startTime).slice(0, 5)}–{String(r.endTime).slice(0, 5)} · {r.room} · Requested by {r.requester}
                      </div>
                      {r.reason && <div className="mt-1 text-xs">Reason: {r.reason}</div>}
                    </div>
                    <div className="flex items-center gap-2">
                      <span className={`badge ${statusBadgeClass(r.requestStatus)}`}>{r.requestStatus}</span>
                      {r.requestStatus === 'PENDING' && (
                        <>
                          <button
                            type="button"
                            disabled={busyId === `req-${r.requestId}`}
                            onClick={() => decideSub(r.requestId, true)}
                            className="btn btn-primary text-xs"
                          >
                            Accept
                          </button>
                          <button
                            type="button"
                            disabled={busyId === `req-${r.requestId}`}
                            onClick={() => decideSub(r.requestId, false)}
                            className="btn btn-quiet text-xs"
                          >
                            Reject
                          </button>
                        </>
                      )}
                    </div>
                  </div>
                ))}
              </div>
            </section>
          )}
        </>
      )}

      {isStudent && todayUpdates.length > 0 && (
        <section className="surface p-6">
          <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
            <div>
              <h2 className="font-bold">Today’s Classes &amp; Faculty Updates ({today})</h2>
              <p className="text-xs muted">Live confirmation and substitute status for today’s sessions.</p>
            </div>
            <Link to="/timetable" className="text-sm font-semibold text-brand hover:underline">
              Full Timetable →
            </Link>
          </div>
          <div className="grid gap-3 md:grid-cols-2">
            {todayUpdates.map((u) => (
              <div key={u.entryId} className="rounded-xl border border-slate-200 p-4">
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <div className="font-bold text-ink">{u.subject}</div>
                    <div className="mt-1 text-xs muted">
                      {String(u.startTime).slice(0, 5)}–{String(u.endTime).slice(0, 5)} · Room/Lab: {u.room}
                    </div>
                    <div className="mt-1 text-xs">
                      Assigned: <span className="font-medium">{u.originalFaculty}</span> ·{' '}
                      Confirmed:{' '}
                      <span className="font-semibold text-emerald-700">
                        {u.confirmedFaculty || 'Awaiting confirmation'}
                      </span>
                    </div>
                  </div>
                  <span className={`badge ${statusBadgeClass(u.status)}`}>{u.status}</span>
                </div>
              </div>
            ))}
          </div>
        </section>
      )}

      <section className="surface overflow-hidden p-6">
        <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
          <div>
            <h2 className="font-bold">
              {isFaculty ? 'My Published Teaching Timetable' : 'My Published Class Timetable'}
            </h2>
            <p className="text-xs muted">
              {isFaculty
                ? 'Only published timetable classes assigned to you are listed.'
                : 'Only published classes for your class section, academic year, and semester are visible.'}
            </p>
          </div>
          <Link to="/timetable" className="text-sm font-semibold text-brand hover:underline">
            View Timetable &amp; Labs →
          </Link>
        </div>

        {entries.length === 0 ? (
          <Empty
            title="No published timetable entries yet"
            detail={
              isFaculty
                ? 'Classes will appear here once an administrator publishes your timetable.'
                : 'Your published class timetable will appear here once approved and published.'
            }
          />
        ) : (
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Day</th>
                  <th>Time</th>
                  <th>Subject</th>
                  {isFaculty && <th>Class &amp; Section</th>}
                  {isStudent && <th>Faculty</th>}
                  <th>Room / Lab</th>
                  <th>Type / Batch</th>
                </tr>
              </thead>
              <tbody>
                {entries.map((item) => {
                  const update = updatesByEntryId.get(item.id)
                  return (
                    <tr key={item.id}>
                      <td className="font-semibold">{item.dayOfWeek}</td>
                      <td>{String(item.startTime).slice(0, 5)} – {String(item.endTime).slice(0, 5)}</td>
                      <td>{item.subjectCode} · {item.subjectName}</td>
                      {isFaculty && <td>{item.className} (Sem {item.semester})</td>}
                      {isStudent && (
                        <td>
                          <div>{item.facultyName}</div>
                          {update && (
                            <div className="text-xs muted">
                              Today: {update.confirmedFaculty || 'Pending'} ({update.status})
                            </div>
                          )}
                        </td>
                      )}
                      <td>{item.room}</td>
                      <td>
                        {item.labAllocated || item.subjectType === 'PRACTICAL' ? (
                          <span className="badge badge-green">Lab{item.batchName ? ` · ${item.batchName}` : ''}</span>
                        ) : (
                          <span className="badge badge-gray">Lecture</span>
                        )}
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </div>
  )
}
