import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it } from 'vitest'
import { HttpResponse, http } from 'msw'
import App from './App'
import type { Appointment, Provider, Slot, Suggestion } from './api/models'
import { server } from './test/server'
import {
  appointments as initialAppointments,
  providers as initialProviders,
  slots as initialSlots,
  suggestions as initialSuggestions,
} from './test/data'

interface DashboardState {
  appointments: Appointment[]
  providers: Provider[]
  slots: Slot[]
  suggestions: Suggestion[]
  conflictOnAccept: boolean
}

let state: DashboardState

const handlers = [
  http.get('*/appointments', () => HttpResponse.json(state.appointments)),
  http.get('*/providers', () => HttpResponse.json(state.providers)),
  http.get('*/slots', () => HttpResponse.json(state.slots)),
  http.get('*/suggestions', () => HttpResponse.json(state.suggestions)),
  http.patch('*/suggestions/:id', async ({ params, request }) => {
    const id = String(params.id)
    const body = await request.json() as { status: Suggestion['status'] }
    if (body.status === 'ACCEPTED' && state.conflictOnAccept) {
      return HttpResponse.json(
        {
          timestamp: '2026-03-02T10:00:00Z',
          status: 409,
          code: 'SLOT_ALREADY_BOOKED',
          message: 'The recommended slot is no longer available.',
          path: `/suggestions/${id}`,
        },
        { status: 409 },
      )
    }

    const suggestion = state.suggestions.find((item) => item.id === id)
    if (!suggestion) {
      return HttpResponse.json({ message: 'Suggestion not found.' }, { status: 404 })
    }
    suggestion.status = body.status
    if (body.status === 'ACCEPTED') {
      const appointment = state.appointments.find((item) => item.id === suggestion.appointmentId)
      if (appointment) {
        appointment.status = 'RESCHEDULED'
        if (suggestion.recommendedSlotId) {
          appointment.slotId = suggestion.recommendedSlotId
        }
      }
      state.slots = state.slots.map((slot) => {
        if (slot.id === suggestion.recommendedSlotId) {
          return { ...slot, status: 'BOOKED' }
        }
        if (appointment && slot.id === initialAppointments.find((item) => item.id === appointment.id)?.slotId) {
          return { ...slot, status: 'OPEN' }
        }
        return slot
      })
    }
    return HttpResponse.json(suggestion)
  }),
  http.patch('*/providers/:id/status', async ({ params, request }) => {
    const id = String(params.id)
    const body = await request.json() as { status: Provider['status'] }
    state.providers = state.providers.map((provider) =>
      provider.id === id ? { ...provider, status: body.status } : provider,
    )
    const provider = state.providers.find((item) => item.id === id)
    return provider
      ? HttpResponse.json(provider)
      : HttpResponse.json({ message: 'Provider not found.' }, { status: 404 })
  }),
]

beforeEach(() => {
  state = {
    appointments: initialAppointments.map((item) => ({ ...item })),
    providers: initialProviders.map((item) => ({ ...item })),
    slots: initialSlots.map((item) => ({ ...item })),
    suggestions: initialSuggestions.map((item) => ({ ...item })),
    conflictOnAccept: false,
  }
  server.use(...handlers)
})

describe('rebooking dashboard', () => {
  it('renders recommendation details, trigger badges, and no-option escalation', async () => {
    render(<App />)

    expect(await screen.findByRole('article', { name: 'Suggestion for Rowan Kim' })).toBeInTheDocument()
    expect(screen.getByText('PROVIDER_OFFLINE')).toBeInTheDocument()
    expect(screen.getByText('SLOT_CANCELLED')).toBeInTheDocument()
    expect(screen.getByText('92% confident')).toBeInTheDocument()
    expect(screen.getByText('Same specialty, matching duration, and the earliest available opening.')).toBeInTheDocument()
    expect(screen.getByText('Call the patient — no availability')).toBeInTheDocument()
    expect(screen.getByText('RULE FALLBACK')).toBeInTheDocument()
    expect(screen.getAllByText('Dr. Morgan Lee').length).toBeGreaterThan(0)
  })

  it('removes an accepted row and refreshes the slot statuses', async () => {
    const user = userEvent.setup()
    render(<App />)
    await screen.findByRole('article', { name: 'Suggestion for Rowan Kim' })

    await user.click(screen.getByRole('button', { name: 'Accept suggestion for Rowan Kim' }))
    await waitFor(() => {
      expect(screen.queryByRole('article', { name: 'Suggestion for Rowan Kim' })).not.toBeInTheDocument()
    })
    expect(screen.getByText('OPEN')).toBeInTheDocument()
    expect(screen.getAllByText('BOOKED').length).toBeGreaterThan(0)
  })

  it('shows a 409 inline and keeps the suggestion row', async () => {
    state.conflictOnAccept = true
    const user = userEvent.setup()
    render(<App />)
    await screen.findByRole('article', { name: 'Suggestion for Rowan Kim' })
    await user.click(screen.getByRole('button', { name: 'Accept suggestion for Rowan Kim' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'The recommended slot is no longer available.',
    )
    expect(screen.getByRole('article', { name: 'Suggestion for Rowan Kim' })).toBeInTheDocument()
  })

  it('keeps rejected appointments visible and updates a provider to offline', async () => {
    const user = userEvent.setup()
    render(<App />)
    await screen.findByRole('article', { name: 'Suggestion for Rowan Kim' })

    await user.click(screen.getByRole('button', { name: 'Reject suggestion for Rowan Kim' }))
    expect(await screen.findByText('REJECTED · NEEDS ATTENTION')).toBeInTheDocument()
    expect(screen.getByRole('article', { name: 'Suggestion for Rowan Kim' })).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Set Dr. Morgan Lee offline' }))
    await waitFor(() => expect(state.providers[0].status).toBe('OFFLINE'))
    expect(await screen.findByText('OFFLINE')).toBeInTheDocument()
  })

  it('shows loading and empty states, then offers retry when slots fail', async () => {
    let releaseSuggestions!: () => void
    const suggestionsGate = new Promise<void>((resolve) => {
      releaseSuggestions = resolve
    })
    let slotFails = true
    server.use(
      http.get('*/appointments', () => HttpResponse.json([])),
      http.get('*/suggestions', async () => {
        await suggestionsGate
        return HttpResponse.json([])
      }),
      http.get('*/slots', () => slotFails
        ? HttpResponse.json({ message: 'Slots temporarily unavailable.' }, { status: 503 })
        : HttpResponse.json([])),
    )
    const user = userEvent.setup()
    render(<App />)

    expect(screen.getByRole('status', { name: 'Loading suggestions' })).toBeInTheDocument()
    await act(async () => releaseSuggestions())
    expect(await screen.findByText('No affected appointments')).toBeInTheDocument()
    expect(await screen.findByText('Slots temporarily unavailable.')).toBeInTheDocument()

    slotFails = false
    await user.click(screen.getByRole('button', { name: 'Retry slots' }))
    expect(await screen.findByText('No appointment times available.')).toBeInTheDocument()
  })
})
