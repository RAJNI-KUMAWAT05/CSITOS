import { api } from './api'

export const timetableService = {
  list: (params) => api.get('/api/timetable', { params }).then((r) => r.data),
  labs: (params) => api.get('/api/timetable/labs', { params }).then((r) => r.data),
  mine: (params) => api.get('/api/timetable/mine', { params }).then((r) => r.data),
  myStudentTimetable: (params) => api.get('/api/timetable/students/me', { params }).then((r) => r.data),
  studentUpdates: (date) => api.get('/api/timetable/students/me/updates', { params: { date } }).then((r) => r.data),
  myAvailability: (date) => api.get('/api/timetable/availability/mine', { params: { date } }).then((r) => r.data),
  mySubstituteRequests: () => api.get('/api/timetable/substitutions/mine').then((r) => r.data),
  substitutionCandidates: (entryId, classDate) =>
    api.get('/api/timetable/substitutions/candidates', { params: { entryId, classDate } }).then((r) => r.data),
  respondAvailability: (entryId, data) => api.post(`/api/timetable/${entryId}/availability`, data).then((r) => r.data),
  decideSubstitution: (requestId, accepted) =>
    api.put(`/api/timetable/substitutions/${requestId}/decision`, { accepted }).then((r) => r.data),
  validate: (uploadId, entries) => api.post('/api/timetable/validate', { uploadId, entries }).then((r) => r.data),
  create: (data) => api.post('/api/timetable', data).then((r) => r.data),
  update: (id, data) => api.put(`/api/timetable/${id}`, data).then((r) => r.data),
  remove: (id) => api.delete(`/api/timetable/${id}`),
  setPublished: (id, published) => api.patch(`/api/timetable/${id}/publication`, { published }).then((r) => r.data),
  publishDrafts: () => api.patch('/api/timetable/publish-drafts').then((r) => r.data),
  publishUpload: (uploadId, entries) => api.post(`/api/timetable/uploads/${uploadId}/publish`, entries).then((r) => r.data),
  unpublishUpload: (uploadId) => api.patch(`/api/timetable/uploads/${uploadId}/unpublish`).then((r) => r.data),
  autoAllocateLab: (entryId) => api.post(`/api/labs/entries/${entryId}/allocate`).then((r) => r.data),
  labAlternatives: (entryId) => api.get(`/api/labs/entries/${entryId}/alternatives`).then((r) => r.data),
  allocateLab: (entryId, labId) => api.post(`/api/labs/${labId}/allocate/${entryId}`).then((r) => r.data),
}
