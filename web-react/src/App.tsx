import { useCallback, useEffect, useRef, useState } from 'react'
import { api } from './api'
import type { AgentEvent, Incident } from './types'

const statusLabels: Record<string, string> = {
  OPEN: '待处理',
  INVESTIGATING: '调查中',
  AWAITING_APPROVAL: '待审批',
  RESOLVED: '已解决',
  REJECTED: '已拒绝',
  FAILED: '失败'
}

const eventLabels: Record<string, string> = {
  incident_created: '事故创建',
  run_started: '开始调查',
  assistant_message: 'Agent 推理',
  tool_call: '工具调用',
  tool_result: '工具返回',
  proposal: '修复建议',
  awaiting_approval: '等待审批',
  approval_resolved: '审批结果',
  remediation_executed: '修复执行',
  remediation_failed: '修复失败',
  run_finished: '调查结束',
  error: '错误'
}

const statusLabel = (status: string) => statusLabels[status] ?? status
const eventLabel = (type: string) => eventLabels[type] ?? type
const formatTime = (value: string) => new Date(value).toLocaleTimeString('zh-CN', { hour12: false })
const pretty = (value: unknown) => JSON.stringify(value, null, 2)
const messageOf = (value: unknown) => (value instanceof Error ? value.message : String(value))

export default function App() {
  const [incidents, setIncidents] = useState<Incident[]>([])
  const [selected, setSelected] = useState<Incident | null>(null)
  const [events, setEvents] = useState<AgentEvent[]>([])
  const [error, setError] = useState('')
  const [creating, setCreating] = useState(false)
  const [streaming, setStreaming] = useState(false)
  const sourceRef = useRef<EventSource | null>(null)

  const refreshSelected = useCallback(async (id: string) => {
    try {
      const updated = await api.incident(id)
      setSelected((current) => (current && current.id === updated.id ? updated : current))
      setIncidents((list) => list.map((item) => (item.id === updated.id ? updated : item)))
    } catch (value) {
      setError(messageOf(value))
    }
  }, [])

  const selectIncident = useCallback(
    (incident: Incident) => {
      setSelected(incident)
      setEvents([])
      setError('')
      sourceRef.current?.close()
      setStreaming(true)

      const source = new EventSource(`/api/agent/incidents/${incident.id}/stream`)
      sourceRef.current = source
      source.onopen = () => setStreaming(true)
      source.onmessage = (message) => {
        try {
          const event = JSON.parse(message.data) as AgentEvent
          setEvents((current) =>
            current.some((item) => item.seq === event.seq) ? current : [...current, event]
          )
          if (
            ['proposal', 'awaiting_approval', 'approval_resolved', 'remediation_executed',
              'remediation_failed', 'run_finished', 'error'].includes(event.type)
          ) {
            void refreshSelected(event.incidentId)
          }
        } catch {
          // ignore malformed event
        }
      }
      source.onerror = () => setStreaming(false)
    },
    [refreshSelected]
  )

  useEffect(() => {
    let cancelled = false
    ;(async () => {
      try {
        const list = await api.incidents()
        if (cancelled) {
          return
        }
        setIncidents(list)
        if (list.length > 0) {
          selectIncident(list[0])
        }
      } catch (value) {
        setError(messageOf(value))
      }
    })()
    return () => {
      cancelled = true
      sourceRef.current?.close()
    }
  }, [selectIncident])

  async function createDemo() {
    setCreating(true)
    setError('')
    try {
      const incident = await api.createDemo()
      const list = await api.incidents()
      setIncidents(list)
      selectIncident(incident)
    } catch (value) {
      setError(messageOf(value))
    } finally {
      setCreating(false)
    }
  }

  async function approve(approved: boolean) {
    if (!selected) {
      return
    }
    try {
      await api.approve(selected.id, approved)
      await refreshSelected(selected.id)
    } catch (value) {
      setError(messageOf(value))
    }
  }

  function renderEvent(event: AgentEvent) {
    switch (event.type) {
      case 'run_started':
        return <p>模型 <code>{event.data.model}</code>，最大推理步数 {event.data.maxSteps}。</p>
      case 'assistant_message':
        return <p className="message">{event.data.content}</p>
      case 'tool_call':
        return (
          <>
            <div className="tool-title">调用 <code>{event.data.name}</code></div>
            <pre>{pretty(event.data.arguments)}</pre>
          </>
        )
      case 'tool_result':
        return (
          <>
            <div className="tool-title">
              返回 <code>{event.data.name}</code>
              <span className={event.data.ok ? 'ok' : 'ok bad'}>{event.data.ok ? 'OK' : 'ERROR'}</span>
              <span className="duration">{event.data.durationMs}ms</span>
            </div>
            <pre className={event.data.ok ? '' : 'bad-output'}>
              {event.data.ok ? event.data.output : event.data.error}
            </pre>
          </>
        )
      case 'proposal':
        return (
          <>
            <p><strong>{event.data.proposal.action}</strong> → {event.data.proposal.target}</p>
            <p className="muted">{event.data.proposal.rationale}</p>
          </>
        )
      case 'awaiting_approval':
        return <p>已暂停执行，等待人工审批。超时时间 {event.data.timeoutSeconds} 秒。</p>
      case 'approval_resolved':
        return <p>{event.data.approved ? '人工已批准，开始执行修复。' : '人工已拒绝，Agent 停止。'}</p>
      case 'remediation_executed':
        return (
          <>
            <p>修复已执行：</p>
            <pre>{event.data.result}</pre>
          </>
        )
      case 'remediation_failed':
        return <p className="bad-output">{event.data.error}</p>
      case 'run_finished':
        return <p><strong>{event.data.status}</strong> · {event.data.summary}</p>
      case 'error':
        return <p className="bad-output">{event.data.message}</p>
      case 'incident_created':
        return <p>告警已进入事故队列。</p>
      default:
        return null
    }
  }

  return (
    <div className="app">
      <header className="topbar">
        <div className="brand">
          <div className="logo">IC</div>
          <div>
            <h1>Incident Copilot <span className="react-tag">React</span></h1>
            <p>同一条 SSE 事件流，另一种前端形态 · 实时推理时间线</p>
          </div>
        </div>
        <div className="actions">
          <span className={`live ${streaming ? 'on' : ''}`}>
            {streaming ? 'SSE 已连接' : 'SSE 未连接'}
          </span>
          <button className="ghost" onClick={async () => setIncidents(await api.incidents())}>刷新</button>
          <button className="primary" disabled={creating} onClick={createDemo}>
            {creating ? '注入故障中…' : '创建演示事故'}
          </button>
        </div>
      </header>

      <main className="layout">
        <aside className="sidebar">
          <div className="sidebar-title">事故列表 <span>{incidents.length}</span></div>
          {incidents.map((incident) => (
            <button
              key={incident.id}
              className={`incident-item ${selected?.id === incident.id ? 'active' : ''}`}
              onClick={() => selectIncident(incident)}
            >
              <span className={`dot ${incident.status.toLowerCase()}`} />
              <span className="incident-copy">
                <strong>{incident.alert.title}</strong>
                <small>{incident.alert.service} · {formatTime(incident.createdAt)}</small>
              </span>
              <span className={`status ${incident.status.toLowerCase()}`}>
                {statusLabel(incident.status)}
              </span>
            </button>
          ))}
          {incidents.length === 0 && (
            <div className="empty">暂无事故。点击右上角「创建演示事故」。</div>
          )}
        </aside>

        <section className="content">
          {error && <div className="error">{error}</div>}

          {selected ? (
            <>
              <div className="alert-card">
                <div className="alert-main">
                  <div className="eyebrow">{selected.alert.service} · {selected.alert.severity}</div>
                  <h2>{selected.alert.title}</h2>
                  <p>{selected.alert.description}</p>
                </div>
                <div className="alert-side">
                  <span className={`status ${selected.status.toLowerCase()}`}>
                    {statusLabel(selected.status)}
                  </span>
                  <small>#{selected.id.slice(0, 8)}</small>
                  <small>{formatTime(selected.createdAt)}</small>
                </div>
              </div>

              {selected.status === 'AWAITING_APPROVAL' && selected.proposal && (
                <div className="approval-card">
                  <div>
                    <div className="eyebrow">需要人工审批</div>
                    <h3>{selected.proposal.action} → {selected.proposal.target}</h3>
                    <p>{selected.proposal.rationale}</p>
                    <span className="risk">风险 {selected.proposal.risk}</span>
                  </div>
                  <div className="approval-actions">
                    <button className="approve" onClick={() => approve(true)}>批准并执行</button>
                    <button className="reject" onClick={() => approve(false)}>拒绝</button>
                  </div>
                </div>
              )}

              {selected.summary && (
                <div className="summary">
                  <div className="eyebrow">最终结论</div>
                  <p>{selected.summary}</p>
                </div>
              )}

              <div className="timeline">
                {events.map((event) => (
                  <div key={event.seq} className={`event ${event.type}`}>
                    <div className="event-head">
                      <span className="event-type">{eventLabel(event.type)}</span>
                      <span className="event-time">{formatTime(event.at)} · #{event.seq}</span>
                    </div>
                    {renderEvent(event)}
                  </div>
                ))}
                {events.length === 0 && <div className="empty">等待 Agent 事件…</div>}
              </div>
            </>
          ) : (
            <div className="empty-main">选择左侧事故，查看 Agent 的取证与推理过程。</div>
          )}
        </section>
      </main>
    </div>
  )
}
