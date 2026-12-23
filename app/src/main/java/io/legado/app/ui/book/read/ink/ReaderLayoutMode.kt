package io.legado.app.ui.book.read.ink

/**
 * 阅读排版方向（分页引擎两种排版模式；R4：横排 / 竖排只是排版方向不同，不是两个引擎）。
 *
 * 规格锚：
 *  - 切片-09:7 竖排正文排版 / 掀角翻页；
 *  - 切片-09:29 竖排测量缓存；
 *  - 任务书 R17：手势随排版方向、与书类型无关；
 *  - [ZoneClassifier] 注释 :15-17 预留「竖排 / 横排是否对调左右边缘由壳装配期按方向决定」。
 *
 * 本枚举只描述方向；竖排分页几何在 `vertical/` 冻结引擎，横排出页在 `page/` 冻结引擎，
 * 本件不复制任一引擎的排版 / 测量逻辑。
 */
enum class ReaderLayoutMode {

    /** 竖排模式：列从右向左、列内自上而下；翻页自右下角掀角（切片-09 §3.3）。 */
    Vertical,

    /** 横排模式：分页引擎·横排模式出页；翻页为横向滑动（R17 横排侧出口）。 */
    Horizontal,
}

/** 翻页动画形态（按排版方向分派；与书类型无关，R17）。 */
enum class PageTurnStyle {

    /** 竖排掀角：右下角纸角掀起，背面墨色透印 alpha 15%，整定 400ms（切片-09 §3.3）。 */
    PeelCorner,

    /** 横排滑动：整页横向滑出 / 滑入，松手过阈值翻一页（切片-09 §3.3 横排侧出口）。 */
    Slide,
}

/**
 * 排版方向 → 翻页形态 / 手势轴 纯策略映射（纯 JVM，不持 View / Context，可离线单测）。
 *
 * 不变式：
 *  - 本对象不读取书类型、不读偏好；方向由宿主状态灌入，策略只做映射；
 *  - 未收录模式回落 [ReaderLayoutMode.Vertical] 兜底（掀角为新壳既有翻页通道），不抛异常；
 *  - 边缘方向中性映射仍收口在 [ZoneClassifier]，本件只做转发，不在此自判左右。
 */
object ReaderLayoutPolicy {

    /** 方向 → 翻页动画形态：竖排掀角，横排滑动。 */
    fun turnStyle(mode: ReaderLayoutMode): PageTurnStyle = when (mode) {
        ReaderLayoutMode.Vertical -> PageTurnStyle.PeelCorner
        ReaderLayoutMode.Horizontal -> PageTurnStyle.Slide
    }

    /**
     * 方向 → 边缘区翻页方向映射；当前两模式左右口径一致（左 Prev / 右 Next）。
     * 预留：后续若竖排阅读习惯要求左右对调，只在本映射内改，[ZoneClassifier] 中性口径不动。
     */
    fun edgeDirection(mode: ReaderLayoutMode, zone: ReaderZone): EdgeDirection? =
        ZoneClassifier.edgeDirection(zone)

    /** 横排模式下滑动翻页的判定阈值（px：拖拽位移超过该值，松手才翻一页）。 */
    const val SLIDE_THRESHOLD_PX: Float = 60f

    /** A-2：松手甩动速度阈值（px/s）；水平速度超阈值时即使位移未过阈值也翻一页（快甩翻页 / 慢拖回弹）。 */
    const val FLING_VELOCITY_PX_S: Float = 800f
}
