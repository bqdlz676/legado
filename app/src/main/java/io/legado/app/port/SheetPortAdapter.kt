package io.legado.app.port

import io.legado.app.core.port.SheetPort

/**
 * [SheetPort] 的 app 侧桥接实现：把端口偏移快照 / 吸附判定接到既有半屏视觉件。
 *
 * 〔既有实现命中行·查重留痕〕
 * - `app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt:58-77`
 *   极简默认渲染：visible / onDismiss / title / model / host / content 入参，
 *   内部接 `SheetHostContract.HostState` 与 `SheetHostReducer`；
 * - `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:94`
 *   `DISMISS_THRESHOLD`、`:98` `DISMISS_VELOCITY_PX_PER_SEC`、`:102`
 *   `MAX_HEIGHT_FRACTION` 阈值单一源；
 * - `app/src/main/java/io/legado/app/ui/components/HalfSheetModel.kt:25-88`
 *   冻结对照件 `HalfSheetAnchors`，阈值回指 core 契约。
 *
 * 〔接线口径〕本 Adapter 委托端口完成阻尼 / 吸附判定；视觉侧只消费快照偏移（px），
 * 不自行比较阈值。遮罩透明度、金杠、返回键吞并归既有 reducer 与视觉件，本件不重算。
 * Compose 绑定点留待调用方改造单按 R3 处理，本件不改既有调用行。
 */
class SheetPortAdapter(
    private val delegate: SheetPort,
) : SheetPort by delegate {

    /** 当前跟手偏移（px，非 dp）；透出给视觉侧做位移，单位口径与端口一致。 */
    fun currentOffsetPx(): Int = delegate.snapshot().offsetPx
}
