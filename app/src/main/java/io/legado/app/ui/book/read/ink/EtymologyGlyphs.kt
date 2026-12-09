package io.legado.app.ui.book.read.ink

/**
 * 字源形变（Y-04）· 字形数据与纯几何层。
 *
 * 为什么单独成层：本仓单测是纯 JVM 环境（不开 Robolectric、不打 Android 桩），
 * 所以字形点集、重采样、逐点插值全部用纯 Kotlin 值类型实现，不 import 任何
 * Compose / Android 图形类；Compose 绘制只在 [EtymologyMorph] 里消费本层结果。
 *
 * 坐标系：所有点都落在 1000×1000 归一化方形内（x 向右、y 向下，原点左上），
 * 绘制层再按画布实际尺寸等比缩放，字形不依赖屏幕密度 / 字体文件 / assets。
 */

/** 归一化笔画上的一个采样点（1000×1000 坐标系）。 */
data class EtymologyPoint(val x: Float, val y: Float)

/**
 * 字源形变 token 单源：时长、段数、比例、文案全部收口在此，组件里只引用不写字面量。
 *
 * 沿用 ShelfTokens「组件内不写裸值」的惯例：形变曲线参数集中一处，调色 / 调时长时
 * 只改本表，避免同一数值散落在 Composable 与单测两处漂移。
 */
object EtymologyTokens {

    /** 两体之间形变过渡时长（ms）；规格写死 400ms，单测逐条核对。 */
    const val MORPH_DURATION_MS: Int = 400

    /** 每条笔画重采样后的点数。为什么是 64：五体笔画的顶点数 / 走向密度各不相同，
     *  先把每笔拉成等长点集，才能逐点线性插值；64 点足够维持轮廓笔意，又不至于
     *  一帧内对成百上千点做插值拖慢绘制。 */
    const val RESAMPLE_POINTS: Int = 64

    /** 字形在画布内的内边距比例（占短边），避免笔画顶到卡片边框。 */
    const val GLYPH_INSET_RATIO: Float = 0.14f

    /** 描边宽度比例（占画布短边）；甲骨金文偏粗、楷体偏细的差异由轮廓形态承担，
     *  本宽度只保证各体在同一卡片里视觉重量一致。 */
    const val STROKE_WIDTH_RATIO: Float = 0.055f

    /** 按压笔锋反馈：按下收到此比例，抬起草书回 1.0；轻微一缩，像笔尖顿了一下。 */
    const val PRESS_SCALE_MIN: Float = 0.94f
    const val PRESS_SCALE_MAX: Float = 1.0f

    /** 按压缩放反馈时长（ms）；短于形变主动画，只做即时顿笔感，不抢字源过渡。 */
    const val PRESS_FEEDBACK_MS: Int = 120

    /** 未知字兜底文案；兜底时照常展示「日」的字形集，角标提示暂无字源，不出空白态。 */
    const val FALLBACK_LABEL: String = "暂无字源"

    /** 卡片外形：圆角 / 描边 / 内容内边距 / 行间距（dp）。收进 token 的理由是
     *  这四项只影响卡片骨架观感，与字形数据无关；散落在组件里改一次要翻全文。 */
    const val CARD_CORNER_DP: Int = 12
    const val CARD_BORDER_DP: Int = 1
    const val CARD_PADDING_DP: Int = 12
    const val CARD_ROW_GAP_DP: Int = 8

    /** 字形坐标标尺：手写轮廓以 1000×1000 的方格为画布，渲染时按此归一到实际尺寸。
     *  独立成 token 是因为插值、采样、渲染三处都要用同一个基准，写死会在改标尺时漏改一处。 */
    const val GLYPH_GRID: Float = 1000f

    /** 角标 / 提示字号（sp）；标题字与提示字两级，收进 token 避免散落裸值。 */
    const val CHAR_FONT_SP: Float = 16f
    const val LABEL_FONT_SP: Float = 11f

    /** 五体顺序：甲骨 → 金文 → 小篆 → 隶书 → 楷书，点击循环按此序推进。 */
    val STAGE_NAMES: List<String> = listOf("甲骨", "金文", "小篆", "隶书", "楷书")
}

/** 字源字形表与几何算法入口；纯 Kotlin，可在纯 JVM 单测里直接调用。 */
object EtymologyGlyphs {

    /** 兜底字：任何查表未命中的字符（含空串）都回落到「日」的五体。 */
    const val FALLBACK_CHAR: String = "日"

    /** 查表命中判定：整串命中优先；其次取首字符命中；都不算命中。 */
    fun isKnown(raw: String): Boolean {
        val s = raw.trim()
        if (s.isEmpty()) return false
        return GLYPHS.containsKey(s) || GLYPHS.containsKey(s.first().toString())
    }

    /**
     * 解析出表内可用字符。未命中 / 空串 / 纯空白一律回落到 [FALLBACK_CHAR]，
     * 任何入参都不抛异常、不返回空表。
     */
    fun resolveChar(raw: String): String {
        val s = raw.trim()
        if (s.isEmpty()) return FALLBACK_CHAR
        if (GLYPHS.containsKey(s)) return s
        val first = s.first().toString()
        if (GLYPHS.containsKey(first)) return first
        return FALLBACK_CHAR
    }

    /**
     * 取某字某一体的笔画集：笔画 → 折线段 → 采样点。
     *
     * @param char 任意字符；内部先经 [resolveChar] 兜底，表内必有结果。
     * @param stageIndex 体序（0..4）；越界夹紧到首尾，不抛异常。
     */
    fun glyphFor(char: String, stageIndex: Int): List<List<EtymologyPoint>> {
        val resolved = resolveChar(char)
        val stages = GLYPHS.getValue(resolved)
        val clamped = stageIndex.coerceIn(0, stages.lastIndex)
        return stages[clamped]
    }

    /** 体序名；越界同样夹紧，供角标展示。 */
    fun stageName(stageIndex: Int): String =
        EtymologyTokens.STAGE_NAMES[stageIndex.coerceIn(0, EtymologyTokens.STAGE_NAMES.lastIndex)]

    /**
     * 把一条折线段按弧长等权重采样到 [count] 个点。
     *
     * 为什么按弧长而不是按顶点序号：原笔画顶点间距不均（转折处密、长横处疏），
     * 按序号取点会把长段拉成空点；按累计弧长均匀切分，两段不同走向的笔画之间
     * 插值才不会出现局部堆积或拉伸。
     *
     * 退化兜底：单点 / 零长度线段不抛异常，整段重复该点；入参为空时回落到画布中心。
     */
    fun resampleStroke(points: List<EtymologyPoint>, count: Int): List<EtymologyPoint> {
        val safeCount = count.coerceAtLeast(2)
        if (points.isEmpty()) {
            return List(safeCount) { EtymologyPoint(500f, 500f) }
        }
        if (points.size == 1) {
            return List(safeCount) { points.first() }
        }

        val cum = ArrayList<Float>(points.size)
        var total = 0f
        cum += 0f
        for (i in 1 until points.size) {
            val dx = points[i].x - points[i - 1].x
            val dy = points[i].y - points[i - 1].y
            total += Math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
            cum += total
        }
        if (total <= 1e-6f) {
            return List(safeCount) { points.first() }
        }

        val result = ArrayList<EtymologyPoint>(safeCount)
        var seg = 1
        for (i in 0 until safeCount) {
            val target = total * i / (safeCount - 1)
            while (seg < points.size - 1 && cum[seg] < target) seg++
            val segStart = cum[seg - 1]
            val segEnd = cum[seg]
            val span = (segEnd - segStart).coerceAtLeast(1e-6f)
            val t = ((target - segStart) / span).coerceIn(0f, 1f)
            val a = points[seg - 1]
            val b = points[seg]
            result += EtymologyPoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
        }
        return result
    }

    /** 整字重采样：每条笔画各自采到 [EtymologyTokens.RESAMPLE_POINTS] 个点。 */
    fun resampleGlyph(strokes: List<List<EtymologyPoint>>): List<List<EtymologyPoint>> {
        if (strokes.isEmpty()) return emptyList()
        return strokes.map { resampleStroke(it, EtymologyTokens.RESAMPLE_POINTS) }
    }

    /**
     * 两笔逐点线性插值。点数不一致时按索引夹紧取端点（防御性兜底），不丢笔画。
     */
    fun interpolateStroke(
        from: List<EtymologyPoint>,
        to: List<EtymologyPoint>,
        t: Float,
    ): List<EtymologyPoint> {
        val count = maxOf(from.size, to.size).coerceAtLeast(1)
        return List(count) { i ->
            val a = from[i.coerceIn(0, from.lastIndex)]
            val b = to[i.coerceIn(0, to.lastIndex)]
            EtymologyPoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
        }
    }

    /**
     * 两体整字插值：按笔画索引一一对应；笔画数不一致时，短的一侧重复末笔补齐，
     * 保证过渡期间笔画数量稳定，不会中途凭空增减笔画。
     */
    fun interpolateGlyph(
        from: List<List<EtymologyPoint>>,
        to: List<List<EtymologyPoint>>,
        t: Float,
    ): List<List<EtymologyPoint>> {
        val strokeCount = maxOf(from.size, to.size).coerceAtLeast(1)
        return List(strokeCount) { i ->
            val a = from.getOrElse(i) { from.last() }
            val b = to.getOrElse(i) { to.last() }
            interpolateStroke(a, b, t)
        }
    }

    /**
     * 一帧形变状态：目标体序 + 过渡进度（0f 起态 → 1f 终态）。
     *
     * [resolveFrame] 集中判定减少动效分支：开启时直接落终态帧（progress = 1f），
     * 不跑 400ms 插值动画——无障碍 / 低端机兜底，也是单测核对的分支口径。
     */
    data class EtymologyFrame(val stage: Int, val progress: Float)

    fun resolveFrame(reduceMotion: Boolean, targetStage: Int): EtymologyFrame =
        EtymologyFrame(
            stage = targetStage.coerceIn(0, EtymologyTokens.STAGE_NAMES.lastIndex),
            progress = if (reduceMotion) 1f else 0f,
        )

    // ─────────────────────────── 内置五字 × 五体手写近似轮廓 ───────────────────────────
    // 每字五体笔画数对齐（日/月/人 2~3 笔、山/水 3 笔），过渡按笔索引对应；
    // 轮廓为表意近似，不追求金石拓片级精确，不引字体 / SVG / assets。

    private fun p(x: Float, y: Float) = EtymologyPoint(x, y)

    private val GLYPHS: Map<String, List<List<List<EtymologyPoint>>>> = mapOf(
        "日" to listOf(
            // 甲骨：椭圆框 + 中横
            listOf(
                listOf(p(300f, 170f), p(500f, 110f), p(700f, 170f), p(770f, 350f),
                    p(700f, 630f), p(500f, 690f), p(300f, 630f), p(230f, 350f), p(300f, 170f)),
                listOf(p(360f, 370f), p(500f, 350f), p(640f, 370f)),
            ),
            // 金文：方折框 + 中横
            listOf(
                listOf(p(280f, 200f), p(720f, 200f), p(720f, 640f), p(280f, 640f), p(280f, 200f)),
                listOf(p(280f, 420f), p(720f, 420f)),
            ),
            // 小篆：竖长椭圆 + 中横
            listOf(
                listOf(p(420f, 140f), p(560f, 140f), p(600f, 380f), p(560f, 660f),
                    p(420f, 660f), p(380f, 380f), p(420f, 140f)),
                listOf(p(400f, 400f), p(600f, 400f)),
            ),
            // 隶书：扁方折框 + 中横
            listOf(
                listOf(p(260f, 240f), p(740f, 240f), p(740f, 600f), p(260f, 600f), p(260f, 240f)),
                listOf(p(260f, 420f), p(740f, 420f)),
            ),
            // 楷书：规整框 + 内横
            listOf(
                listOf(p(340f, 200f), p(340f, 640f), p(660f, 640f), p(660f, 200f), p(340f, 200f)),
                listOf(p(340f, 420f), p(660f, 420f)),
            ),
        ),
        "月" to listOf(
            // 甲骨：新月弧框 + 两短横
            listOf(
                listOf(p(360f, 150f), p(640f, 180f), p(700f, 380f), p(640f, 620f),
                    p(360f, 650f), p(300f, 380f), p(360f, 150f)),
                listOf(p(380f, 330f), p(580f, 330f)),
                listOf(p(380f, 470f), p(560f, 470f)),
            ),
            // 金文：方折框 + 两横
            listOf(
                listOf(p(320f, 180f), p(680f, 180f), p(680f, 620f), p(320f, 620f), p(320f, 180f)),
                listOf(p(320f, 350f), p(680f, 350f)),
                listOf(p(320f, 480f), p(680f, 480f)),
            ),
            // 小篆：竖长弯框 + 两横
            listOf(
                listOf(p(430f, 130f), p(570f, 130f), p(610f, 380f), p(570f, 670f),
                    p(430f, 670f), p(390f, 380f), p(430f, 130f)),
                listOf(p(410f, 360f), p(590f, 360f)),
                listOf(p(410f, 500f), p(570f, 500f)),
            ),
            // 隶书：扁框 + 两横
            listOf(
                listOf(p(280f, 220f), p(720f, 220f), p(720f, 600f), p(280f, 600f), p(280f, 220f)),
                listOf(p(280f, 380f), p(720f, 380f)),
                listOf(p(280f, 500f), p(720f, 500f)),
            ),
            // 楷书：规整框 + 两横
            listOf(
                listOf(p(360f, 180f), p(360f, 640f), p(640f, 640f), p(640f, 180f), p(360f, 180f)),
                listOf(p(360f, 360f), p(640f, 360f)),
                listOf(p(360f, 490f), p(640f, 490f)),
            ),
        ),
        "山" to listOf(
            // 甲骨：中峰突起 + 左右低峰 + 底基线
            listOf(
                listOf(p(500f, 180f), p(500f, 620f)),
                listOf(p(260f, 380f), p(360f, 300f), p(420f, 380f),
                    p(580f, 380f), p(640f, 300f), p(740f, 380f)),
                listOf(p(200f, 620f), p(800f, 620f)),
            ),
            // 金文：三直立峰 + 底横
            listOf(
                listOf(p(500f, 200f), p(500f, 600f)),
                listOf(p(300f, 360f), p(300f, 600f), p(700f, 600f), p(700f, 360f)),
                listOf(p(220f, 600f), p(780f, 600f)),
            ),
            // 小篆：中竖 + 左右回弯 + 底横
            listOf(
                listOf(p(500f, 160f), p(500f, 640f)),
                listOf(p(340f, 300f), p(260f, 460f), p(340f, 560f),
                    p(660f, 560f), p(740f, 460f), p(660f, 300f)),
                listOf(p(300f, 640f), p(700f, 640f)),
            ),
            // 隶书：中竖 + 左右竖 + 底横
            listOf(
                listOf(p(500f, 220f), p(500f, 600f)),
                listOf(p(320f, 340f), p(320f, 600f), p(680f, 600f), p(680f, 340f)),
                listOf(p(240f, 600f), p(760f, 600f)),
            ),
            // 楷书：中竖 + 左右竖 + 底横
            listOf(
                listOf(p(500f, 200f), p(500f, 620f)),
                listOf(p(330f, 360f), p(330f, 620f), p(670f, 620f), p(670f, 360f)),
                listOf(p(260f, 620f), p(740f, 620f)),
            ),
        ),
        "水" to listOf(
            // 甲骨：中干 + 左右流折
            listOf(
                listOf(p(500f, 180f), p(500f, 640f)),
                listOf(p(380f, 300f), p(280f, 420f), p(360f, 520f)),
                listOf(p(620f, 300f), p(720f, 420f), p(640f, 520f)),
            ),
            // 金文：中干 + 左右曲流
            listOf(
                listOf(p(500f, 160f), p(500f, 660f)),
                listOf(p(380f, 260f), p(260f, 380f), p(340f, 500f), p(260f, 600f)),
                listOf(p(620f, 260f), p(740f, 380f), p(660f, 500f), p(740f, 600f)),
            ),
            // 小篆：中曲 + 左右萦回
            listOf(
                listOf(p(500f, 150f), p(540f, 380f), p(500f, 650f)),
                listOf(p(400f, 280f), p(300f, 400f), p(380f, 520f), p(300f, 600f)),
                listOf(p(600f, 280f), p(700f, 400f), p(620f, 520f), p(700f, 600f)),
            ),
            // 隶书：竖干 + 左撇右捺
            listOf(
                listOf(p(500f, 180f), p(500f, 640f)),
                listOf(p(360f, 300f), p(260f, 460f), p(360f, 580f)),
                listOf(p(640f, 300f), p(740f, 460f), p(640f, 580f)),
            ),
            // 楷书：竖钩 + 左撇右捺
            listOf(
                listOf(p(500f, 200f), p(500f, 620f)),
                listOf(p(380f, 320f), p(280f, 500f), p(380f, 580f)),
                listOf(p(620f, 320f), p(720f, 500f), p(620f, 580f)),
            ),
        ),
        "人" to listOf(
            // 甲骨：侧立人形两笔
            listOf(
                listOf(p(520f, 180f), p(380f, 380f), p(300f, 600f)),
                listOf(p(520f, 200f), p(620f, 380f), p(720f, 580f)),
            ),
            // 金文：两笔开张
            listOf(
                listOf(p(500f, 180f), p(360f, 400f), p(300f, 620f)),
                listOf(p(500f, 200f), p(640f, 400f), p(720f, 600f)),
            ),
            // 小篆：两笔下垂萦曲
            listOf(
                listOf(p(500f, 160f), p(400f, 380f), p(380f, 640f)),
                listOf(p(500f, 180f), p(600f, 400f), p(620f, 640f)),
            ),
            // 隶书：撇捺分张
            listOf(
                listOf(p(500f, 200f), p(360f, 440f), p(300f, 620f)),
                listOf(p(500f, 220f), p(640f, 440f), p(720f, 600f)),
            ),
            // 楷书：撇捺
            listOf(
                listOf(p(520f, 200f), p(380f, 420f), p(320f, 620f)),
                listOf(p(520f, 220f), p(640f, 440f), p(700f, 600f)),
            ),
        ),
    )
}
