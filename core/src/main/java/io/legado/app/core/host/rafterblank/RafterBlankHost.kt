package io.legado.app.core.host.rafterblank

import kotlin.math.abs

/**
 * 椽·空态兜底主机：六类异常输入各给一个确定的可见结果对象。
 *
 * 纯 JVM；nowMs 由调用方注入，主机不持有可变时钟。
 * 兜底原则：不返回 null、不崩溃；任何输入都落到 Ready / Degraded / Empty / Failed 之一。
 */
class RafterBlankHost {

    private companion object {
        /** 跨度大于此值（米）视为极跨，椽长按常规断面不足以支承。 */
        const val OVER_SPAN = 12.0

        /** 椽宽小于此值（米，约 6 厘米）视为极窄，握钉与受剪都不足。 */
        const val NARROW_WIDTH = 0.06

        /** 跨度为零的判定容差，吸收浮点误差。 */
        const val ZERO_EPS = 1e-9
    }

    /**
     * 由构件列表自动识别兜底场景。
     *
     * 判定优先级（高到低）：空列表 → 尺寸全 NaN → 单构件 → 跨度为 0 → 极跨 → 极窄。
     * 优先级先于特征重叠：单构件必然谈不上跨度分布，故先判单构件，保证两个场景码都可达。
     */
    fun resolve(samples: List<BlankSample>, nowMs: Long): BlankState {
        if (samples.isEmpty()) {
            return BlankState.Degraded(modelFor(1, nowMs), "empty_list")
        }
        if (allSizeNaN(samples)) {
            return BlankState.Degraded(modelFor(4, nowMs), "all_size_nan")
        }
        if (samples.size == 1) {
            return BlankState.Degraded(modelFor(2, nowMs), "single_member")
        }
        if (samples.any { abs(it.span) <= ZERO_EPS }) {
            return BlankState.Degraded(modelFor(3, nowMs), "span_zero")
        }
        if (samples.any { it.span > OVER_SPAN }) {
            return BlankState.Degraded(modelFor(5, nowMs), "over_span")
        }
        if (samples.any { it.width < NARROW_WIDTH }) {
            return BlankState.Degraded(modelFor(6, nowMs), "narrow_member")
        }
        return BlankState.Ready(modelFor(0, nowMs))
    }

    /** 按场景码直接取兜底对象；码 1–6 合法，其余记 Failed。 */
    fun resolveCode(code: Int, nowMs: Long): BlankState {
        if (code !in 1..6) {
            return BlankState.Failed(reason = "scene_unknown", nowMs = nowMs)
        }
        return BlankState.Degraded(modelFor(code, nowMs), "explicit_scene")
    }

    /** 尺寸全 NaN：每条构件的跨度、宽、厚都不是数值。 */
    private fun allSizeNaN(samples: List<BlankSample>): Boolean =
        samples.all { it.span.isNaN() && it.width.isNaN() && it.depth.isNaN() }

    /** 场景码到兜底文案的唯一映射；新增场景只改这一张表。 */
    private fun modelFor(code: Int, nowMs: Long): BlankModel = when (code) {
        1 -> BlankModel(
            code = 1,
            key = "rafter.blank.empty_list",
            title = "椽件清单为空",
            suggestion = "还没有列入任何椽构件：请先排布椽位，再回看断面与间距。",
            visible = true,
            nowMs = nowMs,
        )
        2 -> BlankModel(
            code = 2,
            key = "rafter.blank.single",
            title = "只有一根椽件",
            suggestion = "单根椽件看不出排布与受力：请再补几根同档椽件对照。",
            visible = true,
            nowMs = nowMs,
        )
        3 -> BlankModel(
            code = 3,
            key = "rafter.blank.span_zero",
            title = "跨度为零",
            suggestion = "椽跨量成了零：请复核支点间距，确认两端支座读取成功。",
            visible = true,
            nowMs = nowMs,
        )
        4 -> BlankModel(
            code = 4,
            key = "rafter.blank.all_nan",
            title = "尺寸无法读取",
            suggestion = "椽件尺寸缺失成非数值：请重新量取跨度、宽与厚，确认读数成功。",
            visible = true,
            nowMs = nowMs,
        )
        5 -> BlankModel(
            code = 5,
            key = "rafter.blank.over_span",
            title = "跨度过于悬殊",
            suggestion = "椽跨过大：需加大椽断面或增设椽钉 / 檩条分担，避免挠度过限。",
            visible = true,
            nowMs = nowMs,
        )
        6 -> BlankModel(
            code = 6,
            key = "rafter.blank.narrow",
            title = "椽身过于窄薄",
            suggestion = "椽宽不足：握钉与受剪偏弱，请换用更宽一档的椽料。",
            visible = true,
            nowMs = nowMs,
        )
        else -> BlankModel(
            code = 0,
            key = "rafter.blank.normal",
            title = "椽件排布正常",
            suggestion = "椽跨与断面都在合理区间。",
            visible = false,
            nowMs = nowMs,
        )
    }
}
