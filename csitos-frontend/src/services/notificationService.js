import { api } from './api'

export const notificationService = {
  list: () => api.get('/api/notifications').then(r => r.data),
  unreadCount: () => api.get('/api/notifications/unread-count').then(r => r.data.count),
  markRead: id => api.patch(`/api/notifications/${id}/read`).then(r => r.data),
  markAllRead: () => api.patch('/api/notifications/read-all').then(r => r.data),
  adminTimetableSummary: () => api.get('/api/timetable/admin/summary').then(r => r.data),
  reassignSubstitute: (requestId, data) => api.post(`/api/timetable/admin/substitutions/${requestId}/reassign`, data).then(r => r.data),
  assignPendingClass: data => api.post('/api/timetable/admin/assignments/substitute', data).then(r => r.data),
}
