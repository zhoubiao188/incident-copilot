<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { api } from './api'
import type { AgentEvent, Incident } from './types'

const incidents = ref<Incident[]>([])
const selected = ref<Incident | null>(null)
const events = ref<AgentEvent[]>([])
const error = ref('')
const creating = ref(false)
const streaming = ref(false)

let source: EventSource | null = null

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

function statusLabel(status: string) {
  return statusLabels[status] ?? status
}

function eventLabel(type: string) {
  return eventLabels[type] ?? type
}

function formatTime(value: string) {
  return new Date(value).toLocaleTimeString('zh-CN', { hour12: false })
}

function pretty(value: unknown) {
  return JSON.stringify(value, null, 2)
}

function messageOf(value: unknown) {
  return value instanceof Error ? value.message : String(value)
}

async function loadIncidents() {
  incidents.value = await api.incidents()
}

async function selectIncident(incident: Incident) {
  selected.value = incident
  events.value = []
  error.value = ''
  connect()
}

function connect() {
  source?.close()
  const current = selected.value
  if (!current) {
    return
  }

  streaming.value = true
  const eventSource = new EventSource(`/api/agent/incidents/${current.id}/stream`)
  source = eventSource

  eventSource.onopen = () => {
    streaming.value = true
  }

  eventSource.onmessage = (message) => {
    try {
      const event = JSON.parse(message.data) as AgentEvent
      if (!events.value.some((item) => item.seq === event.seq)) {
        events.value.push(event)
      }
      if (
        ['proposal', 'awaiting_approval', 'approval_resolved', 'remediation_executed',
          'remediation_failed', 'run_finished', 'error'].includes(event.type)
      ) {
        void refreshSelected()
      }
    } catch {
      // ignore malformed event
    }
  }

  eventSource.onerror = () => {
    streaming.value = false
  }
}

async function refreshSelected() {
  const current = selected.value
  if (!current) {
    return
  }
  try {
    const updated = await api.incident(current.id)
    selected.value = updated
    const index = incidents.value.findIndex((item) => item.id === updated.id)
    if (index >= 0) {
      incidents.value[index] = updated
    }
  } catch (value) {
    error.value = messageOf(value)
  }
}

async function createDemo() {
  creating.value = true
  error.value = ''
  try {
    const incident = await api.createDemo()
    await loadIncidents()
    await selectIncident(incident)
  } catch (value) {
    error.value = messageOf(value)
  } finally {
    creating.value = false
  }
}

async function approve(approved: boolean) {
  const current = selected.value
  if (!current) {
    return
  }
  try {
    await api.approve(current.id, approved)
    await refreshSelected()
  } catch (value) {
    error.value = messageOf(value)
  }
}

onMounted(async () => {
  try {
    await loadIncidents()
    if (incidents.value.length > 0) {
      await selectIncident(incidents.value[0])
    }
  } catch (value) {
    error.value = messageOf(value)
  }
})

onBeforeUnmount(() => {
  source?.close()
})
</script>

<template>
  <div class="app">
    <header class="topbar">
      <div class="brand">
        <div class="logo">IC</div>
        <div>
          <h1>Incident Copilot</h1>
          <p>Spring Cloud 微服务事故排查 Agent · 工具调用 / SSE / 人工审批</p>
        </div>
      </div>
      <div class="actions">
        <span :class="['live', { on: streaming }]">{{ streaming ? 'SSE 已连接' : 'SSE 未连接' }}</span>
        <button class="ghost" @click="loadIncidents">刷新</button>
        <button class="primary" :disabled="creating" @click="createDemo">
          {{ creating ? '注入故障中…' : '创建演示事故' }}
        </button>
      </div>
    </header>

    <main class="layout">
      <aside class="sidebar">
        <div class="sidebar-title">事故列表 <span>{{ incidents.length }}</span></div>
        <button
          v-for="incident in incidents"
          :key="incident.id"
          :class="['incident-item', { active: selected?.id === incident.id }]"
          @click="selectIncident(incident)"
        >
          <span :class="['dot', incident.status.toLowerCase()]"></span>
          <span class="incident-copy">
            <strong>{{ incident.alert.title }}</strong>
            <small>{{ incident.alert.service }} · {{ formatTime(incident.createdAt) }}</small>
          </span>
          <span :class="['status', incident.status.toLowerCase()]">{{ statusLabel(incident.status) }}</span>
        </button>
        <div v-if="!incidents.length" class="empty">暂无事故。点击右上角「创建演示事故」。</div>
      </aside>

      <section class="content">
        <div v-if="error" class="error">{{ error }}</div>

        <template v-if="selected">
          <div class="alert-card">
            <div class="alert-main">
              <div class="eyebrow">{{ selected.alert.service }} · {{ selected.alert.severity }}</div>
              <h2>{{ selected.alert.title }}</h2>
              <p>{{ selected.alert.description }}</p>
            </div>
            <div class="alert-side">
              <span :class="['status', selected.status.toLowerCase()]">{{ statusLabel(selected.status) }}</span>
              <small>#{{ selected.id.slice(0, 8) }}</small>
              <small>{{ formatTime(selected.createdAt) }}</small>
            </div>
          </div>

          <div v-if="selected.status === 'AWAITING_APPROVAL' && selected.proposal" class="approval-card">
            <div>
              <div class="eyebrow">需要人工审批</div>
              <h3>{{ selected.proposal.action }} → {{ selected.proposal.target }}</h3>
              <p>{{ selected.proposal.rationale }}</p>
              <span class="risk">风险 {{ selected.proposal.risk }}</span>
            </div>
            <div class="approval-actions">
              <button class="approve" @click="approve(true)">批准并执行</button>
              <button class="reject" @click="approve(false)">拒绝</button>
            </div>
          </div>

          <div v-if="selected.summary" class="summary">
            <div class="eyebrow">最终结论</div>
            <p>{{ selected.summary }}</p>
          </div>

          <div class="timeline">
            <div v-for="event in events" :key="event.seq" :class="['event', event.type]">
              <div class="event-head">
                <span class="event-type">{{ eventLabel(event.type) }}</span>
                <span class="event-time">{{ formatTime(event.at) }} · #{{ event.seq }}</span>
              </div>

              <template v-if="event.type === 'run_started'">
                <p>模型 <code>{{ event.data.model }}</code>，最大推理步数 {{ event.data.maxSteps }}。</p>
              </template>
              <template v-else-if="event.type === 'assistant_message'">
                <p class="message">{{ event.data.content }}</p>
              </template>
              <template v-else-if="event.type === 'tool_call'">
                <div class="tool-title">调用 <code>{{ event.data.name }}</code></div>
                <pre>{{ pretty(event.data.arguments) }}</pre>
              </template>
              <template v-else-if="event.type === 'tool_result'">
                <div class="tool-title">
                  返回 <code>{{ event.data.name }}</code>
                  <span :class="['ok', { bad: !event.data.ok }]">{{ event.data.ok ? 'OK' : 'ERROR' }}</span>
                  <span class="duration">{{ event.data.durationMs }}ms</span>
                </div>
                <pre v-if="event.data.ok">{{ event.data.output }}</pre>
                <pre v-else class="bad-output">{{ event.data.error }}</pre>
              </template>
              <template v-else-if="event.type === 'proposal'">
                <p><strong>{{ event.data.proposal.action }}</strong> → {{ event.data.proposal.target }}</p>
                <p class="muted">{{ event.data.proposal.rationale }}</p>
              </template>
              <template v-else-if="event.type === 'awaiting_approval'">
                <p>已暂停执行，等待人工审批。超时时间 {{ event.data.timeoutSeconds }} 秒。</p>
              </template>
              <template v-else-if="event.type === 'approval_resolved'">
                <p>{{ event.data.approved ? '人工已批准，开始执行修复。' : '人工已拒绝，Agent 停止。' }}</p>
              </template>
              <template v-else-if="event.type === 'remediation_executed'">
                <p>修复已执行：</p>
                <pre>{{ event.data.result }}</pre>
              </template>
              <template v-else-if="event.type === 'remediation_failed'">
                <p class="bad-output">{{ event.data.error }}</p>
              </template>
              <template v-else-if="event.type === 'run_finished'">
                <p><strong>{{ event.data.status }}</strong> · {{ event.data.summary }}</p>
              </template>
              <template v-else-if="event.type === 'error'">
                <p class="bad-output">{{ event.data.message }}</p>
              </template>
              <template v-else-if="event.type === 'incident_created'">
                <p>告警已进入事故队列。</p>
              </template>
            </div>

            <div v-if="!events.length" class="empty">等待 Agent 事件…</div>
          </div>
        </template>

        <div v-else class="empty-main">选择左侧事故，查看 Agent 的取证与推理过程。</div>
      </section>
    </main>
  </div>
</template>
