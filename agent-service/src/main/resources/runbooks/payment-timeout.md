# 支付服务超时与连接池耗尽排查手册

## 适用现象

- order-service 日志出现 `Read timed out`、`connection timeout`、`payment call error`
- payment-service P99 从百毫秒级升到秒级
- 连接池 `active` 接近 `max`，`pending` 持续大于 0
- 故障时间线与 payment-service 最近发布重合

## 排查步骤

1. 调用 `query_metrics` 对比 order-service 与 payment-service 的 P99、错误率和连接池。
2. 调用 `search_logs`，在 order-service 搜索 `timeout`，确认超时发生在上游调用还是下游处理。
3. 调用 `recent_deploys` 查看 payment-service 最近 1 小时的发布记录。
4. 调用 `search_runbooks` 复核回滚策略与审批要求。

## 处置建议

- 如果 payment-service P99 升高且与最近发布强相关，优先 `ROLLBACK_DEPLOY` 到上一个稳定版本。
- 如果连接池 pending 高但发布无关，考虑扩容或调整连接池参数，并观察数据库连接数。
- 回滚后持续观察 10 分钟：payment P99、order 5xx、连接池 pending、支付成功率。

## 证据模板

- 现象：order-service P99 约 1.2s，5xx 接近 100%
- 下游：payment-service P99 约 1500ms，连接池 active 27/30
- 日志：`payment call error: Read timed out`
- 发布：payment-service v2.3.1，25 分钟前，readTimeout 800ms -> 1500ms
