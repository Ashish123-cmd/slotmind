import type { Appointment, Provider, Slot, Suggestion } from '../api/models'

export const appointments: Appointment[] = [
  {
    id: 'appointment-1',
    patientName: 'Rowan Kim',
    appointmentType: 'FOLLOW_UP',
    status: 'RESCHEDULE_PENDING',
    providerId: 'provider-1',
    slotId: 'slot-current',
    durationMinutes: 30,
    createdAt: '2026-03-01T10:00:00Z',
  },
  {
    id: 'appointment-2',
    patientName: 'Avery Patel',
    appointmentType: 'ROUTINE',
    status: 'RESCHEDULE_PENDING',
    providerId: 'provider-2',
    slotId: 'slot-current-2',
    durationMinutes: 30,
    createdAt: '2026-03-01T10:05:00Z',
  },
]

export const providers: Provider[] = [
  { id: 'provider-1', name: 'Dr. Morgan Lee', specialty: 'CARDIOLOGY', status: 'AVAILABLE' },
  { id: 'provider-2', name: 'Dr. Casey Brooks', specialty: 'CARDIOLOGY', status: 'AVAILABLE' },
]

export const slots: Slot[] = [
  {
    id: 'slot-current',
    providerId: 'provider-1',
    status: 'BOOKED',
    durationMinutes: 30,
    startTime: '2026-04-04T09:00:00Z',
  },
  {
    id: 'slot-current-2',
    providerId: 'provider-2',
    status: 'BOOKED',
    durationMinutes: 30,
    startTime: '2026-04-04T10:00:00Z',
  },
  {
    id: 'slot-recommended',
    providerId: 'provider-2',
    status: 'OPEN',
    durationMinutes: 30,
    startTime: '2026-04-05T11:30:00Z',
  },
]

export const suggestions: Suggestion[] = [
  {
    id: 'suggestion-1',
    appointmentId: 'appointment-1',
    recommendedSlotId: 'slot-recommended',
    alternateProviderId: 'provider-2',
    confidence: 0.92,
    reasoning: 'Same specialty, matching duration, and the earliest available opening.',
    status: 'PENDING',
    triggerReason: 'PROVIDER_OFFLINE',
    strategyUsed: 'RULE_BASED',
    degraded: false,
    createdAt: '2026-03-02T10:00:00Z',
  },
  {
    id: 'suggestion-2',
    appointmentId: 'appointment-2',
    recommendedSlotId: null,
    alternateProviderId: null,
    confidence: 0.2,
    reasoning: 'No eligible openings are currently available.',
    status: 'PENDING',
    triggerReason: 'SLOT_CANCELLED',
    strategyUsed: 'RULE_BASED',
    degraded: true,
    createdAt: '2026-03-02T10:05:00Z',
  },
]
