import type { Appointment, Provider, Slot, Suggestion } from '../api/models'

interface SuggestionCardProps {
  appointment: Appointment
  suggestion?: Suggestion
  currentSlot?: Slot
  currentProvider?: Provider
  recommendedSlot?: Slot
  recommendedProvider?: Provider
  busyAction?: 'accept' | 'reject' | 'suggest'
  actionError?: string
  onAccept: () => void
  onReject: () => void
  onSuggest: () => void
}

export function SuggestionCard({
  appointment,
  suggestion,
  currentSlot,
  currentProvider,
  recommendedSlot,
  recommendedProvider,
  busyAction,
  actionError,
  onAccept,
  onReject,
  onSuggest,
}: SuggestionCardProps) {
  const isPending = suggestion?.status === 'PENDING'
  const isRejected = suggestion?.status === 'REJECTED'
  const noOption = suggestion?.recommendedSlotId == null && suggestion != null
  const triggerLabel = suggestion ? triggerBadge(suggestion.triggerReason) : 'NEEDS SUGGESTION'
  const confidence = suggestion ? Math.round(suggestion.confidence * 100) : null

  return (
    <article className={`suggestion-card${noOption ? ' escalation-card' : ''}`}
      aria-label={`Suggestion for ${appointment.patientName}`}>
      <div className="card-topline">
        <span className={`trigger-badge badge-${suggestion?.triggerReason.toLowerCase() ?? 'manual'}`}>
          <span className="badge-dot" aria-hidden="true" />
          {triggerLabel}
        </span>
        {suggestion?.degraded && <span className="degraded-badge">RULE FALLBACK</span>}
        {isRejected && <span className="rejected-badge">REJECTED · NEEDS ATTENTION</span>}
      </div>

      <div className="patient-heading">
        <div className="patient-avatar" aria-hidden="true">{initials(appointment.patientName)}</div>
        <div>
          <h3>{appointment.patientName}</h3>
          <p>{formatType(appointment.appointmentType)} <span aria-hidden="true">·</span> {appointment.durationMinutes} min</p>
        </div>
      </div>

      {noOption ? (
        <div className="no-option-message" role="note">
          <span className="no-option-icon" aria-hidden="true">!</span>
          <div>
            <strong>Call the patient — no availability</strong>
            <p>Manual rebooking is needed for this appointment.</p>
          </div>
        </div>
      ) : (
        <div className="appointment-comparison">
          <TimeCell
            label="CURRENT APPOINTMENT"
            time={currentSlot?.startTime}
            provider={currentProvider?.name}
          />
          <span className="move-arrow" aria-hidden="true">→</span>
          <TimeCell
            label="RECOMMENDED"
            time={recommendedSlot?.startTime}
            provider={recommendedProvider?.name}
          />
        </div>
      )}

      {suggestion && (
        <div className="confidence-row">
          <span className="confidence-label">{confidence}% confident</span>
          <div
            className="confidence-track"
            role="progressbar"
            aria-label="Recommendation confidence"
            aria-valuemin={0}
            aria-valuemax={100}
            aria-valuenow={confidence ?? 0}
          >
            <span className={confidence !== null && confidence < 60 ? 'confidence-low' : ''}
              style={{ width: `${confidence}%` }} />
          </div>
          {confidence !== null && confidence < 60 && (
            <span className="verify-flag">Verify with patient</span>
          )}
        </div>
      )}

      {suggestion && <p className="reasoning-text">{suggestion.reasoning}</p>}

      {actionError && <p className="row-error" role="alert">{actionError}</p>}

      <div className="card-actions">
        {isPending && suggestion?.recommendedSlotId && (
          <button
            className="button button-primary"
            onClick={onAccept}
            disabled={Boolean(busyAction)}
            aria-label={`Accept suggestion for ${appointment.patientName}`}
          >
            {busyAction === 'accept' ? 'Accepting…' : 'Accept'}
          </button>
        )}
        {isPending && (
          <button
            className="button button-quiet"
            onClick={onReject}
            disabled={Boolean(busyAction)}
            aria-label={`Reject suggestion for ${appointment.patientName}`}
          >
            {busyAction === 'reject' ? 'Rejecting…' : 'Reject'}
          </button>
        )}
        {(isRejected || !suggestion) && (
          <button
            className="button button-secondary"
            onClick={onSuggest}
            disabled={Boolean(busyAction)}
            aria-label={`Suggest another time for ${appointment.patientName}`}
          >
            {busyAction === 'suggest' ? 'Finding a time…' : 'Suggest another time'}
          </button>
        )}
        {noOption && <span className="manual-action-hint">Coordinator follow-up required</span>}
      </div>
    </article>
  )
}

function TimeCell({ label, time, provider }: { label: string; time?: string; provider?: string }) {
  return (
    <div className="time-cell">
      <span className="time-label">{label}</span>
      {time ? (
        <time dateTime={time}>{formatTime(time)}</time>
      ) : (
        <span className="muted-value">Not available</span>
      )}
      <span className="time-provider">{provider ?? 'Clinician unavailable'}</span>
    </div>
  )
}

function triggerBadge(trigger: Suggestion['triggerReason']): string {
  switch (trigger) {
    case 'PROVIDER_OFFLINE':
      return 'PROVIDER_OFFLINE'
    case 'SLOT_CANCELLED':
      return 'SLOT_CANCELLED'
    case 'INITIAL':
      return 'MANUAL'
  }
}

function initials(name: string): string {
  return name.split(/\s+/).slice(0, 2).map((part) => part[0] ?? '').join('').toUpperCase()
}

function formatType(type: Appointment['appointmentType']): string {
  return type === 'FOLLOW_UP' ? 'Follow-up' : `${type[0]}${type.slice(1).toLowerCase()}`
}

function formatTime(value: string): string {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) {
    return value
  }
  return new Intl.DateTimeFormat(undefined, {
    weekday: 'short',
    month: 'short',
    day: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
  }).format(date)
}
