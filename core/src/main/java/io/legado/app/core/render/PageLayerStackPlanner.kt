package io.legado.app.core.render

/**
 * 阅读页内容元素层栈规划器（纯函数、确定性；零 Android / ui 依赖）。
 *
 * 〔职责〕给定请求层集与预算跳过集，输出 [PageLayerStackState]：装配完成（保留层按固定
 * zOrder 升序 + 跳过清单）或拒绝（带原因码与实测取值）。本件不读时钟、不读平台状态、不绘
 * 制；真实 Canvas 叠放 / RenderEffect 接线归视觉层另单消费。
 *
 * 〔判定顺序〕空集闸 → 重复角色闸 → 不透明度闸（非有限 / 越界）→ 跳过集角色闸 → 固定层序
 * 装配 → 保留层不变量闸（zOrder 升序、角色不重）。任一非法维度落封闭 sealed 分支，不抛裸
 * 异常、不补默认层、不静默降级。
 *
 * 〔幂等口径〕纯函数：同一组请求与跳过集重复规划，状态、字段与事件序列逐项相等；不依赖调用
 * 次序、不保留跨次可变状态、不依赖哈希序（层序固定为 [ContentLayerRole.zOrder] 升序）。
 *
 * 〔与既有件边界〕材质五层混合归 [MaterialCompositeContract]；地图球面层栈归
 * `core/layers/PlanetLayerStackArbiter`；本件只管阅读页内容元素叠放次序与预算跳层。
 */
object PageLayerStackPlanner {

    /**
     * 规划结果：最终状态 + 按序记录的事件序列；事件供接线层追溯判定路径，不参与层序计算。
     *
     * @property state 两态互斥规划结果。
     * @property events 事件序列，末条恒为 [PageLayerStackEvent.DecisionRecorded]。
     */
    data class StackOutcome(
        val state: PageLayerStackState,
        val events: List<PageLayerStackEvent>,
    )

    /**
     * 规划便捷入口：只取最终状态；需要判定路径事件时走 [planWithEvents]。
     *
     * @param requests 请求保留的内容层集；空集直接拒绝。
     * @param skipRoles 预算跳过角色集；被跳角色不出现在保留层表，只进跳过清单。
     */
    fun plan(
        requests: List<ContentLayerRequest>,
        skipRoles: Set<ContentLayerRole> = emptySet(),
    ): PageLayerStackState = planWithEvents(requests, skipRoles).state

    /**
     * 规划全量入口：返回状态与事件序列；纯函数，重复调用结果逐项相等。
     */
    fun planWithEvents(
        requests: List<ContentLayerRequest>,
        skipRoles: Set<ContentLayerRole> = emptySet(),
    ): StackOutcome {
        val events = mutableListOf<PageLayerStackEvent>()
        events += PageLayerStackEvent.RequestsReceived(requests, skipRoles.toList())

        // 空集闸：无任何元素可叠放，属输入非法而非可回退项。
        if (requests.isEmpty()) {
            return reject(
                events,
                "请求层集为空：阅读页无内容元素可叠放，须上层先回传页内元素",
                StackRejectReason.REQUEST_EMPTY,
            )
        }

        // 重复角色闸：同一位层不能请求两次，层位冲突须上层去重。
        val seen = mutableSetOf<ContentLayerRole>()
        for (request in requests) {
            if (!seen.add(request.role)) {
                return reject(
                    events,
                    "角色 ${request.role.title}（zOrder=${request.role.zOrder}）在请求集内重复出现；" +
                        "层位冲突，须上层去重后再提交",
                    StackRejectReason.DUPLICATE_ROLE,
                )
            }
        }

        // 不透明度闸：NaN / ±Infinity / 越出 [0,1] 一律拒绝，不就近夹取凑透明值。
        for (request in requests) {
            val opacity = request.opacity
            if (!opacity.isFinite() ||
                opacity < PageLayerStackThresholds.OPACITY_MIN ||
                opacity > PageLayerStackThresholds.OPACITY_MAX
            ) {
                return reject(
                    events,
                    "角色 ${request.role.title} 不透明度=$opacity（须为闭区间 " +
                        "[${PageLayerStackThresholds.OPACITY_MIN}, ${PageLayerStackThresholds.OPACITY_MAX}] " +
                        "内有限值）；混合比例非法",
                    StackRejectReason.OPACITY_INVALID,
                )
            }
        }

        // 跳过集角色闸：枚举类型下越界角色不可能出现，保留闸位给后续扩展登记。
        for (role in skipRoles) {
            if (role !in ContentLayerRole.values()) {
                return reject(
                    events,
                    "跳过清单引用未登记角色 $role；内核不就近猜层位",
                    StackRejectReason.UNKNOWN_ROLE,
                )
            }
        }

        events += PageLayerStackEvent.ValidityChecked(true, null)

        // 固定层序装配：保留层 = 请求层中不在跳过集内者；按 zOrder 升序，不由入参序决定。
        val retained = requests
            .filter { it.role !in skipRoles }
            .map { ContentStackLayer(it.role, it.role.zOrder, it.opacity) }
            .sortedBy { it.zOrder }
        val skipped = ContentLayerRole.values().filter { it in skipRoles && requests.any { r -> r.role == it } }
            .sortedBy { it.zOrder }
        val skippedUnrequested = skipRoles.filter { role ->
            requests.none { it.role == role }
        }.sortedBy { it.zOrder }

        // 不变量闸：保留层 zOrder 严格升序、角色不重；装配内部出错时落拒绝，不对外发乱序表。
        val orders = retained.map { it.zOrder }
        if (orders != orders.sorted() || retained.map { it.role }.toSet().size != retained.size) {
            return reject(
                events,
                "保留层装配不变量打破：zOrder 须严格升序且角色不重；实测 orders=$orders",
                StackRejectReason.DUPLICATE_ROLE,
            )
        }

        val state = PageLayerStackState.Assembled(
            layers = retained,
            skipped = skipped + skippedUnrequested,
            retainedCount = retained.size,
        )
        events += PageLayerStackEvent.OrderAssembled(retained, state.skipped)
        events += PageLayerStackEvent.DecisionRecorded(state)
        return StackOutcome(state, events)
    }

    private fun reject(
        events: MutableList<PageLayerStackEvent>,
        reason: String,
        code: StackRejectReason,
    ): StackOutcome {
        events += PageLayerStackEvent.ValidityChecked(false, reason)
        val state = PageLayerStackState.Rejected(reason, code)
        events += PageLayerStackEvent.DecisionRecorded(state)
        return StackOutcome(state, events)
    }
}
