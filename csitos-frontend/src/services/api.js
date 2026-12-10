import axios from 'axios'

// VITE_API_BASE_URL is the backend origin. Accept a deployment value ending in
// `/api` as well, so paths below do not accidentally become `/api/api/...`.
const configuredBaseURL = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080'
const baseURL = configuredBaseURL.replace(/\/+$/, '').replace(/\/api$/i, '')
// Let Axios select the content type from the request body. In particular, a
// FormData request needs the browser-generated multipart boundary.
export const api = axios.create({ baseURL })
const isPublicAuthRequest=url=>/\/api\/auth\/(login|register)(\?|$)/.test(url||'')
let authFailureHandled=false

api.interceptors.request.use(config=>{
 const token=localStorage.getItem('csitos_token')
 if(token&&!isPublicAuthRequest(config.url))config.headers.Authorization=`Bearer ${token}`
 return config
})
api.interceptors.response.use(response=>{
 if(isPublicAuthRequest(response.config?.url))authFailureHandled=false
 return response
},error=>{
 const url=error.config?.url
 const token=localStorage.getItem('csitos_token')
 // Only the JWT filter's explicit marker means the bearer credential itself is
 // invalid. Endpoint-level 401s and all 403s must leave the signed-in session alone.
 const invalidBearer=String(error.response?.headers?.['x-csitos-auth-invalid']||'').toLowerCase()==='true'
 if(error.response?.status===401&&invalidBearer&&!isPublicAuthRequest(url)&&token&&!authFailureHandled){
  authFailureHandled=true
  localStorage.removeItem('csitos_token')
  localStorage.removeItem('csitos_user')
  window.dispatchEvent(new Event('csitos:unauthorized'))
 }
 return Promise.reject(error)
})

const unsafeMessage=/\b(sql|jdbc|hibernate|postgres|mysql|stack\s*trace|exception|java\.|org\.|bearer\s|jwt|token|password|credential)\b|\bat\s+\S+\(/i
const cleanMessage=value=>{
 if(typeof value!=='string')return ''
 const message=value.trim()
 if(!message||message.length>400||unsafeMessage.test(message)||/[\r\n]{2,}/.test(message))return ''
 return message
}
function validationText(errors){
 if(!errors)return ''
 if(Array.isArray(errors))return errors.map(item=>typeof item==='string'?cleanMessage(item):cleanMessage(item?.defaultMessage||item?.message)).filter(Boolean).join(' ')
 if(typeof errors==='object')return Object.entries(errors).map(([field,value])=>{const detail=Array.isArray(value)?value.map(cleanMessage).filter(Boolean).join(' '):cleanMessage(value);return detail?`${field}: ${detail}`:''}).filter(Boolean).join(' ')
 return cleanMessage(errors)
}
export function errorMessage(error){
 const status=error?.response?.status,data=error?.response?.data
 const backend=cleanMessage(data?.message)||cleanMessage(data?.detail)||cleanMessage(data?.error)||validationText(data?.validationErrors)||validationText(data?.errors)
 if(status===400)return backend||'Please check the information and try again.'
 if(status===401)return isPublicAuthRequest(error?.config?.url)?(backend||'Invalid email or password.'):'Your session is invalid or has expired. Please sign in again.'
 if(status===403)return backend||'Access denied. Your account does not have permission to perform this action.'
 if(status===404)return backend||'The requested record or resource could not be found.'
 if(status===409)return backend||'This change conflicts with existing data. Check for a duplicate record and try again.'
 if(status===422)return backend||'Some information is invalid. Review the form and try again.'
 if(status>=500)return 'The server could not complete the request. Please try again later.'
 if(!error?.response)return 'The backend server cannot be reached. Check your connection and try again.'
 return backend||'The request could not be completed. Please try again.'
}
