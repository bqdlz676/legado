package io.legado.app.core.port

/**
 * 半屏容器行为端口（FU-203，纯 JVM 接缝端口，实现可换）。
 *
 * 〔为什么需要它〕半屏 Sheet 的跟手偏移与松手落点若由视觉侧自判阈值，拖拽阻尼 /
 * 吸附点口径会散到各页。既有视觉件 `app/src/main/java/io/legado/app/ui/components/
 * InkHalfSheetBare.kt:58` 接 `core/host/SheetHostContract.kt:26` reducer，阈值常量镜像在
 * `SheetHostContract.kt:94`（低段阈值）/ `:98`（甩关速度）/ `:102`（高度上限）。
 * 本端口把「偏移快照 + 松手吸附判定」收口到可换接缝：阻尼曲线与吸附点由本端口给，
 * 视觉侧不判阈值。
 *
 * 〔职责边界〕
 * - 本件：[SheetState] 快照（偏移 px + 吸附点枚举）+ 吸附判定 + 内存假件；不算遮罩
 *   透明度、不画金杠、不做返回键吞并。
 * - 对照组：`core/host/SheetHostContract.kt` 是开合 / 速度阈值 reducer；
 *   `core/bubble/BubbleSheetStint.kt:379` `enum class SheetState` 是气泡抽屉相态枚举
 *   （不同域、不同型，不并入本件）；全仓无既有 `*SheetPort`，不挂 2 后缀。
 *
 * 〔单位口径·硬闸〕[SheetState.offsetPx] 一律像素（px），不是 dp；调用方不得把 dp 值
 * 塞进本字段。[settle] 的速度入参单位 px/s（正值向下），与 SheetHostContract 同口径。
 *
 * 〔纯度口径〕零 `android.*` / `io.legado.app.ui.*` import；快照不可变。
 */
interface SheetPort {

    /** 当前半屏快照；不可变。 */
    fun snapshot(): SheetState

    /**
     * 松手吸附判定：由端口按登记的吸附点与阻尼口径给出落点；视觉侧只消费返回的
     * [SheetState]，不自行比较阈值 / 速度。
     *
     * @param offsetPx 当前跟手偏移（px，非 dp）
     * @param velocityPxPerSec 松手瞬间垂直速度（px/s，正值向下）
     */
    fun settle(offsetPx: Int, velocityPxPerSec: Float): SheetState
}

/** 吸附点枚举：收起 / 半屏停靠 / 全展 / 甩关落底；落点集合封闭，禁视觉侧另造档位。 */
enum class SheetSettle { COLLAPSED, PARTIAL, EXPANDED, DISMISSED }

/**
 * 半屏快照（纯数据，不携平台句柄）。
 *
 * @param offsetPx 当前偏移像素（px）；本字段单位是像素，禁止传 dp 值。
 * @param settle 松手后吸附点；见 [SheetSettle]。
 */
data class SheetState(
    val offsetPx: Int,
    val settle: SheetSettle,
)

/**
 * 内存假件：吸附点阈值按构造注入（px），判定为纯函数式推演；非生产实现。
 *
 * @param initial 初始快照。
 * @param partialAnchorPx 半屏停靠锚点偏移（px）；偏移未达锚点落 [SheetSettle.PARTIAL]。
 * @param dismissVelocityPxPerSec 快速甩关速度阈值（px/s，正值向下）；高于即
 *   [SheetSettle.DISMISSED]。
 */
class FakeSheetPort(
    private val initial: SheetState,
    private val partialAnchorPx: Int,
    private val dismissVelocityPxPerSec: Float,
) : SheetPort {

    private var state: SheetState = initial

    override fun snapshot(): SheetState = state

    override fun settle(offsetPx: Int, velocityPxPerSec: Float): SheetState {
        val next = when {
            offsetPx <= 0 -> SheetState(offsetPx = 0, settle = SheetSettle.COLLAPSED)
            velocityPxPerSec > dismissVelocityPxPerSec ->
                SheetState(offsetPx = 0, settle = SheetSettle.DISMISSED)
            offsetPx < partialAnchorPx ->
                SheetState(offsetPx = partialAnchorPx, settle = SheetSettle.PARTIAL)
            else -> SheetState(offsetPx = offsetPx, settle = SheetSettle.EXPANDED)
        }
        state = next
        return next
    }
}
