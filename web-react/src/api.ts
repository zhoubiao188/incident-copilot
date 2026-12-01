import type { Incident } from './types'

async function request<T>(url: string, init?: RequestInit): Promise<T> {
  const response = await fetch(url, init)
  if (!response.ok) {
    let message = response.statusText
    try {
      const body = await response.json()
      message = body.error ?? message
    } catch {
      // keep status text
    }
    throw new Error(message)
  }
  return response.json() as Promise<T>
}

export const api = {
  incidents: () => request<Incident[]>('/api/agent/incidents'),
  incident: (id: string) => request<Incident>(`/api/agent/incidents/${id}`),
  createDemo: () => request<Incident>('/api/agent/demo/incidents', { method: 'POST' }),
  approve: (id: string, approved: boolean) =>
    request<unknown>(`/api/agent/incidents/${id}/approve`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ approved })
    })
}
