package io.legado.app.ui.qrcode

/**
 * WB274 · 二维码静区与最小可扫边长裁决状态机模型（ui/qrcode 层纯 JVM 状态定义）。
 *
 * 职责边界：本件只管「给定矩阵模块数、静区模块宽与目标边长（px），按模块数与静区宽
 * （4 模块）推算最小可扫边长、低于最小边长拒绝、模块数超上限夹取」的封闭结论；
 * 不构造 Bitmap / Canvas、不读相机 / 网络、不做编码与解码（归宿主接线层与
 * [io.legado.app.utils.QRCodeUtils]），不做分享卡片导出尺寸（归 ui/card 的
 * `CardExportSizer`），不做地图光针 / 方钉标记（归 ui/map 各 marker 件）。
 *
 * 纯 Kotlin：不 import android.* / androidx.*，普通 JVM 单测可直接构造与断言；
 * 全部为纯算术，不持有平台句柄。同包 ui/qrcode 内互相引用允许。
 *
 * 语义边界（六类非法 / 越界输入，各走 sealed 拒绝态或确定序，禁 `null`、禁静默降级）：
 *  1. 模块数非正（≤ 0）→ [QrQuietZoneRejectReason.MODULE_COUNT_NOT_POSITIVE]；
 *  2. 静区宽不是标准 4 模块 → [QrQuietZoneRejectReason.QUIET_ZONE_NOT_STANDARD]；
 *  3. 目标边长为零 → [QrQuietZoneRejectReason.TARGET_EDGE_ZERO]；
 *  4. 目标边长低于最小可扫边长 → [QrQuietZoneRejectReason.EDGE_BELOW_MINIMUM]；
 *  5. 模块数超上限 → 不拒绝，按 [QrQuietZoneBudget.MAX_MODULES] 夹取后定档（确定序）；
 *  6. 边长为负（< 0）→ [QrQuietZoneRejectReason.TARGET_EDGE_NEGATIVE]。
 */

/** 静区 / 边长裁决阈值常量集中处；上层只引用本对象，不在实现里散落魔法数（W21）。 */
object QrQuietZoneBudget {

    /**
     * 标准静区宽（模块）：QR 码上下左右各留 4 模块空白静区，为 QR 规范
     * （ISO/IEC 18004）固定值，不可协商；同仓既有生成件
     * `app/src/main/java/io/legado/app/utils/QRCodeUtils.kt:58` 注释
     * `//default is 4` 印证 zxing 默认口径即 4。非 4 一律拒绝，不放行。
     */
    const val QUIET_ZONE_MODULES: Int = 4

    /**
     * 矩阵单边模块数上限：QR 规范版本 1–40，版本 40 矩阵为 177×177 模块，
     * 取 177 为单边硬上限。规格件（`docs/落文-设计规格.md` / `docs/落文-全规格备案.md`）
     * 二维码条目未给模块上限，兜底取规范硬上限；超过此值不拒绝，夹取到 177 后定档。
     */
    const val MAX_MODULES: Int = 177

    /**
     * 单模块最小像素（px）：目标边长折算到每个模块至少保留的像素数，用于推算最小可扫边长。
     * 兜底取值：规格件未给二维码单模块像素下限；取 4px（相机预览可区分的模块常见下限），
     * 再低模块糊成一片无法定位定位角。B 段若规格补单模块像素红线，只改本常量。
     */
    const val MIN_MODULE_PX: Int = 4
}

/** 拒绝原因码；五类非法输入各占一档，超上限走夹取确定序，不共用一条笼统失败。 */
enum class QrQuietZoneRejectReason {

    /** 模块数非正：矩阵单边模块数 ≤ 0（含 0 与负数），几何非法，不进入静区与边长推算。 */
    MODULE_COUNT_NOT_POSITIVE,

    /** 静区宽非标准：静区模块宽不等于 [QrQuietZoneBudget.QUIET_ZONE_MODULES]（4），不合规。 */
    QUIET_ZONE_NOT_STANDARD,

    /** 目标边长为负：目标边长（px）< 0，几何非法，不进入最小边长复核。 */
    TARGET_EDGE_NEGATIVE,

    /** 目标边长为零：目标边长（px）= 0，无渲染面，不进入最小边长复核。 */
    TARGET_EDGE_ZERO,

    /** 目标边长低于最小值：推算出的最小可扫边长已得出，目标边长仍不足，不进入出图。 */
    EDGE_BELOW_MINIMUM,
}

/**
 * 静区 / 边长裁决请求（纯数据，不持平台句柄）：裁决只依据本快照，不回读实时界面状态。
 *
 * @property moduleCount 二维码矩阵单边模块数（不含静区），必须为正整数；超
 *   [QrQuietZoneBudget.MAX_MODULES] 时夹取到上限。
 * @property quietZoneModules 静区模块宽（单边），标准值必须为
 *   [QrQuietZoneBudget.QUIET_ZONE_MODULES]（4）。
 * @property targetEdgePx 目标出图边长（px，正方形），必须为正且不小于最小可扫边长。
 */
data class QrQuietZoneRequest(
    val moduleCount: Int,
    val quietZoneModules: Int,
    val targetEdgePx: Int,
)

/**
 * 静区 / 边长裁决封闭结论：已裁决 / 拒绝两族互斥，禁 `null` 兜底、禁静默降级。
 * 上层 `when(state)` 须穷尽两分支，不允许把任一结论读成默认空边长。
 */
sealed class QrQuietZoneState {

    /**
     * 已裁决：通过校验、模块数上限已夹取（必要时）、目标边长不小于最小可扫边长，
     * 携带夹取标记、总模块数与最小可扫边长。
     *
     * @property effectiveModuleCount 裁决生效的矩阵单边模块数；未夹取等于请求模块数，
     *   超上限后为 [QrQuietZoneBudget.MAX_MODULES]。
     * @property clamped 模块数是否被夹取：请求超上限记 `true`，贴上限或未超记 `false`。
     * @property quietZoneModules 生效静区模块宽（标准恒为 4）。
     * @property totalModulesPerSide 单边总模块数 = 矩阵模块数 + 两侧静区
     *   （`effectiveModuleCount + 2 × quietZoneModules`）。
     * @property minimalEdgePx 最小可扫边长（px）= 单边总模块数 ×
     *   [QrQuietZoneBudget.MIN_MODULE_PX]。
     * @property requestedEdgePx 原始请求目标边长（px），供上层核对口径。
     * @property request 裁决所依据的原始请求快照。
     */
    data class Resolved(
        val effectiveModuleCount: Int,
        val clamped: Boolean,
        val quietZoneModules: Int,
        val totalModulesPerSide: Int,
        val minimalEdgePx: Int,
        val requestedEdgePx: Int,
        val request: QrQuietZoneRequest,
    ) : QrQuietZoneState()

    /**
     * 拒绝：输入未通过校验或边长不足，不产生任何出图尺寸；原因码 + 非空定位说明成对留痕，
     * 改输入后可直接重试。
     *
     * @property reason 拒绝原因码。
     * @property detail 非空定位说明，带实际非法值与阈值口径，供上层留痕核对。
     */
    data class Rejected(
        val reason: QrQuietZoneRejectReason,
        val detail: String,
    ) : QrQuietZoneState()
}

/**
 * 静区 / 边长裁决事件：状态机唯一入口；宿主只发事件、不直接改 [QrQuietZoneState]。
 * 归约规则见 [QrQuietZoneFitter]，纯函数，不碰平台 / 网络 / Compose。
 */
sealed interface QrQuietZoneEvent {

    /**
     * 裁决请求：按给定模块数、静区宽与目标边长裁决最小可扫边长与是否放行。
     *
     * @param request 裁决输入；非法输入或边长不足落 [QrQuietZoneState.Rejected]。
     */
    data class Decide(
        val request: QrQuietZoneRequest,
    ) : QrQuietZoneEvent
}
