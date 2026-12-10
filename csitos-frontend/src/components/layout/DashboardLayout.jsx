import { useEffect, useRef, useState } from 'react'
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom'
import {
  BookOpen,
  CalendarClock,
  ChevronDown,
  ClipboardCheck,
  FileSpreadsheet,
  GraduationCap,
  History,
  Layers,
  LayoutDashboard,
  LogOut,
  Menu,
  PanelLeftClose,
  UserRound,
  Users,
  X,
} from 'lucide-react'
import { useAuth } from '../../context/AuthContext'
import SmartAssistant from '../SmartAssistant'
import NotificationBell from '../NotificationBell'

const nav = {
  ADMIN: [
    ['Dashboard', '/admin/dashboard', LayoutDashboard],
    ['Academic Overview', '/academic-overview', History],
    ['Class & Student Management', '/classes', GraduationCap],
    ['Students', '/students', GraduationCap],
    ['Faculty', '/faculty', Users],
    ['Subjects', '/subjects', BookOpen],
    ['Facultyâ€“Subject Assignments', '/faculty-subjects', Layers],
    ['Studentâ€“Semester Assignments', '/student-semesters', History],
    ['Timetable & Labs', '/timetable', CalendarClock],
    ['Lab Availability', '/labs', CalendarClock],
    ['Timetable Upload', '/timetable-upload', CalendarClock],
    ['Timetable Alerts', '/timetable-alerts', CalendarClock],
    ['Attendance Management', '/attendance', ClipboardCheck],
    ['Profile', '/profile', UserRound],
  ],
  FACULTY: [
    ['Dashboard', '/faculty/dashboard', LayoutDashboard],
    ['Class Availability', '/class-responses', CalendarClock],
    ['My Class', '/my-class', GraduationCap],
    ['Internal Marks', '/internal-marks', FileSpreadsheet],
    ['My Profile', '/profile', UserRound],
    ['Assigned Subjects', '/faculty-subjects', BookOpen],
    ['Timetable & Labs', '/timetable', CalendarClock],
    ['Lab Availability', '/labs', CalendarClock],
    ['Attendance Management', '/attendance', ClipboardCheck],
    ['Student Attendance Reports', '/attendance-reports', History],
  ],
  STUDENT: [
    ['Dashboard', '/student/dashboard', LayoutDashboard],
    ['My Internal Marks', '/my-internal-marks', FileSpreadsheet],
    ['My Profile', '/profile', UserRound],
    ['Subjects', '/subjects', BookOpen],
    ['Timetable & Labs', '/timetable', CalendarClock],
    ['Lab Availability', '/labs', CalendarClock],
    ['Academic History', '/student-semesters', History],
    ['My Attendance', '/attendance', ClipboardCheck],
  ],
}

export default function DashboardLayout() {
  const { user, logout } = useAuth()
  const [open, setOpen] = useState(false)
  const [compact, setCompact] = useState(false)
  const [headerMenuOpen, setHeaderMenuOpen] = useState(false)
  const [sidebarMenuOpen, setSidebarMenuOpen] = useState(false)

  const headerMenuRef = useRef(null)
  const sidebarMenuRef = useRef(null)

  const loc = useLocation()
  const navigate = useNavigate()
  const title = (nav[user?.role] || []).find((x) => x[1] === loc.pathname)?.[0] || 'CSITOS'

  useEffect(() => {
    setHeaderMenuOpen(false)
    setSidebarMenuOpen(false)
  }, [loc.pathname])

  useEffect(() => {
    function handleOutside(e) {
      if (headerMenuRef.current && !headerMenuRef.current.contains(e.target)) {
        setHeaderMenuOpen(false)
      }
      if (sidebarMenuRef.current && !sidebarMenuRef.current.contains(e.target)) {
        setSidebarMenuOpen(false)
      }
    }
    function handleEscape(e) {
      if (e.key === 'Escape') {
        setHeaderMenuOpen(false)
        setSidebarMenuOpen(false)
      }
    }
    document.addEventListener('mousedown', handleOutside)
    document.addEventListener('keydown', handleEscape)
    return () => {
      document.removeEventListener('mousedown', handleOutside)
      document.removeEventListener('keydown', handleEscape)
    }
  }, [])

  function handleProfileClick() {
    setHeaderMenuOpen(false)
    setSidebarMenuOpen(false)
    setOpen(false)
    navigate('/profile')
  }

  function handleSignOut() {
    setHeaderMenuOpen(false)
    setSidebarMenuOpen(false)
    setOpen(false)
    logout()
    navigate('/login', { replace: true })
  }

  return (
    <div className="min-h-screen bg-[#f5f7fb]">
      <aside
        className={`fixed inset-y-0 left-0 z-40 flex w-[258px] flex-col bg-[#17233d] px-4 py-5 transition-transform md:translate-x-0 ${
          open ? 'translate-x-0' : '-translate-x-full'
        } ${compact ? 'md:w-[82px]' : ''}`}
      >
        <div className="flex shrink-0 items-center gap-3 px-2 pb-5">
          <div className="grid h-10 w-10 shrink-0 place-items-center rounded-xl bg-blue-500 text-white">
            <GraduationCap size={23} />
          </div>
          {!compact && (
            <div className="text-white">
              <div className="font-bold tracking-wide">CSITOS</div>
              <div className="text-[10px] text-slate-400">DEPARTMENT PORTAL</div>
            </div>
          )}
          <button type="button" onClick={() => setOpen(false)} className="ml-auto text-slate-300 md:hidden">
            <X />
          </button>
        </div>

        <div className="mb-2 shrink-0 px-3 text-[10px] font-bold uppercase tracking-[.18em] text-slate-500">
          Workspace
        </div>

        <nav className="min-h-0 flex-1 space-y-1 overflow-y-auto pr-1">
          {(nav[user?.role] || []).map(([name, path, Icon]) => (
            <NavLink
              key={path}
              to={path}
              end={path === '/' || path.endsWith('/dashboard')}
              onClick={() => setOpen(false)}
              className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            >
              <Icon size={18} />
              {!compact && <span>{name}</span>}
            </NavLink>
          ))}
        </nav>

        <div ref={sidebarMenuRef} className="relative mt-3 shrink-0 border-t border-slate-700 pt-3">
          {sidebarMenuOpen && (
            <div
              role="menu"
              aria-label="Sidebar account menu"
              className="fixed bottom-20 left-4 z-50 w-56 rounded-xl border border-slate-200 bg-white p-1.5 shadow-xl"
            >
              <div className="border-b border-slate-100 px-3 py-2">
                <div className="truncate text-sm font-semibold text-ink">{user?.fullName}</div>
                <div className="text-xs muted">{user?.role}</div>
              </div>
              <button
                type="button"
                role="menuitem"
                onClick={handleProfileClick}
                className="mt-1 flex w-full items-center gap-2 rounded-lg px-3 py-2 text-left text-sm font-medium text-slate-700 hover:bg-slate-100"
              >
                <UserRound size={16} />
                My Profile
              </button>
              <button
                type="button"
                role="menuitem"
                onClick={handleSignOut}
                className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-left text-sm font-medium text-red-700 hover:bg-red-50"
              >
                <LogOut size={16} />
                Sign Out
              </button>
            </div>
          )}

          <button
            type="button"
            aria-label="Account menu"
            aria-expanded={sidebarMenuOpen}
            aria-haspopup="menu"
            onClick={() => setSidebarMenuOpen((v) => !v)}
            className="flex w-full items-center gap-3 rounded-xl bg-[#202e49] p-3 text-left transition hover:bg-[#273756]"
          >
            <div className="grid h-9 w-9 shrink-0 place-items-center rounded-full bg-indigo-400/20 font-bold text-indigo-100">
              {user?.fullName?.[0] || 'U'}
            </div>
            {!compact && (
              <div className="min-w-0 flex-1">
                <div className="truncate text-sm font-semibold text-white">{user?.fullName}</div>
                <div className="text-xs text-slate-400">{user?.role}</div>
              </div>
            )}
            {!compact && <ChevronDown size={15} className="shrink-0 text-slate-400" />}
          </button>
        </div>
      </aside>

      {open && (
        <button
          type="button"
          aria-label="Close navigation"
          className="fixed inset-0 z-30 bg-black/30 md:hidden"
          onClick={() => setOpen(false)}
        />
      )}

      <main className={`min-h-screen transition-[margin] ${compact ? 'md:ml-[82px]' : 'md:ml-[258px]'}`}>
        <header className="sticky top-0 z-20 flex h-[72px] items-center justify-between border-b border-slate-200/80 bg-white/90 px-5 backdrop-blur md:px-8">
          <div className="flex items-center gap-3">
            <button type="button" aria-label="Open navigation" onClick={() => setOpen(true)} className="text-slate-500 md:hidden">
              <Menu />
            </button>
            <button
              type="button"
              aria-label="Collapse sidebar"
              onClick={() => setCompact(!compact)}
              className="hidden text-slate-400 md:block"
            >
              <PanelLeftClose size={19} />
            </button>
            <div>
              <div className="text-xs text-slate-400">CSIT Department / {user?.role}</div>
              <div className="font-bold text-ink">{title}</div>
            </div>
          </div>

          <div className="flex items-center gap-2">
          <NotificationBell />
          <div ref={headerMenuRef} className="relative">
            <button
              type="button"
              aria-label="User profile menu"
              aria-expanded={headerMenuOpen}
              aria-haspopup="menu"
              onClick={() => setHeaderMenuOpen((v) => !v)}
              className="flex items-center gap-3 rounded-lg p-2 hover:bg-slate-50"
            >
              <div className="hidden text-right sm:block">
                <div className="text-sm font-semibold">{user?.fullName}</div>
                <div className="text-xs muted">{user?.role}</div>
              </div>
              <div className="grid h-9 w-9 place-items-center rounded-full bg-indigo-50 font-bold text-brand">
                {user?.fullName?.[0]}
              </div>
              <ChevronDown size={15} className="text-slate-400" />
            </button>

            {headerMenuOpen && (
              <div
                role="menu"
                aria-label="Header account menu"
                className="absolute right-0 top-full z-50 mt-2 w-56 rounded-xl border border-slate-200 bg-white p-1.5 shadow-xl"
              >
                <div className="border-b border-slate-100 px-3 py-2 sm:hidden">
                  <div className="truncate text-sm font-semibold text-ink">{user?.fullName}</div>
                  <div className="text-xs muted">{user?.role}</div>
                </div>
                <button
                  type="button"
                  role="menuitem"
                  onClick={handleProfileClick}
                  className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-left text-sm font-medium text-slate-700 hover:bg-slate-100"
                >
                  <UserRound size={16} />
                  My Profile
                </button>
                <button
                  type="button"
                  role="menuitem"
                  onClick={handleSignOut}
                  className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-left text-sm font-medium text-red-700 hover:bg-red-50"
                >
                  <LogOut size={16} />
                  Sign Out
                </button>
              </div>
            )}
          </div>
          </div>
        </header>

        <section className="mx-auto max-w-[1500px] p-5 md:p-8">
          <Outlet />
        </section>
      </main>
      <SmartAssistant />
    </div>
  )
}
