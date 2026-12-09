export type AppointmentType = 'ROUTINE' | 'URGENT' | 'FOLLOW_UP'
export type AppointmentStatus = 'CONFIRMED' | 'RESCHEDULE_PENDING' | 'RESCHEDULED' | 'COMPLETED'
export type ProviderStatus = 'AVAILABLE' | 'BUSY' | 'OFFLINE'
export type SlotStatus = 'OPEN' | 'BOOKED' | 'CANCELLED'
export type SuggestionStatus = 'PENDING' | 'ACCEPTED' | 'REJECTED' | 'SUPERSEDED'
export type TriggerReason = 'INITIAL' | 'PROVIDER_OFFLINE' | 'SLOT_CANCELLED'

export interface Appointment {
  id: string
  patientName: string
  appointmentType: AppointmentType
  status: AppointmentStatus
  providerId: string
  slotId: string
  durationMinutes: number
  createdAt: string
}

export interface Provider {
  id: string
  name: string
  specialty: string
  status: ProviderStatus
}

export interface Slot {
  id: string
  providerId: string
  status: SlotStatus
  durationMinutes: number
  startTime: string
}

export interface Suggestion {
  id: string
  appointmentId: string
  recommendedSlotId: string | null
  alternateProviderId: string | null
  confidence: number
  reasoning: string
  status: SuggestionStatus
  triggerReason: TriggerReason
  strategyUsed: 'RULE_BASED' | 'AI' | 'ROOM_AWARE'
  degraded: boolean
  createdAt: string
}

export interface ApiErrorResponse {
  timestamp: string
  status: number
  code: string
  message: string
  path: string
}
