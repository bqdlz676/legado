package io.legado.app.core.render

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * 线装书折页与锁线装订版式纯规则内核（纯 JVM，零平台依赖，只出几何，不做绘制）。
 *
 * 为什么归 core：把「连续版面按折帖切分、帖内折缝位置与书脊折痕宽度、沿脊锁线针位、
 * 帖与帖之间叠压次序、折缝两侧版面区（供镜像翻折）」建成给定页数与装订参数后的纯规则
 * 判定；不读时钟、不持有视图状态、不触碰平台 `View`，不 import `android.*` 与
 * `io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。折页实际
 * 绘制（绢帛底纹、折痕压暗、暖金辉光、墨爆粒子）、翻折动画与手势归后置皮肤层 / 接线层，
 * 本件只回传只读几何快照。
 *
 * 〔与 W59 / W83 的分工口径〕
 * - W59 [PageShadowContract]（书页阴影）：管**翻页过程中**单页弯曲角、投影偏移、模糊
 *   半径、背页可见比例与书脊暗角，是一页在翻页帧上的投影参数；本件管**单本书内**折帖
 *   切分、折缝位置、锁线针位与帖间叠压，不推演翻页帧上的投影强度。两件由接线层各自
 *   挂载，互不持有对方状态。
 * - W83 [BookshelfStack]（书架排布）：管**书架层多本**排布——哪本书落在哪一叠、叠内
 *   偏移、换行与行宽预算；本件只推演**单本内部**的帖与线，不参与多本落架。
 *
 * 〔口径冻结〕
 * - 单位：栅格格，1 字身 = 1 格；原点为书脊天头侧脊根，x 轴向书口，y 轴向地脚，0 起始。
 * - 线装每帖页数必须为偶数（一张纸对折出两页）；末帖不足仍成帖，允许奇数页尾帖，尾帖
 *   多出的半张由接线层按半页版面解释，本件不补页、不并帖。
 * - 叠压次序按右起左行惯例：首帖（含第一页）居右最外，后续帖逐帖叠于首帖之下。
 * - 残缺 / 非法输入一律落封闭 sealed 分支：[StitchBindingOutcome.Bound] /
 *   [StitchBindingOutcome.Adjusted] / [StitchBindingOutcome.Unsupported] /
 *   [StitchBindingOutcome.InsufficientData]，四态互斥，禁 `null` 兜底、禁静默并帖、
 *   禁猜默认针距。阈值 / 系数集中在本对象常量区，函数体内不散落魔法数。
 */
object StitchBindingLayout {

    // ---- 常量区：厚度系数、针距与折痕比例集中一处，调参只动本区 ----

    /** 单页版面基准宽（格）：未显式给定页宽时，折缝两侧版面区按此折算叶宽。 */
    const val DEFAULT_PAGE_WIDTH_CELLS: Double = 8.0

    /** 单帖基础厚度（格）：即便帖内仅一页，脊侧仍留一条可见帖边，不塌成一条线。 */
    const val BASE_QUIRE_THICKNESS_CELLS: Double = 0.6

    /** 每页折算帖厚（格 / 页）：页数累积成帖厚的线性系数；帖越厚，锁线针距越密。 */
    const val PER_PAGE_THICKNESS_CELLS: Double = 0.02

    /** 参考帖厚（格）：针距按「基准针距 × 参考厚 / 实际厚」折算，厚帖针距收窄。 */
    const val REFERENCE_THICKNESS_CELLS: Double = 1.0

    /** 帖数硬上限：超出后走 Adjusted 分支，按偶数每帖页数上调把帖数压回上限内。 */
    const val MAX_QUIRES: Int = 12

    /** 基准锁线针距（格）：参考帖厚下相邻两针沿脊的纵向间距。 */
    const val DEFAULT_STITCH_SPACING_CELLS: Double = 2.0

    /** 针距下限（格）：帖再厚也不把针距压成零，避免针位叠成一条实线。 */
    const val MIN_STITCH_SPACING_CELLS: Double = 0.5

    /** 书脊折痕宽占脊宽比例：折痕区 = 书脊宽 × 此比例，居中贴脊根。 */
    const val CREASE_WIDTH_RATIO: Double = 0.15

    /** 每帖最少针数：天地各一针，帖再薄也不少于两针，保证帖身被线锁住。 */
    const val MIN_STITCHES_PER_QUIRE: Int = 2

    /** 每页折算针位预算：每满此页数加一针；帖厚增长时针数随页数同步增加，针距收窄。 */
    const val PAGES_PER_STITCH: Int = 6

    /**
     * 装订版式入口：校验 → 折帖切分 → 帖数上限判定 → 折缝 / 针位 / 叠压几何四态收口。
     *
     * 纯函数：不读时钟、不抛运行时异常、不就地改动入参；同输入两次调用结果一致（确定性）。
     *
     * @param pageCount 全书页数；0 落 [StitchBindingOutcome.InsufficientData]，负值落
     *   [StitchBindingOutcome.Unsupported]。
     * @param pagesPerQuire 每帖页数；必须 > 0 且为偶数（线装一张纸对折两页），否则落
     *   [StitchBindingOutcome.Unsupported]。
     * @param spineWidthCells 书脊宽（格）；必须 > 0，决定折痕区宽度；≤ 0 落 Unsupported。
     * @param stitchSpacingCells 基准锁线针距（格）；必须 > 0，厚帖按帖厚折算收窄；
     *   ≤ 0 落 Unsupported。
     * @param pageWidthCells 单叶版面宽（格）；必须 > 0，决定折缝两侧版面区宽度。
     */
    fun layout(
        pageCount: Int,
        pagesPerQuire: Int,
        spineWidthCells: Double,
        stitchSpacingCells: Double = DEFAULT_STITCH_SPACING_CELLS,
        pageWidthCells: Double = DEFAULT_PAGE_WIDTH_CELLS,
    ): StitchBindingOutcome {
        // ① 非有限闸：NaN / ±Infinity 无法参与几何折算，显式数据不足，不按 0 兜底。
        if (!spineWidthCells.isFinite() ||
            !stitchSpacingCells.isFinite() ||
            !pageWidthCells.isFinite()
        ) {
            return StitchBindingOutcome.InsufficientData(
                "输入含非有限值（NaN / ±Infinity）：书脊宽 ${spineWidthCells}、" +
                    "针距 ${stitchSpacingCells}、页宽 ${pageWidthCells}；无法参与折帖与针位计算，" +
                    "须上层补有效采样",
            )
        }
        // ② 页数闸：0 页无帖可折，属数据不足；负页数属规格外输入，显式拒绝。
        if (pageCount == 0) {
            return StitchBindingOutcome.InsufficientData(
                "页数为 0：无版面可折帖装订，须上层回传至少一页内容",
            )
        }
        if (pageCount < 0) {
            return StitchBindingOutcome.Unsupported(
                "页数非法：${pageCount}（须 ≥ 0）；负页数不存在可装订的版面",
            )
        }
        // ③ 每帖页数闸：≤ 0 无切分粒度；奇数页无法对折成帖（线装需偶数页）。
        if (pagesPerQuire <= 0) {
            return StitchBindingOutcome.Unsupported(
                "每帖页数非法：${pagesPerQuire}（须 > 0）；0 或负粒度无法切分折帖",
            )
        }
        if (pagesPerQuire % 2 != 0) {
            return StitchBindingOutcome.Unsupported(
                "每帖页数为奇数：${pagesPerQuire}（线装需偶数页，一张纸对折出两页）；" +
                    "须上层回传偶数每帖页数",
            )
        }
        // ④ 针距闸：≤ 0 时针位沿脊无合法间距，拒绝进入针位推演。
        if (stitchSpacingCells <= 0.0) {
            return StitchBindingOutcome.Unsupported(
                "锁线针距非法：${stitchSpacingCells} 格（须 > 0）；非正针距下针位叠成一点",
            )
        }
        // ⑤ 书脊宽闸：≤ 0 时折痕区与版面横向预算无定义，不按一条线兜底。
        if (spineWidthCells <= 0.0) {
            return StitchBindingOutcome.Unsupported(
                "书脊宽非法：${spineWidthCells} 格（须 > 0）；非正脊宽下折缝与折痕无横向预算",
            )
        }
        // ⑥ 页宽闸：≤ 0 时折缝两侧版面区无叶宽，显式拒绝。
        if (pageWidthCells <= 0.0) {
            return StitchBindingOutcome.Unsupported(
                "单叶页宽非法：${pageWidthCells} 格（须 > 0）；非正页宽下两侧版面区无宽度",
            )
        }

        // ⑦ 按原每帖页数切分；末帖不足仍成帖（短帖允许奇数页）。
        val rawQuires = splitQuires(
            pageCount = pageCount,
            pagesPerQuire = pagesPerQuire,
            spineWidthCells = spineWidthCells,
            pageWidthCells = pageWidthCells,
        )

        // ⑧ 帖数超上限：上调每帖页数到偶数，把帖数压回上限内；调整前后两套切分都回传，
        //    不静默丢弃原切分，上层可据 reason 判断是否需要回退参数。
        if (rawQuires.size > MAX_QUIRES) {
            val adjustedPerQuire = evenCeil(ceil(pageCount.toDouble() / MAX_QUIRES).toInt())
            val adjustedQuires = splitQuires(
                pageCount = pageCount,
                pagesPerQuire = adjustedPerQuire,
                spineWidthCells = spineWidthCells,
                pageWidthCells = pageWidthCells,
            )
            return StitchBindingOutcome.Adjusted(
                quires = rawQuires,
                quiresAfter = adjustedQuires,
                reason = "帖数 ${rawQuires.size} 超过上限 $MAX_QUIRES；已把每帖页数上调到 " +
                    "$adjustedPerQuire 页（偶数），调整后 ${adjustedQuires.size} 帖",
            )
        }

        val stitches = buildStitches(rawQuires, stitchSpacingCells)
        return StitchBindingOutcome.Bound(quires = rawQuires, stitches = stitches)
    }

    // ---- 内部实现 ----

    /**
     * 折帖切分：从第 0 页起按每帖页数顺次切段，末段不足每帖页数仍独立成帖。
     * @return 帖序列，帖序即右起左行阅读次序；不可变列表，供打包 / 针位复用。
     */
    private fun splitQuires(
        pageCount: Int,
        pagesPerQuire: Int,
        spineWidthCells: Double,
        pageWidthCells: Double,
    ): List<QuireLayout> {
        val quires = ArrayList<QuireLayout>()
        var cursor = 0
        var index = 0
        while (cursor < pageCount) {
            val end = min(cursor + pagesPerQuire, pageCount)
            val count = end - cursor
            quires.add(
                buildQuire(
                    quireIndex = index,
                    firstPage = cursor,
                    lastPage = end - 1,
                    pageCount = count,
                    spineWidthCells = spineWidthCells,
                    pageWidthCells = pageWidthCells,
                ),
            )
            cursor = end
            index += 1
        }
        return quires
    }

    /**
     * 组一帖几何快照：帖厚、折痕宽、帖内折缝序列、叠压层序一并落定。
     * @param firstPage 帖内首页页序（0 起始，含）；[lastPage] 为帖内末页（含）。
     */
    private fun buildQuire(
        quireIndex: Int,
        firstPage: Int,
        lastPage: Int,
        pageCount: Int,
        spineWidthCells: Double,
        pageWidthCells: Double,
    ): QuireLayout {
        // 帖厚：基础厚 + 每页线性折算；厚帖在锁线时针距收窄、针数增加。
        val thicknessCells = BASE_QUIRE_THICKNESS_CELLS +
            PER_PAGE_THICKNESS_CELLS * pageCount
        // 折痕宽：占脊宽固定比例，居中贴脊根；脊宽越大折痕区越宽。
        val creaseWidthCells = spineWidthCells * CREASE_WIDTH_RATIO
        val seamX = spineWidthCells / 2.0

        // 帖内折缝：一张对折纸对应一条折缝；奇数尾帖多出的半张仍占一条折缝位。
        val sheetCount = ceil(pageCount / 2.0).toInt()
        val foldPositions = ArrayList<FoldPosition>(sheetCount)
        repeat(sheetCount) { sheetIndex ->
            val alongSpineY = if (sheetCount == 1) {
                thicknessCells / 2.0
            } else {
                thicknessCells * sheetIndex / (sheetCount - 1)
            }
            // 折缝两侧版面区：左叶贴折痕内侧，右叶在折痕另一侧；翻折后右叶镜像覆盖左叶。
            val leftArea = FoldPageArea(
                side = PageSide.LEFT,
                xCells = seamX + creaseWidthCells / 2.0,
                widthCells = pageWidthCells,
                mirrored = false,
            )
            val rightArea = FoldPageArea(
                side = PageSide.RIGHT,
                xCells = seamX - creaseWidthCells / 2.0 - pageWidthCells,
                widthCells = pageWidthCells,
                mirrored = true,
            )
            foldPositions.add(
                FoldPosition(
                    sheetIndex = sheetIndex,
                    seamX = seamX,
                    creaseWidthCells = creaseWidthCells,
                    alongSpineY = alongSpineY,
                    leftArea = leftArea,
                    rightArea = rightArea,
                ),
            )
        }

        // 叠压次序：首帖居右最外（叠在首帖之上），后续帖逐帖叠于首帖之下。
        val relation = if (quireIndex == 0) {
            StackRelation.OVER_FIRST_QUIR
        } else {
            StackRelation.UNDER_FIRST_QUIR
        }
        return QuireLayout(
            quireIndex = quireIndex,
            firstPage = firstPage,
            lastPage = lastPage,
            pageCount = pageCount,
            thicknessCells = thicknessCells,
            creaseWidthCells = creaseWidthCells,
            foldPositions = foldPositions,
            layerIndex = quireIndex,
            relativeToFirst = relation,
        )
    }

    /**
     * 锁线针位：逐帖沿脊纵向布针；帖厚越大，折算针距越密、针数越多，针位在帖内均布。
     * @param baseSpacingCells 基准针距（格）；已通过前置闸 > 0。
     */
    private fun buildStitches(
        quires: List<QuireLayout>,
        baseSpacingCells: Double,
    ): List<StitchSlot> {
        val slots = ArrayList<StitchSlot>()
        var globalY = 0.0
        quires.forEach { quire ->
            val thickness = quire.thicknessCells
            // 厚帖针距收窄：基准针距 × 参考厚 / 实际厚，触针距下限即封，不再压密。
            val targetSpacing = (baseSpacingCells * REFERENCE_THICKNESS_CELLS / thickness)
                .coerceAtLeast(MIN_STITCH_SPACING_CELLS)
            // 针数双口径取大：按帖厚 / 目标针距排一针，再按每页针位预算补针；
            // 页数越多针数越多，实际针距 = 帖厚 / (针数 - 1)，随帖厚单调收窄。
            val byThickness = ceil(thickness / targetSpacing).toInt()
            val byPages = ceil(quire.pageCount.toDouble() / PAGES_PER_STITCH).toInt()
            val stitchCount = max(MIN_STITCHES_PER_QUIRE, max(byThickness, byPages))
            repeat(stitchCount) { k ->
                val y = if (stitchCount == 1) {
                    globalY + thickness / 2.0
                } else {
                    globalY + thickness * k / (stitchCount - 1)
                }
                // 首针无上一针，针距记 0；其余针距 = 帖厚 / (针数 - 1)，帖内均布。
                val spacing = if (k == 0) {
                    0.0
                } else {
                    thickness / (stitchCount - 1)
                }
                slots.add(
                    StitchSlot(
                        index = slots.size,
                        quireIndex = quire.quireIndex,
                        alongSpineY = y,
                        spacingCells = spacing,
                    ),
                )
            }
            globalY += thickness
        }
        return slots
    }

    /** 向上取整到偶数：帖数超上限时把每帖页数调成偶数，保证对折成帖口径不破。 */
    private fun evenCeil(value: Int): Int {
        val rounded = if (value <= 0) 1 else value
        return if (rounded % 2 == 0) rounded else rounded + 1
    }
}

/** 折缝侧别：左叶 / 右叶；翻折后右叶镜像覆盖左叶，侧别供接线层解释镜像方向。 */
enum class PageSide {
    /** 折缝靠书口一侧的叶（左叶）；翻折后保持正向，不镜像。 */
    LEFT,

    /** 折缝另一侧的叶（右叶）；翻折后镜像覆盖左叶。 */
    RIGHT,
}

/** 帖间叠压关系：相对首帖是叠在其上还是其下；按右起左行惯例首帖最外。 */
enum class StackRelation {
    /** 叠在首帖之上：首帖自身居右最外，无更外帖。 */
    OVER_FIRST_QUIR,

    /** 叠在首帖之下：后续帖逐帖内收，压在首帖下方。 */
    UNDER_FIRST_QUIR,
}

/**
 * 折缝两侧版面区快照（不可变；供镜像翻折取用，本件不出位图）。
 *
 * @param side 叶侧别；决定翻折后是否走镜像变换。
 * @param xCells 版面区左沿 x（格，相对脊根原点）。
 * @param widthCells 叶宽（格）；两侧叶宽相等，由单页页宽给定。
 * @param mirrored 翻折后此面是否镜像覆盖另一面；右叶为 `true`，左叶为 `false`。
 */
data class FoldPageArea(
    val side: PageSide,
    val xCells: Double,
    val widthCells: Double,
    val mirrored: Boolean,
)

/**
 * 帖内一条折缝快照（不可变）。
 *
 * @param sheetIndex 折缝序号（帖内 0 起始）；对应一张对折纸。
 * @param seamX 折缝横向位置（格，脊根原点）；折痕区以此为中轴居中展开。
 * @param creaseWidthCells 该折缝书脊折痕宽（格）；随书脊宽按比例折算。
 * @param alongSpineY 折缝沿脊纵向位置（格，帖内 0 起始）。
 * @param leftArea 折缝左侧版面区；翻折后保持正向。
 * @param rightArea 折缝右侧版面区；翻折后镜像覆盖左叶。
 */
data class FoldPosition(
    val sheetIndex: Int,
    val seamX: Double,
    val creaseWidthCells: Double,
    val alongSpineY: Double,
    val leftArea: FoldPageArea,
    val rightArea: FoldPageArea,
)

/**
 * 一帖装订几何快照（不可变；上层渲染层逐帖消费，拿不到内核可变状态）。
 *
 * @param quireIndex 帖序（0 起始）；0 = 首帖，即含第一页的最外帖。
 * @param firstPage 帖内首页页序（0 起始，含）。
 * @param lastPage 帖内末页页序（含）；短尾帖 `lastPage - firstPage + 1` 可为奇数。
 * @param pageCount 帖内页数。
 * @param thicknessCells 帖厚（格）；基础厚 + 每页线性折算，决定针距收窄程度。
 * @param creaseWidthCells 书脊折痕宽（格）；帖内各折缝共用同一折痕宽。
 * @param foldPositions 帖内折缝序列；一张对折纸一条折缝，沿帖厚均布。
 * @param layerIndex 叠压层序；0 = 最外（首帖），逐帖向内递增。
 * @param relativeToFirst 相对首帖的叠压关系；首帖为 [StackRelation.OVER_FIRST_QUIR]。
 */
data class QuireLayout(
    val quireIndex: Int,
    val firstPage: Int,
    val lastPage: Int,
    val pageCount: Int,
    val thicknessCells: Double,
    val creaseWidthCells: Double,
    val foldPositions: List<FoldPosition>,
    val layerIndex: Int,
    val relativeToFirst: StackRelation,
)

/**
 * 一枚锁线针位快照（不可变）。
 *
 * @param index 针序（全书 0 起始）；沿脊自天头向地脚递增。
 * @param quireIndex 所锚定的帖序；一针穿透一帖的折缝区。
 * @param alongSpineY 针位沿脊纵向坐标（格，全书脊根原点）。
 * @param spacingCells 与上一针的针距（格）；首针为 0，帖内均布值随帖厚变化。
 */
data class StitchSlot(
    val index: Int,
    val quireIndex: Int,
    val alongSpineY: Double,
    val spacingCells: Double,
)

/**
 * 装订版式封闭四态：装订成功 / 上限调整 / 规格外拒绝 / 数据不足，互斥禁 `null`。
 */
sealed interface StitchBindingOutcome {

    /**
     * 装订成功：折帖与针位落在可达区间，未触帖数上限。
     *
     * @param quires 帖序列（右起左行次序）；[stitches] 为沿脊针位序列。
     */
    data class Bound(
        val quires: List<QuireLayout>,
        val stitches: List<StitchSlot>,
    ) : StitchBindingOutcome

    /**
     * 帖数超上限调整：原切分帖数超出 [StitchBindingLayout.MAX_QUIRES]，已把每帖页数
     * 上调到偶数重切；[quires] 为调整前切分，[quiresAfter] 为调整后切分，[reason] 写明
     * 上限项与调整后帖数，上层不得假装两套切分等价。
     */
    data class Adjusted(
        val quires: List<QuireLayout>,
        val quiresAfter: List<QuireLayout>,
        val reason: String,
    ) : StitchBindingOutcome

    /**
     * 不可受理：每帖页数 ≤ 0 或奇数、针距 ≤ 0、书脊宽 ≤ 0、页宽 ≤ 0、负页数等规格外
     * 输入；[reason] 说明哪一项不合法，core 不猜偶数页、不就近截断。
     */
    data class Unsupported(val reason: String) : StitchBindingOutcome

    /**
     * 数据不足：页数 0、输入含 NaN / ±Infinity 等非有限值，无法参与折帖与针位计算；
     * [reason] 说明缺哪一项，上层应回数据源补值后重算。
     */
    data class InsufficientData(val reason: String) : StitchBindingOutcome
}
