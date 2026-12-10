import {useState} from 'react'
import {Link,useNavigate} from 'react-router-dom'
import {GraduationCap,ArrowRight,Eye,EyeOff,LoaderCircle,UserRound,Users,ShieldCheck} from 'lucide-react'
import toast from 'react-hot-toast'
import {useAuth} from '../../context/AuthContext'
import {errorMessage} from '../../services/api'

const portals=[['STUDENT','Student',UserRound],['FACULTY','Faculty',Users],['ADMIN','Admin / HOD',ShieldCheck]]

function AuthShell({children,subtitle,description='Sign in to your CSIT department workspace.'}){
 return <div className="grid min-h-screen bg-white lg:grid-cols-[1fr_1fr]">
  <div className="relative hidden overflow-hidden bg-[#17233d] p-12 text-white lg:flex lg:flex-col lg:justify-between"><div className="absolute -right-20 -top-20 h-96 w-96 rounded-full border border-white/10"/><div className="absolute -bottom-32 -left-20 h-96 w-96 rounded-full border border-white/10"/><div className="relative flex items-center gap-3"><span className="grid h-11 w-11 place-items-center rounded-xl bg-blue-500"><GraduationCap/></span><span className="text-xl font-extrabold tracking-widest">CSITOS</span></div><div className="relative max-w-lg"><div className="mb-5 inline-flex rounded-full border border-white/15 px-3 py-1 text-xs text-blue-100">CSIT Department · Digital workspace</div><h1 className="text-5xl font-extrabold leading-tight">Your department,<br/><span className="text-blue-300">in sync.</span></h1><p className="mt-5 max-w-md leading-7 text-slate-300">A connected space for academic records, course assignments and attendance.</p></div><div className="relative text-xs text-slate-400">Computer Science and Information Technology</div></div>
  <div className="flex items-center justify-center p-6 sm:p-12"><div className="w-full max-w-[440px]"><div className="mb-8 lg:hidden"><div className="flex items-center gap-3 font-extrabold tracking-widest"><GraduationCap className="text-brand"/> CSITOS</div></div><h2 className="text-3xl font-extrabold">{subtitle}</h2><p className="mt-2 text-sm muted">{description}</p>{children}</div></div>
 </div>
}

export function Login(){
 const {login}=useAuth(),go=useNavigate(),[busy,setBusy]=useState(false),[role,setRole]=useState('STUDENT'),[passwordVisible,setPasswordVisible]=useState(false),[error,setError]=useState('')
 async function submit(event){event.preventDefault();const form=event.currentTarget;setBusy(true);setError('');try{const authenticated=await login({email:form.email.value.trim(),password:form.password.value},role);toast.success('Welcome back');go(authenticated.role==='STUDENT'?'/student/dashboard':authenticated.role==='FACULTY'?'/faculty/dashboard':'/admin/dashboard',{replace:true})}catch(exception){const message=exception?.isAxiosError||exception?.response?errorMessage(exception):(exception?.message||errorMessage(exception));setError(message);toast.error(message)}finally{setBusy(false)}}
 return <AuthShell subtitle="Welcome back"><form onSubmit={submit} className="mt-7 space-y-5">
  <fieldset><legend className="label">Choose your login portal</legend><div className="grid grid-cols-3 gap-2">{portals.map(([value,label,Icon])=><button key={value} type="button" aria-pressed={role===value} onClick={()=>{setRole(value);setError('')}} className={`rounded-xl border p-3 text-center transition ${role===value?'border-indigo-500 bg-indigo-50 text-indigo-800 ring-1 ring-indigo-500':'border-slate-200 text-slate-600 hover:bg-slate-50'}`}><Icon size={18} className="mx-auto mb-1"/><span className="text-xs font-semibold">{label}</span></button>)}</div></fieldset>
  <div><label className="label" htmlFor="login-email">Email address</label><input id="login-email" className="field" type="email" name="email" autoComplete="username" maxLength="150" required placeholder="you@college.edu"/></div>
  <div><label className="label" htmlFor="login-password">Password</label><div className="relative"><input id="login-password" className="field pr-12" type={passwordVisible?'text':'password'} name="password" autoComplete="current-password" required placeholder="Enter your password"/><button type="button" className="absolute inset-y-0 right-0 grid w-12 place-items-center text-slate-500" aria-label={passwordVisible?'Hide password':'Show password'} aria-pressed={passwordVisible} onClick={()=>setPasswordVisible(value=>!value)}>{passwordVisible?<EyeOff size={18}/>:<Eye size={18}/>}</button></div></div>
  {error&&<div role="alert" className="rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-800">{error}</div>}
  <button disabled={busy} className="btn btn-primary w-full py-3">{busy?<><LoaderCircle className="animate-spin" size={17}/> Signing in…</>:<>Sign in <ArrowRight size={16}/></>}</button>
 </form>{role==='STUDENT'&&<p className="mt-7 text-center text-sm text-slate-500">New student? <Link className="font-bold text-brand" to="/register">Create an account</Link></p>}</AuthShell>
}

export function Register(){
 const {register}=useAuth(),go=useNavigate(),[busy,setBusy]=useState(false),[passwordVisible,setPasswordVisible]=useState(false)
 async function submit(event){event.preventDefault();const form=event.currentTarget;if(form.password.value!==form.confirm.value){toast.error('Passwords do not match');return}setBusy(true);try{const response=await register({fullName:form.fullName.value.trim(),email:form.email.value.trim(),password:form.password.value});toast.success(response.message||'Student account created. Sign in to continue.');go('/login',{replace:true})}catch(exception){toast.error(errorMessage(exception))}finally{setBusy(false)}}
 return <AuthShell subtitle="Create a student account" description="Registration is available for STUDENT accounts. Faculty and Admin accounts must be provisioned by an administrator."><form onSubmit={submit} className="mt-8 space-y-4">
  <div><label className="label" htmlFor="register-name">Full name</label><input id="register-name" className="field" name="fullName" maxLength="100" autoComplete="name" required placeholder="Your full name"/></div>
  <div><label className="label" htmlFor="register-email">Email address</label><input id="register-email" className="field" type="email" name="email" maxLength="150" autoComplete="email" required placeholder="you@college.edu"/></div>
  <div><label className="label" htmlFor="register-password">Password</label><div className="relative"><input id="register-password" className="field pr-12" type={passwordVisible?'text':'password'} name="password" minLength="8" autoComplete="new-password" required placeholder="At least 8 characters"/><button type="button" className="absolute inset-y-0 right-0 grid w-12 place-items-center text-slate-500" aria-label={passwordVisible?'Hide password':'Show password'} onClick={()=>setPasswordVisible(value=>!value)}>{passwordVisible?<EyeOff size={18}/>:<Eye size={18}/>}</button></div></div>
  <div><label className="label" htmlFor="register-confirm">Confirm password</label><input id="register-confirm" className="field" type={passwordVisible?'text':'password'} name="confirm" autoComplete="new-password" required placeholder="Repeat your password"/></div>
  <button disabled={busy} className="btn btn-primary w-full py-3">{busy?<><LoaderCircle className="animate-spin" size={17}/> Creating account…</>:<>Register as student <ArrowRight size={16}/></>}</button>
 </form><p className="mt-6 text-center text-xs leading-5 text-slate-400">A department administrator must link your account to an academic profile.</p><p className="mt-4 text-center text-sm text-slate-500">Already registered? <Link className="font-bold text-brand" to="/login">Sign in</Link></p></AuthShell>
}
