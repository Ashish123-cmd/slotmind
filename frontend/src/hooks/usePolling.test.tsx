import { act, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { usePolling } from './usePolling'

interface Item {
  id: string
  label: string
}

function PollingHarness({ fetcher }: { fetcher: () => Promise<Item[]> }) {
  const { data, error, loading } = usePolling(fetcher, 5_000)

  if (loading) {
    return <p>Loading</p>
  }
  if (error) {
    return (
      <>
        <p role="alert">{error.message}</p>
        <ul>{data.map((item) => <li key={item.id}>{item.label}</li>)}</ul>
      </>
    )
  }
  return <ul>{data.map((item) => <li key={item.id}>{item.label}</li>)}</ul>
}

describe('usePolling', () => {
  afterEach(() => vi.useRealTimers())

  it('loads on mount, deduplicates by id, and refreshes on its interval', async () => {
    vi.useFakeTimers()
    const fetcher = vi.fn<() => Promise<Item[]>>()
      .mockResolvedValueOnce([
        { id: 'a', label: 'First value' },
        { id: 'a', label: 'Duplicate value' },
      ])
      .mockResolvedValueOnce([
        { id: 'a', label: 'Updated value' },
        { id: 'b', label: 'New value' },
      ])

    render(<PollingHarness fetcher={fetcher} />)

    expect(screen.getByText('Loading')).toBeInTheDocument()
    await act(async () => { await fetcher.mock.results[0].value })
    expect(screen.getByText('Duplicate value')).toBeInTheDocument()
    expect(screen.queryByText('First value')).not.toBeInTheDocument()
    expect(fetcher).toHaveBeenCalledTimes(1)

    await act(async () => {
      await vi.advanceTimersByTimeAsync(5_000)
    })
    expect(screen.getByText('Updated value')).toBeInTheDocument()
    expect(screen.getByText('New value')).toBeInTheDocument()
    expect(fetcher).toHaveBeenCalledTimes(2)
  })

  it('exposes fetch errors and preserves the previous result', async () => {
    vi.useFakeTimers()
    const fetcher = vi.fn<() => Promise<Item[]>>()
      .mockResolvedValueOnce([{ id: 'a', label: 'Existing value' }])
      .mockRejectedValueOnce(new Error('Network unavailable'))

    render(<PollingHarness fetcher={fetcher} />)
    await act(async () => { await fetcher.mock.results[0].value })
    expect(screen.getByText('Existing value')).toBeInTheDocument()

    await act(async () => {
      await vi.advanceTimersByTimeAsync(5_000)
    })
    expect(screen.getByRole('alert')).toHaveTextContent('Network unavailable')
    expect(screen.getByText('Existing value')).toBeInTheDocument()
  })
})
