import {api} from './api'
export const authService={login:async data=>(await api.post('/api/auth/login',data)).data,register:async data=>(await api.post('/api/auth/register',data)).data}
