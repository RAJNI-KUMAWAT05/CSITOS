import {api} from './api'
export const facultyService={getMyProfile:async()=>(await api.get('/api/faculty/me')).data,list:async()=>(await api.get('/api/faculty')).data,get:async id=>(await api.get(`/api/faculty/${id}`)).data,create:async d=>(await api.post('/api/faculty',d)).data,update:async(id,d)=>(await api.put(`/api/faculty/${id}`,d)).data,remove:async id=>api.delete(`/api/faculty/${id}`)}
