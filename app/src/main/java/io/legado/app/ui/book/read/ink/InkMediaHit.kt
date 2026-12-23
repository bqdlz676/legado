package io.legado.app.ui.book.read.ink

/**
 * 图片 / 链接 / 脚注 / 徽标命中判定纯 JVM 几何件（对账 I-2、L-1、L-2、E-3、E-4、E-5）。
 *
 * 口径回源旧面命中链：
 *  - `ContentTextView.touch()` 先按可见区过滤，再遍历相对页 → 行 → 列做矩形命中；
 *  - `PageView.onClick()` 先减去背景起始偏移与页眉高度；
 *  - 双页（双栏）按内容宽半栏剔除错位行；
 *  - 缩放态由矩阵变换统一回内容坐标。
 *
 * 本件不持有 View / Context / 引擎引用，屏幕坐标与内容坐标均为 px 浮点，普通 JVM 单测可构造。
 * 不变式：只做只读几何裁决，不改写目标列表与版面状态；越界 / 空目标一律返回 `null`，不抛异常。
 */

/** 可命中媒体目标种类。 */
enum class InkMediaKind {
    /** 正文内嵌图片列。 */
    Image,

    /** 正文超链接列（外部 URL / 内部章 / 锚点）。 */
    Link,

    /** 脚注上标引用。 */
    Footnote,

    /** 图片点评 / 徽标列。 */
    Review,
}

/** 命中目标的内容矩形（内容坐标 px，未叠加缩放平移）。 */
data class InkMediaRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    fun contains(x: Float, y: Float): Boolean =
        x >= left && x <= right && y >= top && y <= bottom

    companion object {
        val EMPTY = InkMediaRect(0f, 0f, 0f, 0f)
    }
}

/** 一个可命中媒体目标。矩形为内容坐标；链接 / 图片字段按种类填充。 */
data class InkMediaTarget(
    val kind: InkMediaKind,
    val rect: InkMediaRect,
    /** 图片引用（本地路径 / 网络地址 / 内嵌书源相对路径）。 */
    val src: String? = null,
    /** 链接列原始 URL。 */
    val linkUrl: String? = null,
    /** 脚注引用标号（脚注上标 id）。 */
    val footnoteId: String? = null,
    /** 可见文本（链接列 / 脚注上标展示字）。 */
    val text: String = "",
    /** 点评徽标计数；非徽标列为 0。 */
    val reviewCount: Int = 0,
)

/** 版面与缩放变换：屏幕坐标 → 内容坐标的逆映射参数。 */
data class InkHitTransform(
    /** 内容缩放倍率；<=0 按最小倍率兜底，不除零。 */
    val scale: Float = 1f,
    /** 内容相对屏幕的平移 x（px）。 */
    val panX: Float = 0f,
    /** 内容相对屏幕的平移 y（px）。 */
    val panY: Float = 0f,
    /** 内容宽（px）。 */
    val contentWidth: Float,
    /** 内容高（px）。 */
    val contentHeight: Float,
    /** 是否竖排排版；竖排行列几何按竖排轴向描述。 */
    val vertical: Boolean = false,
    /** 是否双页（双栏）；双栏按半栏剔除错位行。 */
    val doublePage: Boolean = false,
    /** 双栏半栏宽；<=0 时按 `contentWidth / 2`。 */
    val halfWidth: Float = 0f,
) {
    /** 半栏宽（px）。 */
    val half: Float get() = if (halfWidth > 0f) halfWidth else contentWidth / 2f

    /** 屏幕 x 反解到内容 x。 */
    fun toContentX(screenX: Float): Float =
        (screenX - panX) / scale.coerceAtLeast(MIN_SCALE)

    /** 屏幕 y 反解到内容 y。 */
    fun toContentY(screenY: Float): Float =
        (screenY - panY) / scale.coerceAtLeast(MIN_SCALE)

    companion object {
        /** 倍率兜底下限，避免缩放位异常时除零。 */
        const val MIN_SCALE = 1e-3f
    }
}

/** 双栏半栏归属。 */
private enum class HitHalf { Left, Right }

/**
 * 媒体命中裁决器（纯 JVM）。
 *
 * 命中顺序与旧 `touch()` 一致：先可见区 / 内容边界过滤 → 双栏半栏剔除 → 矩形命中；
 * 同一坐标命中多个目标时，取列表中第一个（与旧面列遍历顺序一致）。
 */
object InkMediaHitResolver {

    /**
     * 裁决屏幕坐标落在哪个媒体目标上。
     *
     * @return 命中目标；空列表 / 越界 / 无双栏归属匹配时返回 `null`。
     */
    fun resolve(
        x: Float,
        y: Float,
        targets: List<InkMediaTarget>,
        transform: InkHitTransform,
    ): InkMediaTarget? {
        if (targets.isEmpty()) return null
        val cx = transform.toContentX(x)
        val cy = transform.toContentY(y)
        if (cx < 0f || cy < 0f || cx > transform.contentWidth || cy > transform.contentHeight) {
            return null
        }
        val hitHalf = if (cx < transform.half) HitHalf.Left else HitHalf.Right
        for (target in targets) {
            val rect = target.rect
            if (transform.doublePage) {
                val targetHalf = if ((rect.left + rect.right) / 2f < transform.half) {
                    HitHalf.Left
                } else {
                    HitHalf.Right
                }
                if (targetHalf != hitHalf) continue
            }
            if (rect.contains(cx, cy)) return target
        }
        return null
    }
}
