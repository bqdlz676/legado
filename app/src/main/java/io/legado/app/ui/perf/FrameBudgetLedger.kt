package io.legado.app.ui.perf

import io.legado.app.ui.components.ComponentPalette

/**
 * 单帧预算结构账（纯 JVM 层）：把"一帧画了什么"数清楚，再和 16ms 红线对账。
 *
 * 为什么先数 op、不先报毫秒：本仓无 Android 设备、禁本地编译，任何"毫秒"都只能来自
 * 真机探针（[PerfProbe]）。op 数则是代码事实——一页 5 列 × 23 字就是 115 次 drawText，
 * 换谁读代码都一样。先把结构账钉死，探针回来后只需给每个 op 类填单位成本，
 * 不必重做账本；单位成本没标定前，账本只出"可容许均摊"这个上限值，不出假的实测数。
 *
 * 为什么每屏一张账而不是一张总账：七条渲染路径的 op 结构相差两个数量级
 * （阅读页 115 次 drawText vs 启动动画数十个圆），混成一张账就分不清谁先超。
 *
 * 口径：本文件所有 px 由参考屏与真实常量算出，常量来源写在 [Op.anchor] 里；
 * 改常量而账本没跟着变，单测 `PerfBudgetContractTest` 会红。
 */
object FrameBudgetLedger {

    /** 参考屏（写死为唯一口径，换屏必须显式传参，不许偷偷改默认值）。 */
    const val REF_WIDTH_PX: Int = 1080
    const val REF_HEIGHT_PX: Int = 2400
    const val REF_DENSITY: Float = 3f

    /** 绘制 op 类别：单位成本量级不同，必须分类计数（文本与贴图不能合并成"一个 op"）。 */
    enum class OpClass {
        /** 整屏纯色填充。 */
        FILL,

        /** 带渐变 shader 的整屏矩形（每帧新建 shader 就是每帧分配，见 note）。 */
        SHADER_RECT,

        /** 位图平铺（一次 drawBitmap 算一次）。 */
        BITMAP_TILE,

        /** 圆点（粒子 / 墨爆飞屑）。 */
        CIRCLE,

        /** 单字绘制（每次 drawText 算一次，且每字伴一次 measureText 几何测量）。 */
        TEXT,

        /** 直线（进度线 / 折痕阴影）。 */
        LINE,

        /** 路径填充（掀角背面）。 */
        PATH,
    }

    /**
     * 一项 op 计数。
     *
     * @param opClass 类别
     * @param count 一帧内的调用次数（不是图元顶点数）
     * @param note 这一项为什么是这个数（含算式）
     * @param anchor 常量来源 `文件:行号`，无锚点即视为没写
     */
    data class Op(
        val opClass: OpClass,
        val count: Int,
        val note: String,
        val anchor: String,
    )

    /** 一屏一帧的结构账。 */
    data class ScreenFrame(
        val screen: String,
        val ops: List<Op>,
        val allocationsPerFrame: Int,
        val allocationNote: String,
    ) {
        /** 一帧 draw 调用总数。 */
        val drawCalls: Int get() = ops.sumOf { it.count }

        /** 按类别聚合的次数，便于看"谁最贵"。 */
        fun countOf(opClass: OpClass): Int = ops.filter { it.opClass == opClass }.sumOf { it.count }

        /**
         * 均摊可容许耗时（微秒 / op）：16ms ÷ draw 调用总数。
         *
         * 这不是判定阈值——文本 op 与贴图 op 的真实成本差两个数量级，均摊值只回答
         * "这一屏的 op 数已经多到什么程度"。真正的判定是探针 P90 与 16ms 比较。
         */
        fun averageEnvelopeUs(budgetMs: Long = ComponentPalette.FRAME_BUDGET_MS): Double =
            if (drawCalls <= 0) 0.0 else budgetMs * 1000.0 / drawCalls

        /** 每帧对象分配数：GC 抖动的来源，优化只许往下压。 */
        val allocationTotal: Int get() = allocationsPerFrame
    }

    /**
     * 阅读页竖排一帧（`ui/book/read/ink/VerticalPageView.onDraw` 逐行数出来的）。
     *
     * 几何算式（参考屏 1080×2400、density 3.0、18sp 正文）：
     * - 正文 px = 18 × 3 = 54
     * - 版心宽 = 1080 × 0.82 = 885.6；列间距 = 54 × 2.5 = 135；列厚 = 54
     * - 列数 = floor((885.6 + 135) / (54 + 135)) = 5
     * - 字距 = 54 × 1.8 = 97.2；版心高 = 2400 − 54 × 2 = 2292；每列字数 = floor(2292 / 97.2) = 23
     * - 噪声贴片 = 48dp × 3 = 144px；横 ceil(1080/144) = 8、纵 ceil(2400/144) = 17 → 136 次贴图
     */
    fun readerVertical(
        widthPx: Int = REF_WIDTH_PX,
        heightPx: Int = REF_HEIGHT_PX,
        density: Float = REF_DENSITY,
        bodySp: Float = 18f,
        particles: Int = 28,
        flecksActive: Boolean = false,
    ): ScreenFrame {
        val bodyPx = bodySp * density
        val textBlock = widthPx * 0.82f
        val columnGap = bodyPx * 2.5f
        val columns = ((textBlock + columnGap) / (bodyPx + columnGap)).toInt().coerceAtLeast(1)
        val pitch = bodyPx * 1.8f
        val contentHeight = heightPx - bodyPx * 2f
        val rows = if (pitch > 0f) (contentHeight / pitch).toInt().coerceAtLeast(0) else 0
        val cells = columns * rows
        val tilePx = 48f * density
        val tileCols = if (tilePx > 0f) Math.ceil((widthPx / tilePx).toDouble()).toInt() else 0
        val tileRows = if (tilePx > 0f) Math.ceil((heightPx / tilePx).toDouble()).toInt() else 0
        val tiles = tileCols * tileRows

        val ops = ArrayList<Op>(8)
        ops += Op(OpClass.FILL, 1, "宣纸底 drawColor 整屏", "ui/book/read/ink/VerticalPageView.kt:246")
        ops += Op(
            OpClass.SHADER_RECT, 2,
            "烛光径向 + 右下墨纱线性，各一次整屏 drawRect；两个 shader 每帧新建",
            "VerticalPageView.kt:283/293（shader 在 273/286 新建）",
        )
        ops += Op(
            OpClass.BITMAP_TILE, tiles,
            "颗粒平铺 ${tileCols}×${tileRows} 次 drawBitmap（贴片 ${tilePx.toInt()}px，非降级态）",
            "VerticalPageView.kt:318-332（贴片 48dp 见 :298）",
        )
        ops += Op(
            OpClass.CIRCLE, particles,
            "氛围粒子 $particles 颗（低端机 14 颗，见 InkTokens:160/:217）",
            "VerticalPageView.kt:357-377",
        )
        ops += Op(
            OpClass.TEXT, cells,
            "正文 ${columns} 列 × ${rows} 字 = ${cells} 次 drawText，每字伴一次 measureText",
            "VerticalPageView.kt:254-258、456-490",
        )
        ops += Op(OpClass.LINE, 2, "右缘进度线：底灰 + 朱砂已读段", "VerticalPageView.kt:411-423")
        ops += Op(
            OpClass.CIRCLE, if (flecksActive) 1 + 6 else 0,
            "点字墨爆：1 圈 + 6 飞屑，仅在 100ms 窗口内",
            "VerticalPageView.kt:381-407（6 飞屑见 InkTokens:210）",
        )
        ops += Op(OpClass.PATH, 1, "掀角背面路径（进度 0 时提前 return，按最贵态计 1）", "VerticalPageView.kt:427-442")
        ops += Op(OpClass.LINE, 1, "掀角折痕阴影线", "VerticalPageView.kt:449-453")

        return ScreenFrame(
            screen = "阅读页竖排（参考屏 1080×2400 @3x）",
            ops = ops,
            allocationsPerFrame = allocationsForReader(cells),
            allocationNote = "每帧分配：2 个 shader（RadialGradient/LinearGradient）+ 每字一个 String" +
                "（cell.char.toString()）+ 每字一个 FontMetrics + 掀角 Path 1 个 ≈ ${3 + cells * 2} 个对象",
        )
    }

    /**
     * 阅读页每帧对象分配的保守计数：2 shader + cells×2（String + FontMetrics）+ 1 Path。
     * 单独抽成函数便于单测钉住"分配只许减"。
     */
    fun allocationsForReader(cells: Int): Int = 3 + cells * 2

    /**
     * 地球仪 + 宇宙观一帧（`ui/map/globe/host/EarthGlobePass.kt` 逐段数出来的）。
     *
     * 关键事实：`render/DrawBudget.kt` 按「pass 条数」计预算（LOD0 ≤10），而本 pass 实际按
     * 「图元」逐个画——900 颗星 900 次 drawCircle、昼夜球壳 18×18 栅格逐格着色、道相 3 条线
     * 各切 32 段。两者相差两个数量级：预算说 10 ≤ 15 合格，真实原语数约 1400。这不是谁写错，
     * 是**预算口径与实现口径不一致**，账本必须按图元计数，否则预算永远绿、帧率永远靠运气。
     *
     * 数量来源：星场 `GlobeConfig.STAR_COUNT=900`（:61）；势力 `data/SeedPowers.kt` 12 条；
     * 城池 `data/SeedAtlas.kt` 46 条；路线粒子 `GlobeConfig.PARTICLES_PER_ROUTE=12`（:161）；
     * 道相采样步数 `host/CosmoLayerMount.kt:22` LINE_STEPS=33（每线 32 段）；
     * 五方锚点 5 个（`astro/cosmo/CosmoLayer.kt` 五方）、直射点 1 个 + 光晕 1 层；
     * 昼夜栅格 `DAY_NIGHT_GRID=18`，圆盘内单元 ≈ π/4 × 18² ≈ 254。
     *
     * 图层开关：RIVER / CONTOUR / SATELLITE 默认关，layerMask 位关闭时整段零绘制，不计入本账；
     * 三层数据兜底为空，矢量 / 纹理插口就位后再按实测补账。
     *
     * @param stars 星场总数（上限，实际按 depth>0 只画前半球，约一半）
     * @param cosmoVisible cosmo 是否为非 null（null 时必须零图元，与 24 棒「零残留」同向）
     * @param dayNightCells 昼夜球壳圆盘内栅格单元数（18×18 内接圆 ≈ 254）
     */
    fun globeCosmo(
        stars: Int = 900,
        powers: Int = 12,
        markers: Int = 46,
        labels: Int = 46,
        routeParticles: Int = 12,
        cosmoVisible: Boolean = true,
        dayNightCells: Int = 254,
    ): ScreenFrame {
        val lineSegments = 3 * 32 // 回归线 2 条 + 物候线 1 条，各 33 点 → 32 段
        val anchorDots = 5
        val subsolar = 2 // 本体 + 光晕
        val ops = ArrayList<Op>(13)
        ops += Op(OpClass.FILL, 1, "绢帛暗底 drawRect", "EarthGlobePass.kt:绢帛暗底")
        ops += Op(
            OpClass.FILL, dayNightCells,
            "昼夜球壳 18×18 栅格圆盘内单元各一次 drawRect（夜侧 0.15 亮度 + 晨昏 5° 过渡）",
            "EarthGlobePass.kt:drawDayNightShell",
        )
        ops += Op(
            OpClass.CIRCLE, stars,
            "$stars 颗程序化星各一次 drawCircle（深度>0 才画，实际约半）",
            "EarthGlobePass.kt:星场（星数 GlobeConfig.kt:61）",
        )
        ops += Op(OpClass.CIRCLE, 1, "大气外圈辉光（球壳底色由昼夜栅格逐格着色）", "EarthGlobePass.kt:辉光圈")
        ops += Op(OpClass.PATH, powers, "$powers 个势力多边形各一条 Path", "EarthGlobePass.kt:势力色块")
        ops += Op(OpClass.PATH, 1, "大圆路线描边 Path（每帧重新采样 + 新建 Path）", "EarthGlobePass.kt:路线描边")
        ops += Op(OpClass.CIRCLE, 1 + routeParticles, "锋芒 1 + 流动金粒子 $routeParticles", "EarthGlobePass.kt:路线粒子")
        ops += Op(OpClass.LINE, markers, "$markers 根城池光针", "EarthGlobePass.kt:城池光针")
        ops += Op(OpClass.CIRCLE, markers, "$markers 个光针顶端金点", "EarthGlobePass.kt:光针顶金点")
        ops += Op(
            OpClass.LINE, if (cosmoVisible) lineSegments else 0,
            "道相 3 条线 × 32 段 = $lineSegments 次 drawLine（cosmo=null 时恒 0）",
            "host/CosmoLayerMount.kt:83-90/121-131",
        )
        ops += Op(
            OpClass.CIRCLE, if (cosmoVisible) anchorDots + 1 + 1 else 0,
            "五方锚点 5（当令再叠 1 实心）+ 直射点本体 + 光晕",
            "host/CosmoLayerMount.kt:92-118",
        )
        ops += Op(OpClass.TEXT, labels, "$labels 条地名标签各一次 drawText", "EarthGlobePass.kt:地名标签")
        ops += Op(OpClass.CIRCLE, 2, "云层壳描边 + 日盘", "EarthGlobePass.kt:云层壳 + 日盘")
        ops += Op(OpClass.PATH, 1, "分野脉冲 overlay（一行调用，内部一条 Path）", "EarthGlobePass.kt:分野脉冲")

        return ScreenFrame(
            screen = "地球仪 + 宇宙观（参考视口 1080×2400）",
            ops = ops,
            allocationsPerFrame = stars * 2 + 3 + powers * 2 + routeParticles + markers * 2 +
                labels * 2 + 3 * 33 * 2,
            allocationNote = "每帧分配：每颗星 2 个 Color（本体 + copy(alpha)）→ ${stars * 2}；" +
                "势力每个 Path + Color；路线每帧重新采样 List + map 副本 + Path；" +
                "道相每条线 33 点 × Pair ≈ 198 个；昼夜栅格 Color 为值类不堆 Heap " +
                "-> 合计约 ${stars * 2 + 200} 个/帧",
        )
    }

    /**
     * 战役回放一帧（`ui/map/crossing/shell/CrossingShell.kt` 逐段数出来的）。
     *
     * 这一屏的结构账有个反直觉结论：**大头不是部队，是地形**。
     * `:645-655` 双层 for 把 32×32 高度栅格每帧画 1024 次 `drawRect`，
     * 而地形在一局推演里不随帧变化（只有部队/路线/盲区随回合变）——
     * 于是每帧 1000+ 次纯重复劳动，占整屏 90% 以上图元。
     *
     * 部队数不取 `Campaign.sectors`（该字段不存在，属早期假设），取数据实读：
     * `app/src/main/assets/topics/cpc/chishui_phases.json` 四相各 8 支（红 5 + 敌 3），
     * 渡口每相 3 个（三渡 2 个），即 [corps]=8、[fords]=3。
     * `armies[].strength` 全为 null（文献未载兵力）——UI 侧不许拿 0 顶替，这是渲染分支不是性能问题。
     *
     * @param riverCells 河道格数：数据侧 `map.riverCells()` 决定，未取数时传 0，
     *   **默认 0 会让 return 的是"下限账"，不是"完整账"**——调用方必须知道自己拿的是哪一个。
     * @param routeSegments 行军路线总段数（各部队 route.size-1 之和），同上未取时传 0。
     */
    fun crossingReplay(
        gridN: Int = 32,
        corps: Int = 8,
        fords: Int = 3,
        riverCells: Int = 0,
        routeSegments: Int = 0,
        blindCorps: Int = 0,
    ): ScreenFrame {
        val terrainCells = gridN * gridN
        val ops = ArrayList<Op>(8)
        ops += Op(OpClass.FILL, 1, "绢帛底 drawRect", "CrossingShell.kt:642")
        ops += Op(
            OpClass.FILL, terrainCells,
            "高度栅格 $gridN×$gridN 每格一次 drawRect（局内不变，属纯重复劳动）",
            "CrossingShell.kt:645-655（GRID_N engine/CampaignController.kt:1038）",
        )
        // 未取到河道/路线数时（=0）不建条目：0 图元的条目会让账本看起来"数清了"，其实没有。
        if (riverCells > 0) {
            ops += Op(OpClass.FILL, riverCells, "河道细带每格一次 drawRect", "CrossingShell.kt:659-665")
        }
        ops += Op(OpClass.CIRCLE, fords, "$fords 个渡口各 1 圈", "CrossingShell.kt:668-678")
        ops += Op(OpClass.LINE, fords, "$fords 个渡口各 1 根金柱", "CrossingShell.kt:668-678")
        ops += Op(OpClass.LINE, routeSegments, "行军路线 $routeSegments 段 drawLine", "CrossingShell.kt:682-698")
        ops += Op(OpClass.FILL, corps, "$corps 支部队各 1 个底色块", "CrossingShell.kt:701-733")
        ops += Op(OpClass.CIRCLE, corps, "$corps 支部队各 1 个角色圆", "CrossingShell.kt:701-733")
        ops += Op(OpClass.CIRCLE, corps, "$corps 支部队各 1 道辉光环", "CrossingShell.kt:701-733")
        ops += Op(OpClass.CIRCLE, blindCorps, "$blindCorps 支盲区部队各 1 圈", "CrossingShell.kt drawBlindZone")
        ops += Op(OpClass.TEXT, blindCorps, "$blindCorps 支盲区部队各 1 行文案", "CrossingShell.kt drawBlindZone")

        return ScreenFrame(
            screen = "战役回放（参考视口，地形 $gridN×$gridN）",
            ops = ops,
            // 只计可确证的分配：每部队 3 个 Color copy + 1 个 Path（路线）、每渡口 1 个 Path。
            // 地形格是否每格新建 Color 未逐行核 → 用「估算」标，不写成实测。
            allocationsPerFrame = corps * 4 + fords * 2 + 24,
            allocationNote = "估算（未逐行核地形格）：部队 ${corps}×4 + 渡口 ${fords}×2 + 固定约 24；" +
                "真机以 AllocationTracker 为准，本文不冒充实测",
        )
    }

    /**
     * 发现页手卷一帧（`ui/main/explore/InkExploreScreen.kt:193-256`）。
     *
     * 反直觉结论：这一屏**一屏看不到几张卡**。
     * 9 列宽度（`:207-252`）：76 / 188 / 286 / 292 / 300 / [300 条件] / 220 / 180 / 260 dp；
     * `PagePadding = 16.dp`（`InkExploreTokens.kt:88`）、`CardGap = 10.dp`（`:91`）。
     * 360dp 屏可见内容宽 = 360 − 32 = 328dp；76 + 10 + 188 = 274 → 第 3 列只露 54dp（19%）。
     *
     * 所以颗粒平铺只有 2–3 次 `drawRect`（对比阅读页 136 次，同一件事差 50 倍）。
     * 本屏真正的分配源是**骨架光带**：1.5s 扫过 = 90 帧 × 每卡 4 个对象（`ui/card/CardBase.kt:255-268`
     * 每帧新建 `linearGradient` + 色 list + 2 个 `Offset`）。
     *
     * @param visibleCards 一屏完整成型的卡数（几何推算 2–3，含下滑后进入视野者）
     * @param skeletonCards 骨架占位卡数（实现决定，常见 6，标估算）
     * @param prefetchColumns 预取列数（`LazyRow` 未设 `beyondBoundsItemCount` → 默认相邻 1 页 = 3 列）
     */
    fun exploreFeed(
        visibleCards: Int = 3,
        skeletonCards: Int = 6,
        prefetchColumns: Int = 3,
    ): ScreenFrame {
        val skeletonFrames = 90 // 1500ms / 60fps
        val ops = ArrayList<Op>(5)
        ops += Op(OpClass.FILL, 1, "手卷纸色底 drawRect", "InkExploreScreen.kt:198")
        ops += Op(
            OpClass.FILL, visibleCards,
            "$visibleCards 张可见卡各 1 次 drawRect(noiseBrush)（REPEAT 平铺，零分配）",
            "ui/card/CardBase.kt:238-247",
        )
        ops += Op(
            OpClass.SHADER_RECT, skeletonCards,
            "骨架态 $skeletonCards 张占位卡各 1 次 drawRect(linearGradient)（每帧新建 brush）",
            "ui/card/CardBase.kt:255-268",
        )
        return ScreenFrame(
            screen = "发现页手卷（9 列，预取 $prefetchColumns 列）",
            ops = ops,
            allocationsPerFrame = 0,
            allocationNote = "静止态 0 分配；骨架态 $skeletonFrames 帧 × $skeletonCards 卡 × 4 对象 ≈ " +
                "${skeletonFrames * skeletonCards * 4} 个/次进屏（色 list + 2 Offset + Brush），" +
                "这是本屏唯一值得压的分配源；预取进内存卡数 ≈ $prefetchColumns 列 × 2–3 卡",
        )
    }

    /**
     * 半屏 Sheet 一帧（`ComponentPalette.kt:122-123` ζ=0.72、k=320）。
     *
     * 这一屏的成本不是图元数，而是「弹簧积分帧数 × 内容重绘面积」：
     * ω₀ = √320 = 17.89 rad/s，ω_d = 17.89×√(1−0.72²) = 12.41 → 周期 0.506s；
     * 包络 e^(−12.88t) 衰减到 1% 需 0.358s、到 0.1% 需 0.536s → **22~32 帧 @60Hz**。
     * 弹簧本身零图元，但每帧都触发内容重组，所以内容图元数要乘进这 22–32 帧里看。
     *
     * @param contentOps 调用方 Sheet 的内容图元数（由该 Sheet 自己数，这里不替它编）
     */
    fun halfSheet(contentOps: Int = 0, springFrames: Int = 32): ScreenFrame {
        val ops = ArrayList<Op>(3)
        ops += Op(OpClass.SHADER_RECT, 1, "磨砂毛玻璃底 1 次 drawRect(blur brush)", "ComponentPalette.kt:122-123 弹簧档同源")
        if (contentOps > 0) {
            ops += Op(OpClass.FILL, contentOps, "Sheet 内容图元 $contentOps 项（调用方数）", "调用方")
        }
        return ScreenFrame(
            screen = "半屏 Sheet（弹簧 ζ=0.72 / k=320，$springFrames 帧入场）",
            ops = ops,
            allocationsPerFrame = 0,
            allocationNote = "弹簧零分配；入场 $springFrames 帧内每帧整内容重组，" +
                "真实代价 = $springFrames × 内容绘制量，不是 $springFrames × 上面这几个图元",
        )
    }

    /**
     * 画板 InkSlate 一帧。
     *
     * 记账口径与前六屏不同：画板是**整页位图合成**，一帧 = 1 次 `drawImage`（整页）+ 光标，
     * 图元数永远是 2 —— 所以这一屏不能按图元判，必须按**像素数**判：
     * 参照片 1080×2400 整页 = 2.59M px；导出长边 4096（`contract/InkExportPayload.kt:35`）→ 7.55M px = 30.2MB。
     * 撤销若为整页重绘，一次 = 2.59M px（参照片）。
     */
    fun inkSlate(pageWidthPx: Int = 1080, pageHeightPx: Int = 2400): ScreenFrame {
        val pagePx = pageWidthPx.toLong() * pageHeightPx
        val ops = ArrayList<Op>(3)
        ops += Op(OpClass.BITMAP_TILE, 1, "整页笔迹位图 1 次 drawImage", "ui/components/inkslate/InkSlateCanvas.kt")
        ops += Op(OpClass.CIRCLE, 1, "笔尖光标 1 圈", "ui/components/inkslate/InkSlateCanvas.kt")
        return ScreenFrame(
            screen = "画板 InkSlate（整页 ${pageWidthPx}×$pageHeightPx = ${pagePx / 1_000_000.0}M px）",
            ops = ops,
            allocationsPerFrame = 0,
            allocationNote = "帧内 0 分配；真正的账在像素与字节：整页 ARGB = ${pagePx * 4 / 1024 / 1024}MB，" +
                "导出长边 4096 → 7.55M px ≈ 30.2MB（方形页 67.1MB）；" +
                "点预算 240k（`InkSlatePalette.kt:60`）、撤销 64 步（`:51`）",
        )
    }

    /**
     * 启动动画峰值帧（1000–1200ms 金粉爆，`ui/welcome/LuowenSplashTokens.kt`）。
     *
     * 峰值帧 = 金 76（`:76`）+ 墨残余 ≈12（48 已吸入成字，`INK_ROUND/FILAMENT/SPLAT = 22/14/12`）
     * + 字形/山脊/扫线/辉光 4 + 黑底 1 = **93**。均摊 16000/93 = 172µs/op，
     * 比阅读页宽松 3 倍、比地球仪宽松 12 倍 → 启动动画本身不是性能问题，除非粒子每帧新建对象。
     */
    fun splash(gold: Int = 76, inkResidual: Int = 12, inkTotal: Int = 48): ScreenFrame {
        val ops = ArrayList<Op>(5)
        ops += Op(OpClass.FILL, 1, "启动页黑底 #0A0C14 drawRect", "LuowenSplashTokens.kt:36")
        ops += Op(OpClass.CIRCLE, inkResidual, "墨残余 $inkResidual 颗（总 $inkTotal = 22 圆 + 14 丝 + 12 溅）", "LuowenSplashTokens.kt:72-75")
        ops += Op(OpClass.CIRCLE, gold, "金粉 $gold 颗（寿命 1200+500ms，峰值帧全在）", "LuowenSplashTokens.kt:76")
        ops += Op(OpClass.PATH, 2, "「落文」凝墨字形 + 远山脊线各 1 条 Path", "LuowenSplashTokens.kt:57-58")
        ops += Op(OpClass.CIRCLE, 1, "暖金辉光 1 圈", "LuowenSplashTokens.kt:33")
        ops += Op(OpClass.LINE, 1, "暖金扫线 1 段（1400–1800ms）", "LuowenSplashTokens.kt:60-61")
        return ScreenFrame(
            screen = "启动动画峰值帧（1150ms 金粉爆，2800ms 编排）",
            ops = ops,
            allocationsPerFrame = 0,
            allocationNote = "token 文件自述「引擎帧循环只做确定性推进，不做分配」（:84），" +
                "但未被断言证明 → 已列为给 24 棒的判据②（AllocationTracker 验 ≤20/帧）",
        )
    }

    /** 全部已知屏的结构账（未接的屏返回 null，不许用空账冒充"已测"）。 */
    fun of(screen: PerfScreen, widthPx: Int = REF_WIDTH_PX, heightPx: Int = REF_HEIGHT_PX): ScreenFrame? =
        when (screen) {
            PerfScreen.READER_VERTICAL -> readerVertical(widthPx, heightPx)
            PerfScreen.GLOBE_COSMO -> globeCosmo()
            PerfScreen.REPLAY_CROSSING -> crossingReplay()
            PerfScreen.EXPLORE_FEED -> exploreFeed()
            PerfScreen.HALF_SHEET -> halfSheet()
            PerfScreen.INK_SLATE -> inkSlate(widthPx, heightPx)
            PerfScreen.SPLASH -> splash()
        }

    /** 七条渲染路径。null 账 = 尚未数清，计划里对应 N-007~N-010。 */
    enum class PerfScreen(val label: String) {
        READER_VERTICAL("阅读页竖排"),
        GLOBE_COSMO("地球仪 + 宇宙观"),
        REPLAY_CROSSING("战役回放"),
        EXPLORE_FEED("发现页手卷"),
        HALF_SHEET("半屏 Sheet"),
        INK_SLATE("画板 InkSlate"),
        SPLASH("启动动画"),
    }
}
