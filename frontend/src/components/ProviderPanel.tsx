import type { Provider } from '../api/models'

interface ProviderPanelProps {
  providers: Provider[]
  loading: boolean
  error?: string
  busyProviders: Record<string, boolean | undefined>
  providerErrors: Record<string, string | undefined>
  onSetOffline: (provider: Provider) => void
  onRetry: () => void | Promise<void>
}

export function ProviderPanel({
  providers,
  loading,
  error,
  busyProviders,
  providerErrors,
  onSetOffline,
  onRetry,
}: ProviderPanelProps) {
  return (
    <section className="panel compact-panel" aria-labelledby="providers-title">
      <div className="panel-heading panel-heading-small">
        <div>
          <p className="eyebrow">YOUR TEAM</p>
          <h2 id="providers-title">Clinicians</h2>
        </div>
        <span className="count-pill">{providers.length}</span>
      </div>
      {loading ? (
        <div className="skeleton-list" role="status" aria-label="Loading clinicians">
          <div className="skeleton provider-skeleton" />
          <div className="skeleton provider-skeleton" />
        </div>
      ) : error ? (
        <div className="inline-error compact-error" role="alert">
          <p>{error}</p>
          <button className="button button-secondary" onClick={() => void onRetry()}>Retry clinicians</button>
        </div>
      ) : providers.length === 0 ? (
        <p className="panel-empty">No clinicians to show.</p>
      ) : (
        <ul className="provider-list">
          {providers.map((provider) => (
            <li className="provider-row" key={provider.id}>
              <span className={`provider-status-dot provider-${provider.status.toLowerCase()}`}
                aria-hidden="true" />
              <div className="provider-details">
                <strong>{provider.name}</strong>
                <span>{provider.specialty.toLowerCase()}</span>
              </div>
              <div className="provider-controls">
                <span className={`status-label status-${provider.status.toLowerCase()}`}>
                  {provider.status}
                </span>
                {provider.status !== 'OFFLINE' && (
                  <button
                    className="text-button"
                    onClick={() => onSetOffline(provider)}
                    disabled={Boolean(busyProviders[provider.id])}
                    aria-label={`Set ${provider.name} offline`}
                  >
                    {busyProviders[provider.id] ? 'Setting offline…' : 'Set offline'}
                  </button>
                )}
                {providerErrors[provider.id] && (
                  <span className="row-error provider-error" role="alert">
                    {providerErrors[provider.id]}
                  </span>
                )}
              </div>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
