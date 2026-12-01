# Incident Copilot

> 给 Spring Cloud 微服务加一个会查指标、会看日志、会查发布记录、会读运行手册，但在执行危险动作前必须停下来等人审批的 AI Agent。

这不是一个“把日志丢给大模型总结”的 Demo，而是一条完整的事故处置链路：

**告警 → 工具取证 → 根因定位 → 修复建议 → 人工审批 → 执行回滚 → 最终结论**

项目包含完整的后端、前端、故障注入、运行手册、单元测试和可复现的演练脚本。默认使用确定性的 Mock LLM，不配置 API Key 也能跑通全流程。

![架构图](docs/architecture.png)

## 目录

- [为什么不是聊天框](#为什么不是聊天框)
- [技术栈](#技术栈)
- [模块与目录](#模块与目录)
- [快速开始](#快速开始)
- [一键事故演练](#一键事故演练)
- [接入真实大模型](#接入真实大模型)
- [核心设计](#核心设计)
- [API](#api)
- [测试与演练结果](#测试与演练结果)
- [生产化清单](#生产化清单)
- [License](#license)

## 为什么不是聊天框

把告警文本直接发给 LLM，得到的往往是“建议检查日志和监控”这类正确但无用的回答。真正能减轻 on-call 负担的 Agent 需要满足四个条件：

1. **证据可追溯**：每个结论都能对应到一次工具调用和一份原始返回。
2. **动作受约束**：模型不能自由调用任意 HTTP 接口，只能从白名单动作里选。
3. **危险动作有人把关**：回滚、重启必须经过人工审批，审批记录进入事故时间线。
4. **过程可恢复**：前端断线重连后能补回完整的推理过程，而不是刷新页面就丢事件。

这个项目把这四件事都做成了代码。

## 技术栈

| 层 | 技术 |
| --- | --- |
| 后端 | Java 17、Spring Boot 3.3.5、Spring Cloud 2023.0.3 |
| 网关 | Spring Cloud Gateway |
| Agent | 自研 Agent Loop、Tool Registry、OpenAI Chat Completions 兼容客户端、Mock LLM |
| 流式 | Spring MVC `SseEmitter` + `EventSource`，支持 `Last-Event-ID` 重放 |
| 前端 | Vue 3 + Vite + TypeScript；React 18 + Vite + TypeScript |
| 测试 | JUnit 5、AssertJ，18 个单元测试 |
| 构建 | Maven 多模块、npm |

## 模块与目录

```text
incident-copilot/
├── common/                 # Alert / AgentEvent / ToolCall / RemediationProposal 等共享契约
├── gateway/                # Spring Cloud Gateway，统一入口与 CORS
├── order-service/          # 订单服务：调用支付、指标、日志、故障注入
├── payment-service/        # 支付服务：慢调用/错误注入、指标、日志
├── agent-service/          # Agent 核心：LLM、工具、SSE、审批门、事故 API
│   ├── core/               # AgentRunner / IncidentService / ApprovalGate / EventBus
│   ├── llm/                # Mock LLM 与 OpenAI 兼容客户端
│   ├── tool/               # 6 个工具 + 注册表 + 运行手册检索
│   └── resources/          # system prompt、runbooks
├── web-vue/                # Vue3 事故控制台（5173）
├── web-react/              # React 实时控制台（5174）
├── scripts/                # 启动、停止、一键演练
└── docs/                   # 架构图与界面截图
```

## 快速开始

### 1. 环境要求

- JDK 17+
- Maven 3.9+
- Node.js 18+

### 2. 构建后端

```bash
mvn -DskipTests package
```

### 3. 启动四个服务

```bash
./scripts/run-all.sh
```

脚本会启动：

| 服务 | 端口 | 说明 |
| --- | --- | --- |
| gateway | 8080 | 统一入口 |
| order-service | 8081 | 订单服务 |
| payment-service | 8082 | 支付服务 |
| agent-service | 8083 | Agent 核心 |

### 4. 启动前端（任选一个）

Vue3 控制台：

```bash
cd web-vue
npm install
npm run dev
# http://localhost:5173
```

React 控制台：

```bash
cd web-react
npm install
npm run dev
# http://localhost:5174
```

打开页面后点击右上角「创建演示事故」，等待状态变成「待审批」，再点击「批准并执行」。

## 一键事故演练

不打开前端也可以完整跑一遍：

```bash
./scripts/demo.sh
```

脚本会：

1. 把 payment-service 注入 `SLOW`，把 order-service 注入 `PAYMENT_TIMEOUT`。
2. 制造 20 次故障流量，让指标和日志有真实样本。
3. 创建 P1 事故并启动 Agent。
4. 轮询状态，遇到 `AWAITING_APPROVAL` 自动批准。
5. 打印最终事故 JSON。

也可以手动执行：

```bash
# 创建演示事故
curl -X POST http://localhost:8080/api/agent/demo/incidents

# 查看事故
curl http://localhost:8080/api/agent/incidents/{id}

# 订阅 SSE（会补发历史事件）
curl -N http://localhost:8080/api/agent/incidents/{id}/stream

# 审批
curl -X POST http://localhost:8080/api/agent/incidents/{id}/approve \
  -H 'Content-Type: application/json' \
  -d '{"approved":true}'
```

## 接入真实大模型

默认 `app.llm.mock=true`，使用确定性的 Mock LLM，方便离线演示和测试。接入 OpenAI 兼容模型只需两个环境变量：

```bash
APP_LLM_MOCK=false \
LLM_API_KEY=sk-xxx \
java -jar agent-service/target/agent-service-1.0.0.jar
```

默认配置面向 DeepSeek：

```yaml
app:
  llm:
    mock: false
    base-url: https://api.deepseek.com
    model: deepseek-chat
    chat-path: /chat/completions
```

切换到 OpenAI：

```bash
APP_LLM_MOCK=false \
APP_LLM_BASE_URL=https://api.openai.com/v1 \
APP_LLM_MODEL=gpt-4o-mini \
LLM_API_KEY=sk-xxx \
java -jar agent-service/target/agent-service-1.0.0.jar
```

也可以把 `base-url` 指向 Qwen、vLLM、Ollama 等任意 OpenAI Chat Completions 兼容端点。客户端只依赖 `RestClient + Jackson`，没有额外 SDK 绑定。

## 核心设计

### 1. Agent Loop

`AgentRunner` 是一个受约束的 ReAct 循环：

```text
system prompt + 告警
      │
      ▼
LLM 返回 content / tool_calls
      │
      ├── 没有工具调用 ──> 输出最终结论，事故 RESOLVED
      │
      └── 有工具调用
             │
             ▼
        ToolRegistry 执行（硬超时 + 错误隔离 + 输出截断）
             │
             ▼
        工具结果回填 messages，继续下一轮
             │
             └── propose_remediation ──> 打开审批门，阻塞等待
```

关键点：

- `maxSteps` 默认 8，防止模型无限循环。
- 每次工具调用都有独立超时（默认 3 秒），超时会以错误结果回填，而不是让整个 Agent 崩掉。
- 工具输出超过 4000 字符会截断，避免上下文被一份巨大日志撑爆。
- 工具失败会明确告诉模型“哪条证据链断了”，模型可以换工具继续查。

核心代码：`agent-service/src/main/java/com/incidentcopilot/agent/core/AgentRunner.java`

### 2. 工具协议

6 个工具全部实现同一个接口：

| 工具 | 作用 |
| --- | --- |
| `get_service_health` | 健康状态、故障模式、运行时长 |
| `query_metrics` | P50/P95/P99、错误率、QPS、连接池 |
| `search_logs` | 按关键字检索日志 |
| `recent_deploys` | 最近发布记录与变更说明 |
| `search_runbooks` | 关键词加权检索运行手册（轻量 RAG） |
| `propose_remediation` | 提交修复建议，等待审批 |

`ToolRegistry` 负责：

- 只允许调用注册过的工具，未知工具直接拒绝。
- 参数必须是合法 JSON。
- 每个调用在独立线程池执行，有硬超时。
- 异常转成 `ToolResult.error`，不向上抛。
- 输出统一截断。

核心代码：`agent-service/src/main/java/com/incidentcopilot/agent/tool/ToolRegistry.java`

### 3. 人工审批门

`propose_remediation` 只生成建议，不执行。`AgentRunner` 解析出 `RemediationProposal` 后：

1. 事故状态切到 `AWAITING_APPROVAL`。
2. 通过 SSE 推送 `proposal` 和 `awaiting_approval`。
3. 当前 Agent 线程阻塞在 `CompletableFuture.get(timeout)`。
4. 前端调用 `/approve`，`ApprovalGate.resolve` 唤醒线程。
5. 批准后才调用 `HttpRemediationExecutor`，且动作必须在白名单内。

默认审批超时 10 分钟，超时按拒绝处理。审批结果会作为事件写入事故时间线。

核心代码：

- `core/ApprovalGate.java`
- `core/HttpRemediationExecutor.java`
- `web/IncidentController.java`

### 4. SSE 与断线重放

`IncidentEventBus` 做了两件事：

- 实时把事件推给所有 `SseEmitter`。
- 保留每个事故最近 500 条事件；`EventSource` 重连时自动带 `Last-Event-ID`，服务端从该序号之后补发。

事件类型：

```text
incident_created -> run_started -> assistant_message
-> tool_call -> tool_result -> ...
-> proposal -> awaiting_approval -> approval_resolved
-> remediation_executed -> assistant_message -> run_finished
```

前端只消费这一条事件流，Vue 和 React 两种 UI 完全解耦于后端。

### 5. 可复现的故障演练

`DemoService` 通过内部管理接口注入故障：

- payment-service `SLOW`：每次支付 sleep 1500ms。
- order-service `PAYMENT_TIMEOUT`：订单服务自身排队 350ms，再用 800ms 读超时调用支付。

由于 800ms < 1500ms，order-service 会稳定产生 `Read timed out`，指标、日志、发布记录三条证据自然对齐：

| 证据 | 内容 |
| --- | --- |
| order 指标 | P99 约 1.2s，错误率 100%，连接池 pending 7 |
| payment 指标 | P99 约 1507ms，连接池 active 27/30 |
| order 日志 | `payment call error: Read timed out` |
| 发布记录 | payment-service v2.3.1，25 分钟前，readTimeout 800ms → 1500ms |
| 运行手册 | 支付超时与连接池耗尽排查手册 |

Agent 不需要“猜”，它只需要按顺序取证。

## API

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| `GET` | `/api/agent/incidents` | 事故列表 |
| `GET` | `/api/agent/incidents/{id}` | 事故详情 |
| `POST` | `/api/agent/alerts` | 告警 webhook，创建并启动 Agent |
| `POST` | `/api/agent/incidents/{id}/approve` | 人工审批 `{"approved":true}` |
| `GET` | `/api/agent/incidents/{id}/stream` | SSE 事件流 |
| `POST` | `/api/agent/demo/incidents` | 一键注入故障并创建事故 |
| `GET` | `/api/order/orders/{id}` | 订单接口（会调用支付） |
| `GET` | `/api/payment/payments/{id}` | 支付接口 |
| `POST` | `/internal/admin/fault` | 演示用故障注入（需内网/鉴权） |

告警 webhook 示例：

```bash
curl -X POST http://localhost:8080/api/agent/alerts \
  -H 'Content-Type: application/json' \
  -d '{
    "service": "order-service",
    "severity": "P1",
    "title": "订单接口 P99 超过 1s",
    "description": "近 5 分钟 P99 1.2s，5xx 比例升高"
  }'
```

## 测试与演练结果

### 单元测试

```text
Tests run: 18, Failures: 0, Errors: 0, Skipped: 0
```

覆盖：

- Agent 循环：工具调用、审批通过、审批拒绝
- 工具注册表：未知工具、非法 JSON、硬超时、输出截断、重名
- 审批门：批准、拒绝、超时、未知事故
- 运行手册检索：排序、无匹配
- SSE 事件历史：按 `Last-Event-ID` 重放
- Mock LLM：固定调查序列
- 指标窗口：P50/P95/P99、错误率、空窗口

### 一次真实演练

第二次演练的指标（两次演练累计 40 个请求）：

```json
{
  "order-service": {
    "requests": 40,
    "p50Ms": 1156.0,
    "p95Ms": 1198.0,
    "p99Ms": 1201.0,
    "errorRate": 1.0,
    "pool": {"active": 18, "max": 20, "pending": 7}
  },
  "payment-service": {
    "requests": 40,
    "p50Ms": 1504.0,
    "p95Ms": 1507.0,
    "p99Ms": 1507.0,
    "pool": {"active": 27, "max": 30, "pending": 11}
  }
}
```

Agent 的最终结论：

> 根因定位：payment-service 在 25 分钟前发布的 v2.3.1 将支付网关 readTimeout 从 800ms 调整为 1500ms，导致 order-service 的 800ms 读超时被稳定触发，订单接口 P99 升至约 1.2s 且 5xx 升高。修复建议已执行：回滚 payment-service 到 v2.3.0。建议继续观察 10 分钟支付 P99、order-service 5xx 比例和连接池 pending 数，确认恢复后再关闭事故。

![待审批](docs/approval.png)

![最终结论](docs/resolved.png)

## 生产化清单

这个仓库是完整可运行的实战项目，但上生产前还需要补齐：

- **鉴权与租户隔离**：`/internal/**` 必须走内网、mTLS 或网关鉴权；事故 API 接入公司 SSO。
- **工具权限**：只读工具与写工具分开授权；写工具默认全部需要审批。
- **审计**：把 `AgentEvent` 持久化到数据库或事件总线，保留工具入参、返回、审批人、执行结果。
- **幂等**：审批接口与修复执行加幂等键，避免重复点击导致重复回滚。
- **限流与预算**：按事故数/团队限制并发 Agent、LLM token 和工具调用次数。
- **可观测性**：Agent 自身的延迟、工具失败率、审批等待时长、平均步数都要进监控。
- **RAG 升级**：运行手册多了以后，把关键词检索替换成向量检索 + 重排。
- **模型输出校验**：工具参数用 JSON Schema 校验，修复建议再做一层动作白名单校验（本项目已做）。
- **数据脱敏**：日志和指标进入模型前做手机号、身份证、密钥脱敏。

## License

MIT
