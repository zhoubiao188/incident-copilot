export interface Alert {
  id: string
  service: string
  severity: string
  title: string
  description: string
  firedAt: string
}

export interface Proposal {
  id: string
  action: string
  target: string
  rationale: string
  risk: string
  params: Record<string, unknown>
}

export interface Incident {
  id: string
  alert: Alert
  status: string
  createdAt: string
  updatedAt: string
  summary: string | null
  proposal: Proposal | null
}

export interface AgentEvent {
  incidentId: string
  seq: number
  type: string
  at: string
  data: Record<string, any>
}
