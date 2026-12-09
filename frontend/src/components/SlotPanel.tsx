import type { Provider, Slot } from '../api/models'

interface SlotPanelProps {
  slots: Slot[]
  providers: Map<string, Provider>
  loading: boolean
  error?: string
  onRetry: () => void | Promise<void>
}

export function SlotPanel({ slots, providers, loading, error, onRetry }: SlotPanelProps) {
  const orderedSlots = [...slots].sort((first, second) =>
    first.startTime.localeCompare(second.startTime) || first.id.localeCompare(second.id),
  )

  return (
    <section className="panel compact-panel" aria-labelledby="slots-title">
      <div className="panel-heading panel-heading-small">
        <div>
          <p className="eyebrow">SCHEDULE</p>
          <h2 id="slots-title">Appointment times</h2>
        </div>
        <span className="count-pill">{slots.length}</span>
      </div>
      {loading ? (
        <div className="skeleton-list" role="status" aria-label="Loading appointment times">
          <div className="skeleton slot-skeleton" />
          <div className="skeleton slot-skeleton" />
          <div className="skeleton slot-skeleton" />
        </div>
      ) : error ? (
        <div className="inline-error compact-error" role="alert">
          <p>{error}</p>
          <button className="button button-secondary" onClick={() => void onRetry()}>Retry slots</button>
        </div>
      ) : orderedSlots.length === 0 ? (
        <p className="panel-empty">No appointment times available.</p>
      ) : (
        <ul className="slot-list">
          {orderedSlots.map((slot) => (
            <li className="slot-row" key={slot.id}>
              <span className={`slot-status-marker slot-${slot.status.toLowerCase()}`}
                aria-hidden="true" />
              <div className="slot-details">
                <time dateTime={slot.startTime}>{formatSlotTime(slot.startTime)}</time>
                <span>{providers.get(slot.providerId)?.name ?? slot.providerId}</span>
              </div>
              <span className={`slot-status status-${slot.status.toLowerCase()}`}>
                {slot.status}
              </span>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}

function formatSlotTime(value: string): string {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) {
    return value
  }
  return new Intl.DateTimeFormat(undefined, {
    month: 'short',
    day: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
  }).format(date)
}
