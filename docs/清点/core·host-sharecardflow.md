# core / host/sharecardflow 类清单（机检）

类 10 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShareHostState` sealed interface，`core/host/sharecardflow/ShareCardFlowHost.kt:16`，文件 192 行 —— 分享卡流程宿主三态：Ready  Empty（无摘录） Failed（携带 reason，可重试）。 为什么不用阶段枚举代替宿主态：阶段机描
- `ShareMark` enum class，`core/host/sharecardflow/ShareCardFlowHost.kt:37`，文件 192 行 —— 事件处置标记：PLAIN 常规；CONSUMED 合法迁移；REJECTED 规则拦截；ILLEGAL 阶段跳步；RETRIED 成功重试。
- `ShareResult` data class，`core/host/sharecardflow/ShareCardFlowHost.kt:51`，文件 192 行 —— 状态机回执：下一态 + 标记 + 是否被消费 + 可读原因；被拒  跳步时阶段保持原样。 @property consumed true =
- `ShareCardFlowHost` class，`core/host/sharecardflow/ShareCardFlowHost.kt:67`，文件 192 行 —— 分享卡导出阶段机（纯 JVM，无渲染、无持久化）。 迁移口径（对应派单 §3 判据）： - 阶段只允许 IDLE→RENDERING→SAV
- `ShareTemplate` enum class，`core/host/sharecardflow/ShareCardFlowModel.kt:12`，文件 76 行 —— 分享卡四模板：绢帛  宣纸  墨爆  暖金。 *
- `ExportStage` enum class，`core/host/sharecardflow/ShareCardFlowModel.kt:21`，文件 76 行 —— 导出五阶段：空闲 → 渲染 → 保存 → 完成；失败为旁路终态，可重试回上一阶段。 *
- `ShareState` data class，`core/host/sharecardflow/ShareCardFlowModel.kt:37`，文件 76 行 —— 导出流程只读快照（不可变，外部只读）。 @property template 当前选中模板；切模板不清空 [excerptCount]。 @
- `ShareEvent` sealed interface，`core/host/sharecardflow/ShareCardFlowModel.kt:44`，文件 76 行 —— 事件封闭集合：上层把用户操作与渲染回调翻译成这些事件，迁移规则收口在 [ShareCardFlowHost]。 *
- `ShareCardFlowStats` data class，`core/host/sharecardflow/ShareCardFlowStats.kt:12`，文件 74 行 —— 分享卡流程统计只读快照（累计计数，不参与状态判定）。 口径（对齐派单 §5 统计契约，按本包取子集）： 事件总数 = Host 收到的每一条
- `ShareCardFlowStatsRecorder` class，`core/host/sharecardflow/ShareCardFlowStats.kt:37`，文件 74 行 —— 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 *
