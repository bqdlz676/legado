package io.legado.app.ui.book.read.ink

import io.legado.app.core.host.gesturetap2.Gesturetap2Host
import io.legado.app.core.host.gesturetap2.Gesturetap2Stats
import io.legado.app.core.host.gesturetap2.Tap2Decision
import io.legado.app.core.host.gesturetap2.Tap2Event
import io.legado.app.core.host.gesturetap2.Tap2Mark
import io.legado.app.core.host.gesturetap2.Tap2Stage
import io.legado.app.core.host.gesturetap2.Tap2State

/**
 * 点按手势判定（偏移 / 可点区域）app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher 依赖）。
 *
 * 口径适配（差异全部收口在本桥，core 与 app 可见行为均不改）：
 * - 偏移：offset = max(|dx|, |dy|)；越过 slopPx 记误触（ACCIDENTAL）；未越且时长 ≥
 *   长按阈值记长按，否则记单击。阈值构造缝注入，默认 core 既有默认（8px、400ms）。
 * - 可点区域：落点是否落在区域矩形内只做整数边界比较；区域宽高非正记不在内。
 * - 拒收：时长非正、阈值为负由 core 落 Failed，不抛异常、不用 null 兜底。
 *
 * 持有方式：桥实例由 View 手势桥接侧持有；Host 为桥内部私有字段。
 */
class Gesturetap2Bridge(
    private val host: Gesturetap2Host = Gesturetap2Host(),
    /** 抖动容差 px（默认 core 既有 8px）。 */
    private val slopPx: Int = 8,
    /** 长按阈值 ms（默认 core 既有 400ms）。 */
    private val longPressMs: Int = 400,
) {

    init {
        host.configure(slopPx, longPressMs)
    }

    /** 一次点按：按下 / 抬起坐标与时刻，外加可点区域矩形（px）。 */
    fun press(
        downX: Int,
        downY: Int,
        downMs: Long,
        upX: Int,
        upY: Int,
        upMs: Long,
        regionX: Int,
        regionY: Int,
        regionW: Int,
        regionH: Int,
    ) {
        host.handle(
            Tap2Event.Press(
                downX, downY, downMs, upX, upY, upMs,
                regionX, regionY, regionW, regionH,
            ),
        )
    }

    /** 复位：回到无样本初始态；累计统计不清零。 */
    fun reset() {
        host.handle(Tap2Event.Reset)
    }

    /** 当前判定快照只读副本。 */
    fun state(): Tap2State = host.state

    /** 判定类别。 */
    fun decision(): Tap2Decision = host.state.decision

    /** 宿主四态。 */
    fun stage(): Tap2Stage = host.stage

    /** 拒收 / 降级原因；正常通过为空串。 */
    fun reason(): String = host.reason

    /** 最近一次处置标记。 */
    fun lastMark(): Tap2Mark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): Gesturetap2Stats = host.stats
}
