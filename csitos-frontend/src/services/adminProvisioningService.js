import {api} from './api'

export const adminProvisioningService={
 availableStudents:async()=>(await api.get('/api/admin/provisioning/student-users')).data,
 availableFaculty:async()=>(await api.get('/api/admin/provisioning/faculty-users')).data,
 createStudentAccount:async data=>(await api.post('/api/admin/provisioning/students',data)).data,
 setStudentTemporaryPassword:async(studentId,temporaryPassword)=>api.put(`/api/admin/provisioning/students/${studentId}/password`,{temporaryPassword}),
 provisionFaculty:async data=>(await api.post('/api/admin/provisioning/faculty',data)).data
}
