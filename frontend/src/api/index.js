import apiClient from './client'

export const authApi = {
  login(data) {
    return apiClient.post('/auth/login', data)
  },
  register(data) {
    return apiClient.post('/auth/register', data)
  },
  logout() {
    return apiClient.post('/auth/logout', {}, { silentError: true })
  },
  me() {
    return apiClient.get('/auth/me', { silentError: true })
  },
}

export const metaApi = {
  getChannels() {
    return apiClient.get('/channels')
  },
  getHotTags(limit = 15) {
    return apiClient.get('/tags/hot', { params: { limit } })
  },
}

export const noteApi = {
  discover(params) {
    return apiClient.get('/notes/discover', { params })
  },
  following(params) {
    return apiClient.get('/notes/following', { params })
  },
  hot(limit = 20) {
    return apiClient.get('/notes/hot', { params: { limit } })
  },
  getDetail(id) {
    return apiClient.get(`/notes/${id}`)
  },
  create(data) {
    return apiClient.post('/notes', data)
  },
  update(id, data) {
    return apiClient.put(`/notes/${id}`, data)
  },
  remove(id) {
    return apiClient.delete(`/notes/${id}`)
  },
  like(id) {
    return apiClient.post(`/notes/${id}/like`)
  },
  unlike(id) {
    return apiClient.delete(`/notes/${id}/like`)
  },
  bookmark(id) {
    return apiClient.post(`/notes/${id}/bookmark`)
  },
  unbookmark(id) {
    return apiClient.delete(`/notes/${id}/bookmark`)
  },
  getComments(id, params) {
    return apiClient.get(`/notes/${id}/comments`, { params })
  },
  createComment(id, data) {
    return apiClient.post(`/notes/${id}/comments`, data)
  },
  deleteComment(commentId) {
    return apiClient.delete(`/comments/${commentId}`)
  },
}

export const uploadApi = {
  uploadImage(file) {
    const formData = new FormData()
    formData.append('file', file)
    return apiClient.post('/uploads/images', formData, {
      headers: { 'Content-Type': 'multipart/form-data' },
    })
  },
}

export const userApi = {
  getProfile(id) {
    return apiClient.get(`/users/${id}`)
  },
  getNotes(id, params) {
    return apiClient.get(`/users/${id}/notes`, { params })
  },
  follow(id) {
    return apiClient.post(`/users/${id}/follow`)
  },
  unfollow(id) {
    return apiClient.delete(`/users/${id}/follow`)
  },
  getFollowing(id, params) {
    return apiClient.get(`/users/${id}/following`, { params })
  },
  getFollowers(id, params) {
    return apiClient.get(`/users/${id}/followers`, { params })
  },
  getMutualFollowing(id, params) {
    return apiClient.get(`/users/${id}/mutual-following`, { params })
  },
}

export const adminApi = {
  getOverview() {
    return apiClient.get('/admin/overview')
  },
  getNotes(params) {
    return apiClient.get('/admin/notes', { params })
  },
  takedownNote(id, reason) {
    return apiClient.post(`/admin/notes/${id}/takedown`, { reason })
  },
  restoreNote(id) {
    return apiClient.post(`/admin/notes/${id}/restore`)
  },
  getChannels() {
    return apiClient.get('/admin/channels')
  },
  createChannel(data) {
    return apiClient.post('/admin/channels', data)
  },
  updateChannel(id, data) {
    return apiClient.put(`/admin/channels/${id}`, data)
  },
  getUsers(params) {
    return apiClient.get('/admin/users', { params })
  },
  updateUserStatus(id, status) {
    return apiClient.put(`/admin/users/${id}/status`, { status })
  },
  getAuditLogs(params) {
    return apiClient.get('/admin/audit-logs', { params })
  },
}
