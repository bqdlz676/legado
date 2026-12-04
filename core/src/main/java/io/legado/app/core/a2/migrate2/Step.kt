package io.legado.app.core.a2.migrate2

/**
 * 一条可用迁移步骤：把数据从 [from] 版本迁到 [to] 版本。
 *
 * @param id 步骤标识，供排序层引用；不参与版本裁决
 * @param from 起始版本号
 * @param to 目标版本号
 */
data class MigrationStep(
    val id: String,
    val from: Int,
    val to: Int,
)

/**
 * 步骤裁决结论：直达放行 / 缺中间步拒绝 / 回退拒绝。
 *
 * 为什么结论用枚举而不是布尔回执：后续若再加「降级兼容」「人工确认」等裁决分支，
 * 按枚举收口可避免布尔位互相覆盖、语义失焦。
 */
enum class StepReason {
    /** 可直达目标版本，放行执行。 */
    OK,

    /** 跨版本链路上缺中间步骤，到不了目标版本。 */
    GAP,

    /** 请求方向为回退（目标版本低于当前版本），拒绝执行并留痕。 */
    ROLLBACK,
}

/**
 * 迁移裁决回执。
 *
 * 为什么把可达版本与缺号清单一并带出：gap 拒绝时上层不能只知道「迁不过去」，
 * 还要知道链路走到了哪一版、中间断在哪几版，才能决定补步还是告警；回执缺这两项
 * 就只能整链重来。
 *
 * @param requestedFrom 裁决时请求的起始版本
 * @param requestedTo 裁决时请求的目标版本
 * @param accepted 是否放行执行
 * @param reason 裁决结论枚举
 * @param reachableVersion GAP 时可达的最高版本；OK/ROLLBACK 为 null
 * @param gapMissing 链路到不了、落在可达版本之后的版本号
 */
data class StepCheckResult(
    val requestedFrom: Int,
    val requestedTo: Int,
    val accepted: Boolean,
    val reason: StepReason,
    val reachableVersion: Int?,
    val gapMissing: List<Int>,
)

/**
 * 迁移步骤裁决：版本 from→to 可达性检查；回退请求拒绝；缺中间步标 gap。
 *
 * 为什么只做链路上探、不做步骤内容编排：本层回答「这一步能不能走」，真正的数据
 * 变换归各步骤自身；裁决与执行分离，便于上层在拒绝时复用同一套版本口径。
 */
object MigrationStepPlanner {

    /**
     * 检查一次迁移请求是否可放行。
     *
     * @param available 当前可用步骤清单
     * @param from 请求起始版本
     * @param to 请求目标版本
     */
    fun check(available: List<MigrationStep>, from: Int, to: Int): StepCheckResult {
        // 回退请求一律拒绝：旧版数据结构未必能被新步骤逆向解析，不提供隐式回滚。
        if (to < from) {
            return StepCheckResult(
                requestedFrom = from,
                requestedTo = to,
                accepted = false,
                reason = StepReason.ROLLBACK,
                reachableVersion = null,
                gapMissing = emptyList(),
            )
        }

        // 同版本无操作，视为直达放行。
        if (from == to) {
            return StepCheckResult(
                requestedFrom = from,
                requestedTo = to,
                accepted = true,
                reason = StepReason.OK,
                reachableVersion = to,
                gapMissing = emptyList(),
            )
        }

        var current = from
        val walked = mutableSetOf(from)
        while (true) {
            val next = available.firstOrNull { it.from == current } ?: break
            // 链路自环（回到已走过的版本）必须断出，否则裁决死循环；
            // 这种链路上不了目标版本，按 gap 处理。
            if (!walked.add(next.to)) break
            current = next.to
            if (current == to) {
                return StepCheckResult(
                    requestedFrom = from,
                    requestedTo = to,
                    accepted = true,
                    reason = StepReason.OK,
                    reachableVersion = to,
                    gapMissing = emptyList(),
                )
            }
        }

        // 链路走到头也没到目标：可达最高版本为 current，其后的版本号均缺步。
        val gapMissing = (current + 1)..to
        return StepCheckResult(
            requestedFrom = from,
            requestedTo = to,
            accepted = false,
            reason = StepReason.GAP,
            reachableVersion = current,
            gapMissing = gapMissing.toList(),
        )
    }
}
