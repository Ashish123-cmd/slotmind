import type {
  ApiErrorResponse,
  Appointment,
  Provider,
  ProviderStatus,
  Slot,
  Suggestion,
  SuggestionStatus,
} from './models'

export class ApiError extends Error {
  readonly status: number
  readonly code: string

  constructor(status: number, code: string, message: string) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
  }
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(path, {
    ...init,
    headers: {
      Accept: 'application/json',
      ...(init?.body ? { 'Content-Type': 'application/json' } : {}),
      ...init?.headers,
    },
  })

  if (!response.ok) {
    let payload: Partial<ApiErrorResponse> = {}
    try {
      payload = await response.json() as Partial<ApiErrorResponse>
    } catch {
      payload = {}
    }
    throw new ApiError(
      response.status,
      payload.code ?? 'HTTP_ERROR',
      payload.message ?? `Request failed with status ${response.status}`,
    )
  }
  return response.json() as Promise<T>
}

export function getSuggestions(): Promise<Suggestion[]> {
  return request<Suggestion[]>('/suggestions')
}

export function getAppointments(): Promise<Appointment[]> {
  return request<Appointment[]>('/appointments?status=RESCHEDULE_PENDING')
}

export function getProviders(): Promise<Provider[]> {
  return request<Provider[]>('/providers')
}

export function getSlots(): Promise<Slot[]> {
  return request<Slot[]>('/slots')
}

export function decideSuggestion(
  id: string,
  status: Extract<SuggestionStatus, 'ACCEPTED' | 'REJECTED'>,
): Promise<Suggestion> {
  return request<Suggestion>(`/suggestions/${encodeURIComponent(id)}`, {
    method: 'PATCH',
    body: JSON.stringify({ status }),
  })
}

export function requestSuggestion(appointmentId: string): Promise<Suggestion> {
  return request<Suggestion>(`/appointments/${encodeURIComponent(appointmentId)}/suggest`, {
    method: 'POST',
  })
}

export function setProviderStatus(id: string, status: ProviderStatus): Promise<Provider> {
  return request<Provider>(`/providers/${encodeURIComponent(id)}/status`, {
    method: 'PATCH',
    body: JSON.stringify({ status }),
  })
}
