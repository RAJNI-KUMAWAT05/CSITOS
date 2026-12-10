import {api} from './api'

export const internalMarksService={
  assessments:async()=> (await api.get('/api/assessments')).data,
  createAssessment:async data=>(await api.post('/api/assessments',data)).data,
  marks:async id=>(await api.get(`/api/assessments/${id}/marks`)).data,
  saveMarks:async(id,marks)=>(await api.post(`/api/assessments/${id}/marks`,{marks})).data,
  publication:async(id,published)=>(await api.patch(`/api/assessments/${id}/publication`,{published})).data,
  report:async params=>(await api.get('/api/assessments/reports',{params})).data,
  myMarks:async()=>(await api.get('/api/student/internal-marks')).data
}
