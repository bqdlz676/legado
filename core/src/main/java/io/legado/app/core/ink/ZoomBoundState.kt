package io.legado.app.core.ink

/**
 * 双指缩放边界与锚点保持纯 JVM 状态机（core 侧只落不可变快照、封闭事件与封闭结论）。
 *
 * 〔干什么〕把画板双指捏合 / 单指平移的几何约束冻结成一套确定序状态机：缩放因子夹取到
 * [ZoomBoundConfig] 的 [ZoomBoundConfig.minZoom] / [ZoomBoundConfig.maxZoom] 闭区间；
 * 锚点（捏合焦点）必须落在画布含边距的闭区间内；平移量逐轴夹在 ±[ZoomBoundConfig.maxPan]
 * 内；触上限 / 下限后未松手继续顶压计入回弹压力计数，松手（Release）清零。本件只算缩放
 * 夹取、锚点保持换算与平移边界，不碰 `Canvas` / `Path`、不读时钟、不接平台手势源。
 *
 * 〔分工划界〕笔色 / 线宽档表归 [InkBrushState]；采样丢点与间距归 [InkSampleDropFilter]；
 * 笔迹几何与撤销归 `InkSlateModel` / `InkUndoStack`；导出三件契约与位图降采样归 ui 契约层
 * `InkExportPayload`；面板抬升宿主归 `PanelLiftSheetHost`（归属待 B 段接线确认）。本件不管
 * 笔刷命中、不管导出尺寸、不持有 View / Compose 状态。
 *
 * 〔纯 JVM 口径〕不可变数据 + sealed 封闭分支；六类边界各走显式拒绝态或确定序：缩放因子非正、
 * 上下限倒挂、锚点越出画布、平移超上限、倍数超上限、连续缩放未回弹；禁 `null` 兜底、禁裸抛、
 * 禁静默降级。阈值集中在 [ZoomBoundConfig]，改口径只动这一处。core 侧不 import
 * `android.*` / `androidx.*` / `io.legado.app.ui.*`。
 */

/**
 * 缩放边界阈值集中配置；上层只引用本对象，函数体内不散落魔法数。
 *
 * 〔回源〕能锚到既有件 / 规格的逐条标路径行号；规格未给的写兜底取值理由，B 段接线补口径时
 * 只改本类。
 */
data class ZoomBoundConfig(
    /** 缩放因子下限（含）：小于此值按下限夹取。 */
    val minZoom: Float = DEFAULT_MIN_ZOOM,
    /** 缩放因子上限（含）：大于此值按上限夹取。 */
    val maxZoom: Float = DEFAULT_MAX_ZOOM,
    /** 平移量单轴上限（坐标当量，含）：|panX| / |panY| 超过此值落平移拒绝态。 */
    val maxPan: Float = DEFAULT_MAX_PAN,
    /** 锚点内缩边距（坐标当量）：锚点须落在 [margin, 画布尺寸 − margin] 闭区间内。 */
    val anchorMargin: Float = DEFAULT_ANCHOR_MARGIN,
    /** 坐标合法上界（含）：横纵坐标超过此值落锚点越界拒绝态。 */
    val maxCoordinate: Float = DEFAULT_MAX_COORDINATE,
) {
    companion object {
        /** 默认配置实例；单测与接线层可调参 copy 后传入。 */
        val Default: ZoomBoundConfig = ZoomBoundConfig()

        /**
         * 最小缩放 1.0x：兜底值，`docs/落文-规格切片/切片-12-画板InkSlate.md` 无缩放档位
         * 条目；1x 表示不把内容缩小出画布。B 段接入规格档位后只改本常量。
         */
        const val DEFAULT_MIN_ZOOM: Float = 1f

        /**
         * 最大缩放 4.0x：兜底值，切片-12 无缩放档位条目；4x 覆盖局部细看场景，避免无限放大
         * 把墨点糊成整块。B 段接入规格档位后只改本常量。
         */
        const val DEFAULT_MAX_ZOOM: Float = 4f

        /**
         * 平移上限 320 坐标当量：兜底值。切片-12 无平移条目；沿用 WB192 键盘避让最大平移
         * 320 抽象像素兜底档（`docs/写码-main-键盘遮挡-20261202.md:36`，同属「单轴最大位移
         * 不越出可视窗」口径），跨域复用待 B 段 / 调度层裁决；画板域独立条目落地后只改本常量。
         */
        const val DEFAULT_MAX_PAN: Float = 320f

        /**
         * 锚点边距 12 坐标当量：锚
         * `docs/落文-规格切片/切片-25-卡片设计规格.md:16`（卡片之间 12dp）与 `:30`
         * （满宽卡片左右各 12dp 边距），经 WB192 气口口径沿用（`docs/写码-main-键盘遮挡
         * -20261202.md:33`）；画板域无独立边距条目，B 段接线时对齐。
         */
        const val DEFAULT_ANCHOR_MARGIN: Float = 12f

        /**
         * 坐标上界 4096 坐标当量：锚导出契约
         * `app/src/main/java/io/legado/app/ui/components/inkslate/contract/InkExportPayload.kt:29`
         * `MAX_SIDE = 4096`；core 坐标当量与 px / dp 当量的换算由上层接线对齐，B 段接入真实
         * 画布尺寸时只改本常量。
         */
        const val DEFAULT_MAX_COORDINATE: Float = 4096f

        /**
         * 单步倍率硬顶：一次手势步骤放大不超过 [MAX_STEP_RATIO] 倍、缩小不低于其倒数；
         * 超出落倍数超上限拒绝态，不静默减半。兜底值 2.0：单步最多翻倍 / 减半，防一次性跳变
         * 跨过夹取档。切片-12 无手势步长条目，B 段接入规格后只改本常量。
         */
        const val MAX_STEP_RATIO: Float = 2f
    }
}

/**
 * 缩放平移不可变快照；状态机只在本类型上传递，不泄露可变成员。
 *
 * @param zoom 当前缩放因子；必为有限且 > 0（否则落 [ZoomBoundResult.Rejected.ZoomFactorNonPositive]）。
 * @param panX 视口横坐标平移量（坐标当量）；与锚点保持换算同口径。
 * @param panY 视口纵坐标平移量（坐标当量）。
 * @param anchorX 捏合焦点横坐标（画布坐标当量）。
 * @param anchorY 捏合焦点纵坐标（画布坐标当量）。
 * @param canvasWidth 画布宽度（坐标当量）；必须有限且 > 0。
 * @param canvasHeight 画布高度（坐标当量）；必须有限且 > 0。
 */
data class ZoomBoundSnapshot(
    val zoom: Float,
    val panX: Float,
    val panY: Float,
    val anchorX: Float,
    val anchorY: Float,
    val canvasWidth: Float,
    val canvasHeight: Float,
)

/** 顶压方向：未触边界 / 贴上限 / 贴下限；连续未松手顶压按同一方向累加压力计数。 */
enum class ZoomBoundHold {
    /** 本步未贴任何边界。 */
    NONE,

    /** 本步贴上限（因子被 maxZoom 夹取）。 */
    UPPER,

    /** 本步贴下限（因子被 minZoom 夹取）。 */
    LOWER,
}

/**
 * 手势事件族；顺序即上报顺序，状态机按确定序逐事件迁移。
 */
sealed interface ZoomBoundEvent {

    /** 捏合起手：进入活动态，不改动快照几何。 */
    object PinchStart : ZoomBoundEvent

    /**
     * 捏合步进：按 [multiplier] 在当前因子上连乘，锚点保持视口不动，叠加上报平移增量。
     *
     * @param multiplier 单步倍率；有限且 > 0，且落在 [1/MAX_STEP_RATIO, MAX_STEP_RATIO] 内。
     * @param anchorX 本步捏合焦点横坐标（画布坐标当量）。
     * @param anchorY 本步捏合焦点纵坐标（画布坐标当量）。
     * @param panDeltaX 本步横向平移增量（坐标当量）。
     * @param panDeltaY 本步纵向平移增量（坐标当量）。
     */
    data class PinchStep(
        val multiplier: Float,
        val anchorX: Float,
        val anchorY: Float,
        val panDeltaX: Float,
        val panDeltaY: Float,
    ) : ZoomBoundEvent

    /** 纯平移步进：只改平移量，不改缩放因子与锚点。 */
    data class PanStep(
        val deltaX: Float,
        val deltaY: Float,
    ) : ZoomBoundEvent

    /** 松手：顶压方向与压力计数清零，回落空闲态。 */
    object Release : ZoomBoundEvent
}

/**
 * 缩放边界裁决结论（sealed 封闭；每个拒绝态都带非空回显原值，禁 `null` 兜底）。
 *
 * 上层 `when(result)` 须穷尽接受态与全部拒绝分支，不允许把任一结论读成默认快照或空占位。
 */
sealed interface ZoomBoundResult {

    /**
     * 接受态：本步通过全部校验，几何已按锚点保持换算更新；夹取与顶压随字段留痕。
     *
     * @param snapshot 更新后的不可变快照。
     * @param hold 本步顶压方向；连续未回弹时保持 UPPER / LOWER。
     * @param pressureCount 自上次 Release 起同方向连续顶压步数；[hold] 为 [ZoomBoundHold.NONE] 时为 0。
     * @param clampedUpper 是否被 maxZoom 夹取（目标因子超过上限）。
     * @param clampedLower 是否被 minZoom 夹取（目标因子低于下限）。
     * @param zoomResidual 夹取残余量：目标因子越出边界的绝对值，未夹取为 0。
     */
    data class Accepted(
        val snapshot: ZoomBoundSnapshot,
        val hold: ZoomBoundHold,
        val pressureCount: Int,
        val clampedUpper: Boolean,
        val clampedLower: Boolean,
        val zoomResidual: Float,
    ) : ZoomBoundResult

    /**
     * 拒绝态封闭族；每条都回显被拒原值与阈值，不静默夹取、不裸抛、不留空白态。
     */
    sealed interface Rejected : ZoomBoundResult {

        /**
         * ① 上下限倒挂 / 档位非法：minZoom > maxZoom，或任一档位非有限 / ≤ 0；
         * [minZoom] / [maxZoom] 回显被拒配置。
         */
        data class ConfigInverted(
            val minZoom: Float,
            val maxZoom: Float,
        ) : Rejected

        /** ② 缩放因子非正：当前因子非有限或 ≤ 0；[zoom] 回显被拒因子。 */
        data class ZoomFactorNonPositive(val zoom: Float) : Rejected

        /**
         * ③ 倍数超上限：单步倍率非有限 / ≤ 0，或越出 [1/MAX_STEP_RATIO, MAX_STEP_RATIO]
         * 步长档；[multiplier] 回显被拒倍率，[stepRatio] 回显本配置步长硬顶。
         */
        data class MultiplierOutOfRange(
            val multiplier: Float,
            val stepRatio: Float,
        ) : Rejected

        /**
         * ④ 锚点越出画布：锚点非有限、坐标越出 [0, maxCoordinate]，或落在
         * [margin, 画布尺寸 − margin] 闭区间之外；[anchorX] / [anchorY] 回显被拒锚点。
         */
        data class AnchorOutOfCanvas(
            val anchorX: Float,
            val anchorY: Float,
            val canvasWidth: Float,
            val canvasHeight: Float,
            val margin: Float,
        ) : Rejected

        /**
         * ⑤ 平移超上限：候选平移量任一轴非有限，或 |panX| / |panY| 超过 [maxPan]；
         * [panX] / [panY] 回显被拒候选平移，[maxPan] 回显本配置平移上限。
         */
        data class PanOutOfRange(
            val panX: Float,
            val panY: Float,
            val maxPan: Float,
        ) : Rejected
    }
}

/**
 * 状态机封闭状态：空闲 / 活动 / 阻塞。阻塞态携带拒绝原因，不携带半成品快照。
 */
sealed interface ZoomMachineState {

    /** 空闲态：上一步已收口（或初装），无顶压计数。 */
    data class Idle(val snapshot: ZoomBoundSnapshot) : ZoomMachineState

    /** 活动态：手势进行中；[hold] 与 [pressureCount] 记录连续未回弹顶压。 */
    data class Active(
        val snapshot: ZoomBoundSnapshot,
        val hold: ZoomBoundHold,
        val pressureCount: Int,
    ) : ZoomMachineState

    /** 阻塞态：本步被拒绝；[reason] 为对应 sealed 拒绝分支，快照沿用上一合法状态。 */
    data class Blocked(val reason: ZoomBoundResult.Rejected) : ZoomMachineState
}
