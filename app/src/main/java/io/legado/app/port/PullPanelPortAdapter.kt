package io.legado.app.port

import io.legado.app.core.port.PullPanelHostState
import io.legado.app.core.port.PullPanelMode
import io.legado.app.core.port.PullPanelPort
import io.legado.app.core.port.SheetPort

/**
 * [PullPanelPort] 的唯一生产实现（占位骨架，待 R3 接线）。
 *
 * 现状回源（grep 命中行，供接线对照，本类当前不直调这些件）：
 *  - 拖拽偏移态持有：
 *    `app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt:80`
 *    `var dragOffsetPx by remember { mutableStateOf(0f) }`
 *  - 跟手累加：
 *    `app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt:116`
 *    `if (delta > 0f) dragOffsetPx += delta`
 *  - 偏移渲染：
 *    `app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt:124`
 *    `.offset { IntOffset(0, dragOffsetPx.roundToInt()) }`
 *  - 对照旧件拖拽态：
 *    `app/src/main/java/io/legado/app/ui/components/InkHalfSheet.kt:111`
 *    `var dragOffsetPx by remember { mutableStateOf(0f) }`
 *
 * TODO(R3 接线)：把 `snapshot` / `settle` 桥到上述既有拖拽态；吸附阈值仍走注入的
 * [SheetPort] 实现，本类不另立阈值常量。在核实可调用的既有 API 之前，本类不臆造
 * Composable 状态名。当前实现：快照返回显式失败态收起快照；`settle` 不做阈值判定，
 * 直接回落收起态。core 侧消费方只依赖 [PullPanelPort] 接口，grep 不到本实现类名（R4）。
 */
class PullPanelPortAdapter : PullPanelPort {

    override fun snapshot(): PullPanelHostState =
        PullPanelHostState(offsetPx = 0, mode = PullPanelMode.COLLAPSED)

    override fun settle(
        offsetPx: Int,
        velocityPxPerSec: Float,
        sheet: SheetPort,
    ): PullPanelHostState {
        // TODO(R3)：委托 sheet.settle(offsetPx, velocityPxPerSec) 取吸附落点并映射相态；
        // 无已核实接线前回落显式失败态收起快照，不本地比较阈值 / 速度。
        return PullPanelHostState(offsetPx = 0, mode = PullPanelMode.COLLAPSED)
    }
}
