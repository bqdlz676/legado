package io.legado.app.ui.card

/**
 * WB185 · 卡片导出图片尺寸裁决状态机模型（ui/card 层纯 JVM 状态定义）。
 *
 * 职责边界：本件只管「给定内容 dp 宽高、目标倍率与屏幕密度倍率，裁决导出位图的输出像素宽高、
 * 实际倍率与是否被降档」的封闭结论；不挂 Compose 手势、不读系统时钟 / 网络、不构造 Bitmap /
 * Canvas（归宿主接线层），不做分享水印取位（归 [ShareWatermarkPlacer]），不做元信息行拼装
 * （归 [CardMetaPlanner]），不做正文折叠展开（归 [CardFoldMachine]）。
 *
 * 纯 Kotlin：不 import android.* / androidx.* / io.legado.app.ui.book.*，普通 JVM 单测可直接
 * 构造与断言；全部为纯算术，不持有平台句柄。
 */

/** 导出尺寸裁决阈值常量集中处；上层只引用本对象，不在实现里散落魔法数（W21）。 */
object CardExportBudget {

    /**
     * 单边像素上限（px）：导出图任一边超过此值即拒绝，不进降档下探。
     *
     * 兜底取值：`docs/落文-规格切片/切片-25-卡片设计规格.md:48` 只给「导出 PNG 到
     * `/sdcard/Download/落文卡片/`；文件名 `书名_日期.png`」，未给导出图单边像素红线；
     * `docs/落文-设计规格.md` 卡片 / 分享条目同样无像素条目。兜底取 4096px（4K 长边安全轨），
     * 作为位图边长硬围栏；总量预算另由 [MAX_PIXEL_TOTAL] 约束。B 段若规格补单边红线，只改本常量。
     */
    const val MAX_EDGE_PX: Int = 4096

    /**
     * 像素总量上限（px²）：裁决后宽 × 高不得超过此值；超总量先按倍率档逐档下探，降到最低倍率
     * 仍超才拒绝。
     *
     * 兜底取值：规格两份卡片条目均未给总像素红线。按 ARGB_8888 每像素 4 字节估算，4_000_000
     * 像素 ≈ 16MB 位图，给解码 / 缩放留内存余量；B 段若规格补总量红线，只改本常量。
     */
    const val MAX_PIXEL_TOTAL: Long = 4_000_000L

    /**
     * 最低倍率：降档下探的地板倍率；低于此档仍超总量落拒绝，不再往下压。
     *
     * 兜底取值：规格未给导出倍率档；最低档对齐「按屏幕密度原生渲染、不再超采样」口径取 1.0。
     */
    const val MIN_SCALE: Double = 1.0

    /**
     * 最高倍率：目标倍率上限；超过此值直接拒绝，不进降档。
     *
     * 兜底取值：规格未给导出超采样上限；对齐常见手机 3x 屏幕密度取 3.0，再高边际清晰度有限、
     * 位图体积翻倍。
     */
    const val MAX_SCALE: Double = 3.0

    /** 降档步长：总量超限时按 0.5 倍率一档向下探，不做连续浮点压缩（档位确定、可复核）。 */
    const val SCALE_STEP: Double = 0.5

    /**
     * 安全整数上界：输出宽 / 高必须落在 Int 区间内；原始像素量超过此值落安全整数拒绝，
     * 不进入取整与位图构造。取 [Int.MAX_VALUE]，与后续位图宽高字段类型对齐。
     */
    const val SAFE_PX_MAX: Long = Int.MAX_VALUE.toLong()
}

/** 拒绝原因码；六类非法输入 / 越界各占一档，不共用一条笼统失败。 */
enum class CardExportRejectReason {

    /** 内容尺寸非正：内容宽或高 ≤ 0（含非有限值），几何非法，不进入像素推算。 */
    CONTENT_NOT_POSITIVE,

    /** 倍率非法：目标倍率 ≤ 0、非有限、低于 [CardExportBudget.MIN_SCALE] 或高于 [CardExportBudget.MAX_SCALE]。 */
    SCALE_INVALID,

    /** 密度倍率非正：屏幕密度倍率 ≤ 0 或非有限，dp→px 换算口径非法。 */
    DENSITY_NOT_POSITIVE,

    /** 尺寸超安全整数：推算出的单边原始像素超过 [CardExportBudget.SAFE_PX_MAX]，Int 字段装不下。 */
    SIZE_OVER_SAFE_INT,

    /** 单边超上限：取整后任一边超过 [CardExportBudget.MAX_EDGE_PX]，硬围栏不放宽。 */
    EDGE_OVER_LIMIT,

    /** 像素总量超上限且已降到最低倍率：最低档取整后宽 × 高仍超 [CardExportBudget.MAX_PIXEL_TOTAL]。 */
    AREA_OVER_BUDGET_AT_MIN,
}

/**
 * 导出尺寸裁决请求（纯数据，不持平台句柄）：裁决只依据本快照，不回读实时界面状态。
 *
 * @property contentWidthDp 内容宽（dp），必须为正有限值。
 * @property contentHeightDp 内容高（dp），必须为正有限值。
 * @property requestedScale 目标倍率（相对密度渲染的超采样系数）；合法区间
 *   [CardExportBudget.MIN_SCALE, CardExportBudget.MAX_SCALE]。
 * @property densityRatio 屏幕密度倍率（dp → 原生 px 的换算系数），必须为正有限值。
 */
data class CardExportSizeRequest(
    val contentWidthDp: Double,
    val contentHeightDp: Double,
    val requestedScale: Double,
    val densityRatio: Double,
)

/**
 * 导出尺寸裁决封闭结论：已裁决 / 拒绝两族互斥，禁 `null` 兜底、禁静默降级。
 * 上层 `when(state)` 须穷尽两分支，不允许把任一结论读成默认空尺寸。
 */
sealed class CardExportSizeState {

    /**
     * 已裁决：通过校验并在总量预算内定档，携带输出像素宽高、实际倍率与降档标记。
     *
     * @property pixelWidth 输出像素宽（half-up 取整后回算校验通过）。
     * @property pixelHeight 输出像素高（half-up 取整后回算校验通过）。
     * @property actualScale 实际倍率；未降档等于 [requestedScale]，降档后为下探命中的档位。
     * @property downgraded 是否被降档：实际倍率低于请求倍率记 `true`，贴请求档记 `false`。
     * @property request 裁决所依据的原始请求快照，供上层核对口径。
     */
    data class Resolved(
        val pixelWidth: Int,
        val pixelHeight: Int,
        val actualScale: Double,
        val downgraded: Boolean,
        val request: CardExportSizeRequest,
    ) : CardExportSizeState()

    /**
     * 拒绝：输入未通过校验或越界，不产生任何导出尺寸；原因码 + 非空定位说明成对留痕，
     * 改输入后可直接重试。
     *
     * @property reason 拒绝原因码。
     * @property detail 非空定位说明，带实际非法值与阈值口径，供上层留痕核对。
     */
    data class Rejected(
        val reason: CardExportRejectReason,
        val detail: String,
    ) : CardExportSizeState()
}

/**
 * 导出尺寸裁决事件：状态机唯一入口；宿主只发事件、不直接改 [CardExportSizeState]。
 * 归约规则见 [CardExportSizer]，纯函数，不碰平台 / 网络 / Compose。
 */
sealed interface CardExportSizeEvent {

    /**
     * 裁决请求：按给定内容 dp 宽高、目标倍率与密度倍率定导出尺寸。
     *
     * @param request 裁决输入；非法输入或越界落 [CardExportSizeState.Rejected]。
     */
    data class Decide(
        val request: CardExportSizeRequest,
    ) : CardExportSizeEvent
}
