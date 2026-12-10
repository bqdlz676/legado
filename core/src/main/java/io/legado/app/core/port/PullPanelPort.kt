package io.legado.app.core.port

/**
 * 下拉面板交互端口（FU-212：面板偏移 + 相态快照；吸附口径与 FU-203 [SheetPort] 共用）。
 *
 * 为什么需要它：下拉面板的跟手偏移与松手落点若由各视觉件自判阈值，吸附点口径会散到
 * 多处。本端口只声明快照 [PullPanelHostState]（偏移 px + 相态枚举）；松手吸附判定
 * 委托 [SheetPort.settle] 的既有口径完成，本件**不另立阈值 / 速度常量**。
 *
 * 〔职责边界〕本件不算遮罩透明度、不画拖拽条、不做返回键吞并；阈值单一源仍在
 * `core/host/SheetHostContract.kt`（`DISMISS_THRESHOLD` /
 * `DISMISS_VELOCITY_PX_PER_SEC`），本端口不镜像第二份常数。
 *
 * 〔单位口径·硬闸〕[PullPanelHostState.offsetPx] 一律像素（px），不是 dp；
 * [settle] 速度入参单位 px/s（正值向下），与 [SheetPort] 同口径。
 *
 * 〔纯度口径〕零平台包 / ui 包 import；快照不可变。
 */
interface PullPanelPort {

    /** 当前面板快照；不可变。 */
    fun snapshot(): PullPanelHostState

    /**
     * 松手吸附判定：复用 [SheetPort] 的吸附口径给出落点；本端口不比较阈值。
     *
     * @param offsetPx 当前跟手偏移（px，非 dp）
     * @param velocityPxPerSec 松手瞬间垂直速度（px/s，正值向下）
     * @param sheet 共用吸附口径的半屏端口实现；落点枚举由其 [SheetPort.settle] 结果映射。
     */
    fun settle(offsetPx: Int, velocityPxPerSec: Float, sheet: SheetPort): PullPanelHostState
}

/** 面板相态枚举：收起 / 停靠 / 全展 / 甩关；与 [SheetSettle] 一一映射，禁另造档位。 */
enum class PullPanelMode { COLLAPSED, ANCHORED, EXPANDED, DISMISSED }

/**
 * 下拉面板快照（纯数据，不携平台句柄）。
 *
 * @property offsetPx 当前偏移像素（px）；本字段单位是像素，禁止传 dp 值。
 * @property mode 松手后相态；见 [PullPanelMode]。
 */
data class PullPanelHostState(
    val offsetPx: Int,
    val mode: PullPanelMode,
)

/**
 * [SheetSettle] → [PullPanelMode] 纯映射；分支一一对应，不夹带阈值判定。
 * 共用 FU-203 吸附口径的落点翻译，禁止在本映射内新增档位。
 */
internal fun SheetSettle.toPullPanelMode(): PullPanelMode = when (this) {
    SheetSettle.COLLAPSED -> PullPanelMode.COLLAPSED
    SheetSettle.PARTIAL -> PullPanelMode.ANCHORED
    SheetSettle.EXPANDED -> PullPanelMode.EXPANDED
    SheetSettle.DISMISSED -> PullPanelMode.DISMISSED
}
