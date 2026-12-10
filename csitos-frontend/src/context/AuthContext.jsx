import {createContext,useContext,useEffect,useMemo,useState} from 'react'
import {authService} from '../services/authService'
import {studentService} from '../services/studentService'
import {facultyService} from '../services/facultyService'
import {errorMessage} from '../services/api'

const AuthContext=createContext(null)
const allowedRoles=['STUDENT','FACULTY','ADMIN']

function readStoredUser(){
 if(!localStorage.getItem('csitos_token')){localStorage.removeItem('csitos_user');return null}
 try{
  const stored=JSON.parse(localStorage.getItem('csitos_user'))
  const role=String(stored?.role||'').toUpperCase()
  if(stored&&allowedRoles.includes(role))return {...stored,role}
  localStorage.removeItem('csitos_token');localStorage.removeItem('csitos_user');return null
 }catch{return null}
}

function profileErrorMessage(error,label){
 return `${label} could not be loaded. ${errorMessage(error)}`
}

export function AuthProvider({children}){
 const [user,setUser]=useState(readStoredUser)
 const [authReady,setAuthReady]=useState(false)
 const [studentProfile,setStudentProfile]=useState(null)
 const [facultyProfile,setFacultyProfile]=useState(null)
 const [profileLoading,setProfileLoading]=useState(false)
 const [profileError,setProfileError]=useState('')

 const loadStudentProfile=async()=>{
  setProfileLoading(true);setProfileError('')
  try{const profile=await studentService.getMyProfile();setStudentProfile(profile);return profile}
  catch(error){setStudentProfile(null);setProfileError(profileErrorMessage(error,'Student profile'));throw error}
  finally{setProfileLoading(false)}
 }
 const loadFacultyProfile=async()=>{
  setProfileLoading(true);setProfileError('')
  try{const profile=await facultyService.getMyProfile();setFacultyProfile(profile);return profile}
  catch(error){setFacultyProfile(null);setProfileError(profileErrorMessage(error,'Faculty profile'));throw error}
  finally{setProfileLoading(false)}
 }

 useEffect(()=>{
  if(user?.role==='STUDENT'&&localStorage.getItem('csitos_token'))loadStudentProfile().catch(()=>{})
  if(user?.role==='FACULTY'&&localStorage.getItem('csitos_token'))loadFacultyProfile().catch(()=>{})
  setAuthReady(true)
 },[])
 useEffect(()=>{
  const clear=()=>{localStorage.removeItem('csitos_user');setUser(null);setStudentProfile(null);setFacultyProfile(null);setProfileError('')}
  window.addEventListener('csitos:unauthorized',clear)
  return()=>window.removeEventListener('csitos:unauthorized',clear)
 },[])

 const login=async(data,selectedRole)=>{
  const response=await authService.login(data)
  const actualRole=String(response?.role||'').toUpperCase()
  if(!response?.token)throw new Error('The login response did not include an authentication token.')
  if(!allowedRoles.includes(actualRole))throw new Error('The server returned an unsupported account role.')
  if(actualRole!==selectedRole){localStorage.removeItem('csitos_token');localStorage.removeItem('csitos_user');setUser(null);setStudentProfile(null);setFacultyProfile(null);throw new Error(`This account is registered as ${actualRole}, not ${selectedRole}. Choose the matching login portal.`)}
  const authenticatedUser={id:response.id,fullName:response.fullName,email:response.email,role:actualRole}
  localStorage.setItem('csitos_token',response.token)
  localStorage.setItem('csitos_user',JSON.stringify(authenticatedUser))
  setUser(authenticatedUser);setStudentProfile(null);setFacultyProfile(null);setProfileError('');setAuthReady(true)
  if(actualRole==='STUDENT')loadStudentProfile().catch(()=>{})
  if(actualRole==='FACULTY')loadFacultyProfile().catch(()=>{})
  return authenticatedUser
 }
 const register=async data=>authService.register(data)
 const logout=()=>{localStorage.removeItem('csitos_token');localStorage.removeItem('csitos_user');setUser(null);setStudentProfile(null);setFacultyProfile(null);setProfileError('');setAuthReady(true)}
 const value=useMemo(()=>({user,authReady,studentProfile,facultyProfile,profileLoading,profileError,loadStudentProfile,loadFacultyProfile,login,register,logout}),[user,authReady,studentProfile,facultyProfile,profileLoading,profileError])
 return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
export const useAuth=()=>useContext(AuthContext)
