import { request } from './request'

export interface SysUser { id: number; name: string; role: 'ELDER' | 'FAMILY' | 'CAREGIVER'; contactCode?: string; address?: string; remark?: string }
export interface HealthRecord {
  id: number; elderUserId: number; recordType: 'BLOOD_PRESSURE' | 'HEART_RATE' | 'BLOOD_GLUCOSE'
  systolic?: number; diastolic?: number; heartRate?: number; glucoseValue?: number
  measuredAt: string; source: string
}
export interface ServiceOrder {
  id: number; orderNo: string; familyUserId: number; elderUserId: number; caregiverUserId?: number
  serviceType: string; timeSlot: string; address: string; status: string; remark?: string
  createdAt: string; updatedAt: string
}
export interface Appointment {
  id: number; requestKey: string; elderUserId: number; familyUserId: number
  serviceType: string; serviceDate: string; timeSlot: string; address: string; status: string; remark?: string
}
export interface CareTask {
  id: number; orderId?: number; caregiverUserId: number; elderUserId: number; serviceType: string
  dueTime: string; status: string; serviceNote?: string
  systolic?: number; diastolic?: number; heartRate?: number; glucoseValue?: number; completedAt?: string
}

export const api = {
  users: (role?: string) => request<SysUser[]>(`/users${role ? `?role=${role}` : ''}`),
  user: (id: number) => request<SysUser>(`/users/${id}`),

  orders: (elderUserId?: number) => request<ServiceOrder[]>(`/orders${elderUserId ? `?elderUserId=${elderUserId}` : ''}`),
  order: (id: number) => request<ServiceOrder>(`/orders/${id}`),
  createOrder: (body: Record<string, unknown>) => request<ServiceOrder>('/orders', 'POST', body),
  updateOrderStatus: (id: number, body: Record<string, unknown>) => request<ServiceOrder>(`/orders/${id}/status`, 'POST', body),

  healthRecords: (elderUserId: number, recordType?: string) =>
    request<HealthRecord[]>(`/health/records?elderUserId=${elderUserId}${recordType ? `&recordType=${recordType}` : ''}`),
  reportHealth: (body: Record<string, unknown>) => request<HealthRecord>('/health/records', 'POST', body),
  latestBloodPressure: (elderUserId: number) => request<HealthRecord>(`/health/elder/${elderUserId}/latest-blood-pressure`),

  appointments: (elderUserId?: number) =>
    request<Appointment[]>(`/appointments${elderUserId ? `?elderUserId=${elderUserId}` : ''}`),
  createAppointment: (body: Record<string, unknown>) => request<Appointment>('/appointments', 'POST', body),
  cancelAppointment: (id: number) => request<void>(`/appointments/${id}`, 'DELETE'),

  careTasks: (caregiverUserId?: number) =>
    request<CareTask[]>(`/care-tasks${caregiverUserId ? `?caregiverUserId=${caregiverUserId}` : ''}`),
  acceptCareTask: (id: number, caregiverUserId = 3) =>
    request<CareTask>(`/care-tasks/${id}/accept?caregiverUserId=${caregiverUserId}`, 'POST'),
  submitTaskRecord: (id: number, body: Record<string, unknown>, caregiverUserId = 3) =>
    request<CareTask>(`/care-tasks/${id}/record?caregiverUserId=${caregiverUserId}`, 'POST', body),

  voiceQuery: (text: string, elderUserId = 1) =>
    request<{ intent: string; answer: string; data: unknown; engine: string; disclaimer: string }>(
      '/voice/query', 'POST', { text, elderUserId })
}

export const STATUS_TEXT: Record<string, string> = {
  PENDING: '待接单', ACCEPTED: '已接单', IN_SERVICE: '服务中', COMPLETED: '已完成',
  ASSIGNED: '待接单', BOOKED: '已预约'
}
