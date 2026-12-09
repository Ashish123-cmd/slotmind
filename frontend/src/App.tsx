import { useMemo, useState } from 'react'
import {
  decideSuggestion,
  getAppointments,
  getProviders,
  getSlots,
  getSuggestions,
  requestSuggestion,
  setProviderStatus,
} from './api/client'
import type { Appointment, Provider, Suggestion } from './api/models'
import { ProviderPanel } from './components/ProviderPanel'
import { SlotPanel } from './components/SlotPanel'
import { SuggestionCard } from './components/SuggestionCard'
import { usePolling } from './hooks/usePolling'
import { ApiError } from './api/client'
import './App.css'

const POLL_INTERVAL_MS = 5_000

type SuggestionAction = 'accept' | 'reject' | 'suggest'
type Row = { appointment: Appointment; suggestion?: Suggestion }

function App() {
  const suggestions = usePolling(getSuggestions, POLL_INTERVAL_MS)
  const appointments = usePolling(getAppointments, POLL_INTERVAL_MS)
  const providers = usePolling(getProviders, POLL_INTERVAL_MS)
  const slots = usePolling(getSlots, POLL_INTERVAL_MS)
  const [actions, setActions] = useState<Record<string, SuggestionAction | undefined>>({})
  const [actionErrors, setActionErrors] = useState<Record<string, string | undefined>>({})
  const [providerActions, setProviderActions] = useState<Record<string, boolean | undefined>>({})
  const [providerErrors, setProviderErrors] = useState<Record<string, string | undefined>>({})

  const providerById = useMemo(
    () => new Map(providers.data.map((provider) => [provider.id, provider])),
    [providers.data],
  )
  const slotById = useMemo(
    () => new Map(slots.data.map((slot) => [slot.id, slot])),
    [slots.data],
  )
  const rows = useMemo(
    () => buildRows(appointments.data, suggestions.data),
    [appointments.data, suggestions.data],
  )

  async function refreshDashboard() {
    await Promise.all([
      suggestions.refresh(),
      appointments.refresh(),
      providers.refresh(),
      slots.refresh(),
    ])
  }

  async function handleSuggestionAction(
    row: Row,
    action: SuggestionAction,
  ) {
    const key = row.suggestion?.id ?? row.appointment.id
    setActions((current) => ({ ...current, [key]: action }))
    setActionErrors((current) => ({ ...current, [key]: undefined }))
    try {
      if (action === 'suggest') {
        await requestSuggestion(row.appointment.id)
      } else if (row.suggestion) {
        await decideSuggestion(row.suggestion.id, action === 'accept' ? 'ACCEPTED' : 'REJECTED')
      }
      await refreshDashboard()
    } catch (error) {
      setActionErrors((current) => ({
        ...current,
        [key]: errorMessage(error),
      }))
    } finally {
      setActions((current) => ({ ...current, [key]: undefined }))
    }
  }

  async function handleSetOffline(provider: Provider) {
    setProviderActions((current) => ({ ...current, [provider.id]: true }))
    setProviderErrors((current) => ({ ...current, [provider.id]: undefined }))
    try {
      await setProviderStatus(provider.id, 'OFFLINE')
      await refreshDashboard()
    } catch (error) {
      setProviderErrors((current) => ({
        ...current,
        [provider.id]: errorMessage(error),
      }))
    } finally {
      setProviderActions((current) => ({ ...current, [provider.id]: undefined }))
    }
  }

  const suggestionError = suggestions.error ?? appointments.error
  const suggestionLoading = suggestions.loading || appointments.loading

  return (
    <main className="dashboard-shell">
      <header className="topbar">
        <a className="brand" href="/" aria-label="SlotMind dashboard home">
          <span className="brand-mark" aria-hidden="true">S</span>
          <span>slotmind</span>
        </a>
        <div className="live-indicator">
          <span className="live-dot" aria-hidden="true" />
          Live updates <span className="live-divider">·</span> refreshes every 5 seconds
        </div>
      </header>

      <section className="page-heading" aria-labelledby="page-title">
        <div>
          <p className="eyebrow">CLINIC OPERATIONS</p>
          <h1 id="page-title">Rebooking command center</h1>
          <p className="page-subtitle">
            Keep patients moving when a clinician or appointment time changes.
          </p>
        </div>
        <button className="button button-secondary refresh-button" onClick={refreshDashboard}>
          <span aria-hidden="true">↻</span> Refresh now
        </button>
      </section>

      <section className="summary-grid" aria-label="Clinic summary">
        <SummaryCard label="Needs attention" value={rows.length} accent="coral" />
        <SummaryCard
          label="Available slots"
          value={slots.data.filter((slot) => slot.status === 'OPEN').length}
          accent="teal"
        />
        <SummaryCard
          label="Clinicians on shift"
          value={providers.data.filter((provider) => provider.status !== 'OFFLINE').length}
          accent="blue"
        />
      </section>

      <div className="content-grid">
        <section className="panel suggestion-panel" aria-labelledby="suggestions-title">
          <div className="panel-heading">
            <div>
              <p className="eyebrow">ACTION QUEUE</p>
              <h2 id="suggestions-title">Patients to rebook</h2>
            </div>
            <span className="count-pill">{rows.length}</span>
          </div>
          {suggestionLoading ? (
            <div className="skeleton-list" role="status" aria-label="Loading suggestions">
              <div className="skeleton suggestion-skeleton" />
              <div className="skeleton suggestion-skeleton" />
            </div>
          ) : suggestionError ? (
            <ErrorState
              message={suggestionError.message}
              onRetry={() => Promise.all([suggestions.refresh(), appointments.refresh()])}
              label="suggestions"
            />
          ) : rows.length === 0 ? (
            <div className="empty-state" role="status">
              <span className="empty-icon" aria-hidden="true">✓</span>
              <h3>No affected appointments</h3>
              <p>All confirmed visits are on track.</p>
            </div>
          ) : (
            <div className="suggestion-list">
              {rows.map((row) => {
                const key = row.suggestion?.id ?? row.appointment.id
                const recommendation = row.suggestion?.recommendedSlotId
                  ? slotById.get(row.suggestion.recommendedSlotId)
                  : undefined
                const providerId = row.suggestion?.alternateProviderId
                  ?? recommendation?.providerId
                  ?? row.appointment.providerId
                return (
                  <SuggestionCard
                    key={key}
                    appointment={row.appointment}
                    suggestion={row.suggestion}
                    currentSlot={slotById.get(row.appointment.slotId)}
                    currentProvider={providerById.get(row.appointment.providerId)}
                    recommendedSlot={recommendation}
                    recommendedProvider={providerById.get(providerId)}
                    busyAction={actions[key]}
                    actionError={actionErrors[key]}
                    onAccept={() => void handleSuggestionAction(row, 'accept')}
                    onReject={() => void handleSuggestionAction(row, 'reject')}
                    onSuggest={() => void handleSuggestionAction(row, 'suggest')}
                  />
                )
              })}
            </div>
          )}
        </section>

        <div className="side-panels">
          <ProviderPanel
            providers={providers.data}
            loading={providers.loading}
            error={providers.error?.message}
            busyProviders={providerActions}
            providerErrors={providerErrors}
            onSetOffline={(provider) => void handleSetOffline(provider)}
            onRetry={providers.refresh}
          />
          <SlotPanel
            slots={slots.data}
            providers={providerById}
            loading={slots.loading}
            error={slots.error?.message}
            onRetry={slots.refresh}
          />
        </div>
      </div>
      <footer className="dashboard-footer">
        <span>SlotMind <span aria-hidden="true">·</span> care coordination</span>
        <span>Suggestions are recommendations. Confirm changes with the patient.</span>
      </footer>
    </main>
  )
}

function SummaryCard({
  label,
  value,
  accent,
}: {
  label: string
  value: number
  accent: 'coral' | 'teal' | 'blue'
}) {
  return (
    <div className={`summary-card summary-${accent}`}>
      <span className="summary-label">{label}</span>
      <strong>{value}</strong>
    </div>
  )
}

function ErrorState({
  message,
  onRetry,
  label,
}: {
  message: string
  onRetry: () => void | Promise<unknown>
  label: string
}) {
  return (
    <div className="inline-error" role="alert">
      <p>{message}</p>
      <button className="button button-secondary" onClick={() => void onRetry()}>
        Retry {label}
      </button>
    </div>
  )
}

function buildRows(appointments: Appointment[], suggestions: Suggestion[]): Row[] {
  return appointments
    .filter((appointment) => appointment.status === 'RESCHEDULE_PENDING')
    .flatMap((appointment) => {
      const related = suggestions.filter(
        (suggestion) =>
          suggestion.appointmentId === appointment.id
          && (suggestion.status === 'PENDING' || suggestion.status === 'REJECTED'),
      )
      return related.length > 0
        ? related.map((suggestion) => ({ appointment, suggestion }))
        : [{ appointment }]
    })
}

function errorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    return error.message
  }
  return error instanceof Error ? error.message : 'Something went wrong. Please retry.'
}

export default App
