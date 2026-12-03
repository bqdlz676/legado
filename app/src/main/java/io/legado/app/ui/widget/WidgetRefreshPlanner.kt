package io.legado.app.ui.widget

/**
 * 部件刷新节流规划器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径（沿 [WidgetRefreshState] 状态件分工边界）：
 *  - 间隔合并：已知上次刷新且距本次不足最小间隔，本次不重绘，落 [WidgetRefreshState.DeferWithinInterval]；
 *    归约多条连续触发时，窗口内被合并的触发计入同一挂起刷新，合并次数可复核；
 *  - 空态降级：条目数为 0 直接落 [WidgetRefreshState.EmptyShelf]，不进入间隔与指纹判定；
 *  - 未变跳过：当前指纹与上一轮一致，落 [WidgetRefreshState.SkippedUnchanged]；
 *  - 拒绝：间隔为负、时钟回拨、条目数为负、触发序列为空各落封闭拒绝分支，不抛裸异常、
 *    不返回 `null`、不静默兜底默认刷新；
 *  - 幂等确定：同输入两次裁决逐字段一致；纯算术与字符串比较，不读全局状态、不保留跨次可变状态。
 *
 * 纯函数：不碰平台 / 网络 / Compose，不取系统时钟，不做 IO。
 */
object WidgetRefreshPlanner {

    /** 空事件序列拒绝时的占位请求快照：无真实输入可留痕，字段取确定性零值，不补默认业务口径。 */
    private val EMPTY_SEQUENCE_REQUEST = WidgetRefreshRequest(
        history = WidgetRefreshHistory.Missing,
        nowMs = 0L,
        minIntervalMs = 0L,
        entryCount = 0,
        fingerprint = "",
        previousFingerprint = "",
    )

    /**
     * 裁决一次刷新触发 → 结论快照；校验失败落 [WidgetRefreshState.Rejected]，接受路径为
     * 立即刷新 / 间隔内合并 / 空态降级 / 未变跳过四族之一。
     *
     * @param request 刷新触发输入快照
     * @return 五族 sealed 结论之一；非法输入不带默认刷新兜底
     */
    fun plan(request: WidgetRefreshRequest): WidgetRefreshState = planOne(request, coalescedCount = 1)

    /**
     * 归约一串刷新事件：依次裁决，末条触发的结论为最终结论；窗口内被合并的触发累计计数，
     * 最终结论仍处于间隔内时，把合并次数回写进挂起结论。
     *
     * @param events 触发事件序列；顺序固定按入参排列，不依赖 hash 序
     * @return 五族 sealed 结论之一；空序列落 [WidgetRefreshRejectReason.TRIGGER_SEQUENCE_EMPTY]
     */
    fun planAll(events: List<WidgetRefreshEvent>): WidgetRefreshState {
        if (events.isEmpty()) {
            return reject(
                reason = WidgetRefreshRejectReason.TRIGGER_SEQUENCE_EMPTY,
                detail = "触发序列为空：没有可裁决的刷新请求，不产出默认刷新动作。",
                request = EMPTY_SEQUENCE_REQUEST,
            )
        }
        var current: WidgetRefreshState = reject(
            reason = WidgetRefreshRejectReason.TRIGGER_SEQUENCE_EMPTY,
            detail = "占位结论：序列未处理。",
            request = EMPTY_SEQUENCE_REQUEST,
        )
        var deferredCount = 0
        for (event in events) {
            when (event) {
                is WidgetRefreshEvent.Trigger -> {
                    val verdict = planOne(event.request, coalescedCount = 1)
                    if (verdict is WidgetRefreshState.DeferWithinInterval) {
                        deferredCount += 1
                    } else if (verdict !is WidgetRefreshState.Rejected) {
                        deferredCount = 0
                    }
                    current = verdict
                }
            }
        }
        if (current is WidgetRefreshState.DeferWithinInterval && deferredCount > 0) {
            current = current.copy(coalescedTriggerCount = deferredCount)
        }
        return current
    }

    /**
     * 单条裁决私有归约：校验顺序写死以保证拒绝原因确定可复现，不随调用面漂移。
     * 校验闸之后按「空态 → 未变 → 首轮 → 间隔节流」固定序裁决。
     */
    private fun planOne(
        request: WidgetRefreshRequest,
        coalescedCount: Int,
    ): WidgetRefreshState {
        validate(request)?.let { return it }

        if (request.entryCount == 0) {
            return WidgetRefreshState.EmptyShelf(request)
        }
        if (request.fingerprint == request.previousFingerprint) {
            return WidgetRefreshState.SkippedUnchanged(
                fingerprint = request.fingerprint,
                request = request,
            )
        }
        return when (request.history) {
            is WidgetRefreshHistory.Missing -> WidgetRefreshState.RefreshNow(
                elapsedMs = 0L,
                firstLaunch = true,
                request = request,
            )
            is WidgetRefreshHistory.Known -> {
                val elapsed = request.nowMs - request.history.lastRefreshMs
                if (elapsed < request.minIntervalMs) {
                    WidgetRefreshState.DeferWithinInterval(
                        remainingMs = request.minIntervalMs - elapsed,
                        coalescedTriggerCount = coalescedCount,
                        request = request,
                    )
                } else {
                    WidgetRefreshState.RefreshNow(
                        elapsedMs = elapsed,
                        firstLaunch = false,
                        request = request,
                    )
                }
            }
        }
    }

    /**
     * 输入校验：按「间隔负值 → 时钟回拨 → 条目数负」固定顺序闸；合法返回 `null`。
     * 顺序写死是为了同一非法输入只产出一枚确定拒绝码，便于测试与日志对账。
     */
    private fun validate(request: WidgetRefreshRequest): WidgetRefreshState.Rejected? {
        if (request.minIntervalMs < 0L) {
            return reject(
                reason = WidgetRefreshRejectReason.MIN_INTERVAL_NEGATIVE,
                detail = "最小间隔 ${request.minIntervalMs} ms < 0：节流窗口无法闭合，交调用方修正阈值口径。",
                request = request,
            )
        }
        val lastMs = (request.history as? WidgetRefreshHistory.Known)?.lastRefreshMs
        if (lastMs != null && request.nowMs < lastMs) {
            return reject(
                reason = WidgetRefreshRejectReason.CLOCK_ROLLBACK,
                detail = "时钟回拨：当前 ${request.nowMs} ms 早于上次刷新 $lastMs ms，先后序倒挂。",
                request = request,
            )
        }
        if (request.entryCount < 0) {
            return reject(
                reason = WidgetRefreshRejectReason.ENTRY_COUNT_NEGATIVE,
                detail = "条目数 ${request.entryCount} < 0：书架条目口径不合法；0 属合法空态。",
                request = request,
            )
        }
        return null
    }

    /** 组装拒绝结论；明细与输入原样保留，便于追溯是哪一处入参触发非法分支。 */
    private fun reject(
        reason: WidgetRefreshRejectReason,
        detail: String,
        request: WidgetRefreshRequest,
    ): WidgetRefreshState.Rejected = WidgetRefreshState.Rejected(
        reason = reason,
        detail = detail,
        request = request,
    )
}
