package io.legado.app.ui.card

/**
 * WB124 · 分享图水印避让状态机模型（ui/card 层纯 JVM 状态定义）。
 *
 * 职责边界：本件只管「导出分享图时，水印按四角候选取位，与正文内容区（遮挡矩形集）冲突时
 * 依次换角，四角都冲突时降到半透明内嵌并回报不透明度」的快照、请求与事件；不挂 Compose、
 * 不读皮肤色板、不读系统时钟、不解码位图。卡片正文裁切归 core/quote/QuoteCardLayoutPlanner，
 * 行内图占位归 core/render/InlineImagePlacer，卡片正文折叠分域归本包 CardFoldMachine。
 *
 * 纯 Kotlin：不 import android.* / androidx.* / io.legado.app.ui.*，普通 JVM 单测可直接构造与断言。
 */

/** 水印避让阈值常量集中处；上层只引用本对象，不在实现里散落魔法数。 */
object ShareWatermarkBudget {

    /**
     * 水印距画布四边的边距（dp）。
     *
     * 规格锚点：`docs/落文-规格切片/切片-25-卡片设计规格.md:30`「满宽（左右各 12dp 边距）」，
     * 同文件 :16 卡片间距亦为 12dp；分享卡条目 :48 只给金点 8dp 与渐变 opacity 0.05，未单列
     * 水印边距，故沿用卡片通用 12dp 边距口径。B 段若规格补分享水印专属边距，只改本常量。
     */
    const val CORNER_MARGIN_DP: Float = 12f

    /**
     * 四角全挡时内嵌水印的不透明度（0f…1f）。
     *
     * 兜底取值：规格 :48 仅给装饰层口径——渐变 opacity 0.05、颗粒不透明度 0.03，均为背景衬底，
     * 不可直接套用到须可辨识的水印；内嵌水印取 0.35，既压到正文之下、又保留署名可读性。
     * B 段若规格补内嵌水印透明度，只改本常量。
     */
    const val EMBEDDED_OPACITY: Float = 0.35f

    /** 单次避让判定允许的遮挡矩形上限；超出落拒绝，不静默截断、不偷偷丢矩形。 */
    const val MAX_OCCLUSION_RECTS: Int = 16
}

/**
 * 四角候选取位；优先序固定为左上 → 右上 → 左下 → 右下，顺延只按本表顺序，
 * 不依赖集合遍历序或 hashCode 序。
 */
enum class ShareCorner {

    /** 左上角：x = 左边距，y = 上边距。 */
    TOP_LEFT,

    /** 右上角：x = 画布宽 − 右边距 − 水印宽，y = 上边距。 */
    TOP_RIGHT,

    /** 左下角：x = 左边距，y = 画布高 − 下边距 − 水印高。 */
    BOTTOM_LEFT,

    /** 右下角：x = 画布宽 − 右边距 − 水印宽，y = 画布高 − 下边距 − 水印高。 */
    BOTTOM_RIGHT;

    companion object {

        /** 固定避让优先序；顺延下一角只在本表内前移，结果确定。 */
        val PRIORITY: List<ShareCorner> = listOf(TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT)
    }
}

/**
 * 画布几何模型：宽高单位 dp；非正值由避让器落拒绝分支，不进入合法落位计算。
 *
 * @property width 画布宽（dp）；≤0 落 [ShareWatermarkRejectReason.CANVAS_WIDTH_NON_POSITIVE]。
 * @property height 画布高（dp）；≤0 落 [ShareWatermarkRejectReason.CANVAS_HEIGHT_NON_POSITIVE]。
 */
data class ShareCanvas(
    val width: Float,
    val height: Float,
)

/**
 * 内容遮挡矩形：正文 / 出处 / 封面图等已占位区域；水印候选角与之严格相交即顺延下一角。
 *
 * @property x 矩形左上角 x（dp），须 ≥ 0。
 * @property y 矩形左上角 y（dp），须 ≥ 0。
 * @property width 矩形宽（dp），须 > 0。
 * @property height 矩形高（dp），须 > 0。
 */
data class ContentRect(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
) {

    /** 边界合法性：原点非负、宽高为正；越出画布的部分由调用方按内容区口径保证。 */
    fun isValid(): Boolean = x >= 0f && y >= 0f && width > 0f && height > 0f
}

/**
 * 水印落位锚点：水印矩形左上角在画布中的坐标（dp）。
 *
 * @property x 水印左上角 x。
 * @property y 水印左上角 y。
 */
data class WatermarkAnchor(
    val x: Float,
    val y: Float,
)

/** 拒绝原因码；画布几何 / 遮挡矩形 / 水印尺寸 / 数量上限各占一档，不共用一条笼统失败。 */
enum class ShareWatermarkRejectReason {

    /** 画布宽 ≤ 0，无从出版心坐标。 */
    CANVAS_WIDTH_NON_POSITIVE,

    /** 画布高 ≤ 0，无从出版心坐标。 */
    CANVAS_HEIGHT_NON_POSITIVE,

    /** 遮挡矩形边界非法：原点为负或宽高非正。 */
    INVALID_OCCLUSION_RECT,

    /** 遮挡矩形数超过 [ShareWatermarkBudget.MAX_OCCLUSION_RECTS]。 */
    OCCLUSION_RECT_OVER_LIMIT,

    /** 水印宽或高 ≤ 0，无从放置。 */
    WATERMARK_SIZE_NON_POSITIVE,

    /** 水印宽 / 高超过画布对应维度，四角均无容纳空间。 */
    WATERMARK_EXCEEDS_CANVAS,
}

/**
 * 水印避让结论（sealed 三分支；拒绝态带原因码与非空定位说明，禁 null 兜底、禁静默降级）。
 *
 * 上层 `when(state)` 须穷尽三分支，不允许把拒绝读成默认落左上、把内嵌读成正常角标。
 */
sealed class ShareWatermarkState {

    /**
     * 已定位：水印落在无冲突的一角；[corner] 为实际取位，[anchor] 为水印左上角坐标。
     *
     * @property corner 实际落定的角（按优先序顺延所得）。
     * @property anchor 水印左上角在画布中的坐标。
     */
    data class Located(
        val corner: ShareCorner,
        val anchor: WatermarkAnchor,
    ) : ShareWatermarkState()

    /**
     * 已内嵌：四角全部与遮挡矩形冲突，水印降到画布中心半透明内嵌；
     * [opacity] 为回报的内嵌不透明度，[anchor] 为内嵌左上角坐标，不静默吞掉避让路径。
     *
     * @property opacity 内嵌不透明度（0f…1f），取 [ShareWatermarkBudget.EMBEDDED_OPACITY]。
     * @property anchor 内嵌水印左上角坐标（画布居中）。
     */
    data class Embedded(
        val opacity: Float,
        val anchor: WatermarkAnchor,
    ) : ShareWatermarkState()

    /**
     * 拒绝：输入未通过校验，未写入任何落位快照；改输入后可直接重试。
     *
     * @property reason 拒绝原因码。
     * @property detail 非空定位说明，带实际非法值与阈值口径，供上层留痕。
     */
    data class Rejected(
        val reason: ShareWatermarkRejectReason,
        val detail: String,
    ) : ShareWatermarkState()
}

/**
 * 避让请求模型：画布几何、水印尺寸与遮挡矩形集；纯数据，不含平台类型。
 *
 * @property canvas 目标分享图画布。
 * @property watermarkWidth 水印宽（dp）。
 * @property watermarkHeight 水印高（dp）。
 * @property occlusions 正文内容遮挡矩形集；顺序不影响避让结果（确定序）。
 */
data class ShareWatermarkRequest(
    val canvas: ShareCanvas,
    val watermarkWidth: Float,
    val watermarkHeight: Float,
    val occlusions: List<ContentRect>,
)

/**
 * 避让事件：状态机唯一入口；宿主只发事件、不直接改 [ShareWatermarkState]。
 * 归约规则见 [ShareWatermarkPlacer]，纯函数，不碰平台 / 网络 / Compose。
 */
sealed interface ShareWatermarkEvent {

    /**
     * 解析请求：按四角优先序检测避让，产出定位 / 内嵌 / 拒绝结论。
     *
     * @param request 画布、水印尺寸与遮挡矩形集。
     */
    data class Resolve(
        val request: ShareWatermarkRequest,
    ) : ShareWatermarkEvent
}
