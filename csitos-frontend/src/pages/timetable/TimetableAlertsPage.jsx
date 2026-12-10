import { useEffect, useState } from 'react'
import toast from 'react-hot-toast'
import { api, errorMessage } from '../../services/api'
import { notificationService } from '../../services/notificationService'
import { Empty, Loading } from '../../components/common/States'

export default function TimetableAlertsPage() {
  const [data, setData] = useState(null)
  const [faculty, setFaculty] = useState([])
  const [selection, setSelection] = useState({})
  const [reason, setReason] = useState({})
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(true)
  const load = async () => { try { setData(await notificationService.adminTimetableSummary()); setError('') } catch (e) { setError(errorMessage(e)) } finally { setBusy(false) } }
  useEffect(() => { load(); api.get('/api/faculty').then(r => setFaculty(r.data || [])).catch(e => setError(errorMessage(e))); const timer = setInterval(load, 30000); return () => clearInterval(timer) }, [])
  const reassign = async req => { try { await notificationService.reassignSubstitute(req.requestId, { substituteFacultyId: Number(selection[`request-${req.requestId}`]), reason: reason[`request-${req.requestId}`] || null }); toast.success('Substitute reassigned'); await load() } catch (e) { setError(errorMessage(e)) } }
  const assignPending = async item => { const key = `entry-${item.entryId}`; try { await notificationService.assignPendingClass({ entryId: item.entryId, classDate: item.date, substituteFacultyId: Number(selection[key]), reason: reason[key] || null }); toast.success('Substitute request sent'); await load() } catch (e) { setError(errorMessage(e)) } }
  const failed = [...(data?.rejectedRequests || []), ...(data?.timedOutRequests || [])]
  const canReassign = [...(data?.pendingSubstituteRequests || []), ...failed]
  const facultySelect = (key) => <select className="field mt-1" value={selection[key] || ''} onChange={e => setSelection(s => ({ ...s, [key]: e.target.value }))}><option value="">Select faculty</option>{faculty.map(f => <option value={f.id} key={f.id}>{f.fullName}</option>)}</select>
  const reasonInput = key => <input className="field mt-1" value={reason[key] || ''} onChange={e => setReason(r => ({ ...r, [key]: e.target.value }))} />
  return <div className="space-y-5">
    <div><h1 className="text-2xl font-bold text-ink">Timetable response dashboard</h1><p className="mt-1 text-sm muted">Pending confirmations and substitute assignments refresh every 30 seconds.</p></div>
    {error && <div role="alert" className="rounded-xl bg-red-50 p-3 text-sm text-red-800">{error}</div>}
    {busy ? <Loading /> : !data ? <Empty title="Could not load timetable alerts" detail="Refresh the page to retry." /> : <>
      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">{[['Pending confirmations', data.pendingFacultyConfirmations?.length || 0], ['Substitute responses pending', data.pendingSubstituteRequests?.length || 0], ['Rejected', data.rejectedRequests?.length || 0], ['Timed out', data.timedOutRequests?.length || 0]].map(([title, value]) => <div className="surface p-4" key={title}><div className="text-sm muted">{title}</div><div className="mt-1 text-2xl font-bold">{value}</div></div>)}</div>
      <section className="surface p-5"><h2 className="font-bold">Pending faculty confirmations</h2>{!data.pendingFacultyConfirmations?.length ? <p className="mt-3 text-sm muted">No upcoming confirmations are pending today.</p> : <div className="mt-3 space-y-3">{data.pendingFacultyConfirmations.map(x => { const key = `entry-${x.entryId}`; return <article className="rounded-xl border border-slate-100 p-4" key={x.entryId}><strong>{x.subject} · {x.className}</strong><p className="text-sm muted">{x.date} {String(x.startTime).slice(0, 5)} · {x.faculty}</p><div className="mt-3 flex flex-wrap items-end gap-2"><label className="text-sm">Assign substitute{facultySelect(key)}</label><label className="text-sm">Reason{reasonInput(key)}</label><button className="btn btn-primary" disabled={!selection[key]} onClick={() => assignPending(x)}>Send request</button></div></article> })}</div>}</section>
      <section className="surface p-5"><h2 className="font-bold">Substitute requests awaiting response</h2>{!data.pendingSubstituteRequests?.length ? <p className="mt-3 text-sm muted">No substitute responses pending.</p> : <ul className="mt-3 divide-y">{data.pendingSubstituteRequests.map(x => <li className="py-3 text-sm" key={x.requestId}><strong>{x.subject} · {x.className}</strong><div className="muted">{x.classDate} {String(x.startTime).slice(0, 5)}–{String(x.endTime).slice(0, 5)} · {x.originalFaculty} → {x.substituteFaculty} · {x.status}</div></li>)}</ul>}</section>
      <section className="surface p-5"><h2 className="font-bold">Resolve substitute assignments</h2>{!canReassign.length ? <p className="mt-3 text-sm muted">No pending, rejected, or timed out requests need action.</p> : <div className="mt-3 space-y-3">{canReassign.map(x => { const key = `request-${x.requestId}`; return <article className="rounded-xl border border-amber-200 bg-amber-50/50 p-4" key={x.requestId}><strong>{x.subject} · {x.className} · {x.status}</strong><div className="text-sm muted">{x.classDate} {String(x.startTime).slice(0, 5)}–{String(x.endTime).slice(0, 5)} · Original: {x.originalFaculty} · Substitute: {x.substituteFaculty}</div><div className="mt-3 flex flex-wrap items-end gap-2"><label className="text-sm">Assign another faculty{facultySelect(key)}</label><label className="text-sm">Reason{reasonInput(key)}</label><button className="btn btn-primary" disabled={!selection[key]} onClick={() => reassign(x)}>Send request</button></div></article> })}</div>}</section>
    </>}
  </div>
}
