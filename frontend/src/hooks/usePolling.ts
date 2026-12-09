import { useCallback, useEffect, useRef, useState } from 'react'

export interface PollingResult<T> {
  data: T[]
  loading: boolean
  error: Error | null
  refresh: () => Promise<void>
}

export function usePolling<T extends { id: string }>(
  fetcher: () => Promise<T[]>,
  intervalMs = 5_000,
): PollingResult<T> {
  const [data, setData] = useState<T[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<Error | null>(null)
  const active = useRef(false)
  const inFlight = useRef(false)

  const refresh = useCallback(async () => {
    if (inFlight.current) {
      return
    }
    inFlight.current = true
    try {
      const result = await fetcher()
      if (active.current) {
        setData(dedupeById(result))
        setError(null)
      }
    } catch (cause) {
      if (active.current) {
        setError(cause instanceof Error ? cause : new Error('Unable to load data'))
      }
    } finally {
      inFlight.current = false
      if (active.current) {
        setLoading(false)
      }
    }
  }, [fetcher])

  useEffect(() => {
    active.current = true
    // oxlint-disable-next-line react/set-state-in-effect -- Initial fetch drives loading and data state.
    void refresh()
    const interval = window.setInterval(() => void refresh(), intervalMs)
    return () => {
      active.current = false
      window.clearInterval(interval)
    }
  }, [intervalMs, refresh])

  return { data, loading, error, refresh }
}

function dedupeById<T extends { id: string }>(items: T[]): T[] {
  const unique = new Map<string, T>()
  items.forEach((item) => unique.set(item.id, item))
  return [...unique.values()]
}
