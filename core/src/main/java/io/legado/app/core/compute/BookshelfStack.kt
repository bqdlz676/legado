package io.legado.app.core.compute

import kotlin.math.max

/**
 * 书架书脊排布与虚拟卷数纯规则内核（纯 JVM，零平台依赖，只出几何，不做绘制）。
 *
 * 为什么归 core：把「N 本书按书脊厚度排成一行 / 多行、同书多卷合成一叠、新书按最近打开序
 * 落位、排不下给横向滚动区间或压缩 / 分页」建成给定记录列表后的纯规则判定；不读时钟、
 * 不持有视图状态、不触碰平台 `View`，不 import `android.*` 与 `io.legado.app.ui.*`
 * （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。书架实际绘制（绢帛底纹、
 * 脊签字位、暖金辉光）、拖拽与翻页手势归后置皮肤层 / 接线层，本件只回传只读几何快照。
 *
 * 〔与 W68 / W66 的分工口径〕
 * - W68 [BookPlateLayout]（书封题签）：管**单本封面**表面题签框、脊签字距、作者 / 卷次
 *   小字行位与印章预留，是一本书封面上的版式决策；本件管**书架层多本排布**——哪本书落在哪
 *   一叠、叠内偏移、换行与行宽预算，不推演单本封面内部签框。两件可由接线层各自挂载，
 *   互不持有对方状态。
 * - W66 [ChapterAnchorIndex]（章节锚点）：管**目录侧**章节标题 → 卷次 → 稳定锚的检索索引
 *   与跨版本对齐；本件只消费上层已摘平的 [ShelfBook] / [ShelfVolume] 列表，不解析目录、
 *   不生成章节锚键。
 *
 * 〔口径冻结〕
 * - 单位：栅格格，1 字身 = 1 格；原点为书架左沿，x 向右，0 起始；行自上而下，叠内自下
 *   而上（末卷为最上露脊卷）。决策数据不可变；同输入两次调用结果一致（确定性）。
 * - 残缺 / 非法输入一律落封闭 sealed 分支：[BookshelfStackResult.Stacked] /
 *   [BookshelfStackResult.Compressed] / [BookshelfStackResult.Paged] /
 *   [BookshelfStackResult.InsufficientData]，四态互斥，禁 `null` 兜底、禁静默丢书、
 *   禁猜默认归属。阈值 / 系数集中在本对象常量区，函数体内不散落魔法数。
 */
object BookshelfStack {

    // ---- 常量区：厚度系数与排布阈值集中一处，调参只动本区 ----

    /** 单卷无字薄本基础脊厚（格）：页数为 0 时仍留一条可见脊边，不塌成一条线。 */
    const val BASE_SPINE_CELLS: Float = 1.0f

    /** 每页折算脊厚（格 / 页）：页数累积成厚度的线性系数；页数多则厚，但受 [MAX_SPINE_CELLS] 封顶。 */
    const val PER_PAGE_CELLS: Float = 0.004f

    /** 字号基准（档位 1f）：估厚时以此字号为参照；字号越大，单页在脊宽方向占得越宽。 */
    const val BASE_FONT_SIZE: Float = 16f

    /** 字号放大对脊厚的折算系数：字号超基准部分按此系数加厚度，避免大字号本脊身过窄。 */
    const val FONT_BOOST_RATIO: Float = 0.3f

    /** 脊厚下限（格）：低于此值视为非法脊厚，走 [BookshelfInsufficientReason.SPINE_NON_POSITIVE] 拒绝分支。 */
    const val MIN_SPINE_CELLS: Float = 0.4f

    /** 单卷脊厚上限（格）：大部头封顶，防止一行被一本挤爆；超限按上限夹取，不按真实厚度排。 */
    const val MAX_SPINE_CELLS: Float = 6.0f

    /** 多卷合叠时相邻卷叠偏移（格）：每卷相对下一卷露出的脊边；叠内偏移逐卷递增。 */
    const val STACK_OFFSET_CELLS: Float = 0.35f

    /** 相邻两叠之间的间隙（格）：书与书之间的横向气口。 */
    const val BOOK_GAP_CELLS: Float = 0.3f

    /** 压缩档位下限：均匀压厚比例低于此值再压影响可读，规则内不再压，转 [BookshelfStackResult.Paged]。 */
    const val MIN_COMPRESS_RATIO: Float = 0.55f

    /**
     * 估单卷脊厚（格）：页数线性累加 × 字号档位加成，夹取在 [MIN_SPINE_CELLS, MAX_SPINE_CELLS]。
     *
     * @param pageCount 卷内页数；负值属输入非法（由 `arrange` 前置闸拒绝），本函数不判负。
     * @param fontSize 当前阅读字号；按 [BASE_FONT_SIZE] 折算档位。
     * @param explicitCells 上层已知脊厚（格）；非 `null` 时直接采用，不走页数估算。
     * @return 夹取后的脊厚；显式给定值 ≤ 0 时由前置闸拒绝，本函数不做静默兜底。
     */
    fun spineThicknessCells(pageCount: Int, fontSize: Float, explicitCells: Float? = null): Float {
        if (explicitCells != null) return explicitCells
        val fontRatio = fontSize / BASE_FONT_SIZE
        val boost = 1f + FONT_BOOST_RATIO * (fontRatio - 1f)
        val raw = (BASE_SPINE_CELLS + pageCount * PER_PAGE_CELLS) * boost
        return raw.coerceIn(MIN_SPINE_CELLS, MAX_SPINE_CELLS)
    }

    /**
     * 书架排布入口：校验 → 归一排序 → 合叠算宽 → 行内累加换行 → 溢出收口四态。
     *
     * 纯函数：不读时钟、不抛运行时异常、不就地改动入参列表；同输入两次调用结果一致。
     *
     * @param books 书架书目；空表落 [BookshelfStackResult.InsufficientData]。
     * @param rowWidthCells 单行可用宽（格）；≤ 0 走行宽非法分支。
     * @param fontSize 当前阅读字号；≤ 0 走字号非法分支，厚度档位以此折算。
     */
    fun arrange(
        books: List<ShelfBook>,
        rowWidthCells: Float,
        fontSize: Float,
    ): BookshelfStackResult {
        // ① 书数闸：空书架无书可排，不产出空行兜底。
        if (books.isEmpty()) {
            return BookshelfStackResult.InsufficientData(
                BookshelfInsufficientReason.BOOKSHELF_EMPTY,
                "书架为空：无书目可排布，须上层回传至少一本书",
            )
        }
        // ② 行宽闸：行宽 ≤ 0 无合法横向预算，显式数据不足，不按 0 宽兜底。
        if (rowWidthCells <= 0f) {
            return BookshelfStackResult.InsufficientData(
                BookshelfInsufficientReason.ROW_WIDTH_NON_POSITIVE,
                "行宽非法：${rowWidthCells} 格（须 > 0）",
            )
        }
        // ③ 字号闸：字号 ≤ 0 无法折算厚度档位，拒绝进入几何推演。
        if (fontSize <= 0f) {
            return BookshelfStackResult.InsufficientData(
                BookshelfInsufficientReason.FONT_SIZE_NON_POSITIVE,
                "字号非法：${fontSize}（须 > 0）",
            )
        }

        // ④ 逐本前置闸：卷数 ≤ 0、页数负、显式 / 估算脊厚 ≤ 0 均显式拒绝，不静默丢本。
        val prepared = ArrayList<PreparedBook>(books.size)
        books.forEachIndexed { index, book ->
            if (book.volumes.isEmpty()) {
                return BookshelfStackResult.InsufficientData(
                    BookshelfInsufficientReason.VOLUME_COUNT_NON_POSITIVE,
                    "第 $index 本「${book.title}」卷数为 0：至少须有一卷，须上层回传有效卷次",
                )
            }
            val thickness = ArrayList<Float>(book.volumes.size)
            book.volumes.forEachIndexed { vIndex, volume ->
                if (volume.pageCount < 0) {
                    return BookshelfStackResult.InsufficientData(
                        BookshelfInsufficientReason.PAGE_COUNT_NEGATIVE,
                        "第 $index 本「${book.title}」第 $vIndex 卷页数为负：${volume.pageCount}（须 ≥ 0）",
                    )
                }
                val spine = spineThicknessCells(volume.pageCount, fontSize, volume.explicitThicknessCells)
                if (spine <= 0f) {
                    return BookshelfStackResult.InsufficientData(
                        BookshelfInsufficientReason.SPINE_NON_POSITIVE,
                        "第 $index 本「${book.title}」第 $vIndex 卷脊厚非法：${spine} 格（须 > 0）",
                    )
                }
                thickness.add(spine)
            }
            prepared.add(PreparedBook(book = book, thickness = thickness, stackWidth = stackWidth(thickness)))
        }

        // ⑤ 归一：最近打开序在前（openedAt 大在前），同刻按 bookId 字典序兜底，保证确定性。
        val ordered = prepared.sortedWith(
            compareByDescending<PreparedBook> { it.book.openedAt }.thenBy { it.book.bookId },
        )

        // ⑥ 自然排布：行内按厚度累加，行宽不足换行；末行不居中，首槽贴左沿。
        val naturalRows = pack(ordered, rowWidthCells, scale = 1f)
        val maxUsed = naturalRows.maxOf { it.usedWidthCells }

        // ⑦ 无行越界：正常安放，附带横向滚动区间。区间按整架连续内容总宽算：
        // 多行换行只决定行内落位，整架书脊总宽超出可视行宽时仍须给出横滑预算。
        val totalContent = (ordered.sumOf { it.stackWidth.toDouble() } +
            BOOK_GAP_CELLS * (ordered.size - 1)).toFloat()
        if (maxUsed <= rowWidthCells) {
            val overflow = ShelfOverflow(
                viewportWidthCells = rowWidthCells,
                contentWidthCells = maxOf(totalContent, maxUsed),
                scrollWidthCells = max(0f, totalContent - rowWidthCells),
            )
            return BookshelfStackResult.Stacked(rows = naturalRows, overflow = overflow)
        }

        // ⑧ 有行越界：先算均匀压缩档位；档位 ≥ 下限 → 压缩后排布。
        val ratio = rowWidthCells / maxUsed
        if (ratio >= MIN_COMPRESS_RATIO) {
            val compressedRows = pack(ordered, rowWidthCells, scale = ratio)
            return BookshelfStackResult.Compressed(
                rows = compressedRows,
                ratio = ratio,
                reason = CompressReason.WIDTH_OVERFLOW_COMPRESSED,
            )
        }

        // ⑨ 档位低于下限：不再压厚，转分页；首页行序列回传，余页由上层按分页口径接续。
        val pages = splitPages(ordered, rowWidthCells)
        val firstPage = pages.firstOrNull() ?: emptyList()
        return BookshelfStackResult.Paged(
            rows = firstPage,
            page = 0,
            reason = PagedReason.BELOW_FLOOR_PAGED,
        )
    }

    /**
     * 新书插入：在既有书目列表的指定位置落一本新书；位置越界 / 新书包卷次非法走显式拒绝分支。
     *
     * 说明：本函数只做位置校验与清单合并，不重排既有顺序；最近打开序由 [arrange] 在排布时
     * 归一，避免插入动作与排序口径互相覆盖。
     *
     * @param books 既有书目列表。
     * @param newBook 待插入新书。
     * @param position 插入位置（0 起始）；合法区间 `0..books.size`，越界走拒绝分支。
     */
    fun insertBook(books: List<ShelfBook>, newBook: ShelfBook, position: Int): ShelfInsertion {
        if (position < 0 || position > books.size) {
            return ShelfInsertion.Rejected(
                BookshelfInsufficientReason.INSERT_POSITION_OUT_OF_RANGE,
                "插入位置 $position 越界：合法区间 0..${books.size}（既有 ${books.size} 本）",
            )
        }
        if (newBook.volumes.isEmpty()) {
            return ShelfInsertion.Rejected(
                BookshelfInsufficientReason.VOLUME_COUNT_NON_POSITIVE,
                "新书「${newBook.title}」卷数为 0：至少须有一卷",
            )
        }
        val merged = books.toMutableList()
        merged.add(position, newBook)
        return ShelfInsertion.Inserted(books = merged)
    }

    // ---- 内部实现 ----

    /** 叠宽：最上一卷露脊厚 + 其余卷各退一个叠偏移；卷间偏移逐卷递增。 */
    private fun stackWidth(thickness: List<Float>): Float {
        val top = thickness.last()
        val offsets = (thickness.size - 1) * STACK_OFFSET_CELLS
        return top + offsets
    }

    /**
     * 行内累加排布：当前行容不下下一叠则换行；空行首槽 x = 0（末行同样左对齐，不居中）。
     * @param scale 压缩档位：1f = 自然厚；<1f 时脊厚 / 偏移 / 间隙 / 落位 x 同比例缩放。
     */
    private fun pack(prepared: List<PreparedBook>, rowWidthCells: Float, scale: Float): List<ShelfRow> {
        val rows = ArrayList<ShelfRow>()
        var currentSlots = ArrayList<ShelfSlot>()
        var cursor = 0f
        var order = 0

        fun closeRow() {
            if (currentSlots.isNotEmpty()) {
                rows.add(ShelfRow(index = rows.size, slots = currentSlots, usedWidthCells = cursor))
                currentSlots = ArrayList()
                cursor = 0f
            }
        }

        prepared.forEach { entry ->
            val width = entry.stackWidth * scale
            // 行宽不足换行：当前行已有书且再加本叠会越界 → 收口当前行，另起一行。
            if (currentSlots.isNotEmpty()) {
                val preGap = BOOK_GAP_CELLS * scale
                if (cursor + preGap + width > rowWidthCells) closeRow()
            }
            // 换行后行已清空：首槽间隙归零，避免上一行残留间隙把首槽 x 推离零沿。
            val gap = if (currentSlots.isEmpty()) 0f else BOOK_GAP_CELLS * scale
            val slot = buildSlot(entry, xCells = cursor + gap, scale = scale, orderIndex = order)
            currentSlots.add(slot)
            cursor += gap + width
            order += 1
        }
        closeRow()
        return rows
    }

    /** 组一叠槽位快照：自下而上逐卷落偏移，末卷为最上露脊卷。 */
    private fun buildSlot(entry: PreparedBook, xCells: Float, scale: Float, orderIndex: Int): ShelfSlot {
        val volumeSlots = entry.thickness.mapIndexed { vIndex, spine ->
            ShelfVolumeSlot(
                volumeId = entry.book.volumes[vIndex].volumeId,
                volumeIndex = vIndex,
                offsetCells = vIndex * STACK_OFFSET_CELLS * scale,
                spineThicknessCells = spine * scale,
            )
        }
        return ShelfSlot(
            bookId = entry.book.bookId,
            title = entry.book.title,
            orderIndex = orderIndex,
            xCells = xCells,
            stackWidthCells = entry.stackWidth * scale,
            spineThicknessCells = volumeSlots.last().spineThicknessCells,
            volumes = volumeSlots,
        )
    }

    /**
     * 分页切分：自然厚下仍有单叠宽过行宽（压缩到下限也排不下），按页切分；
     * 每页内照常换行，宽过行宽的单叠独占一页。返回页序列（每页是行序列），空页剔除。
     */
    private fun splitPages(prepared: List<PreparedBook>, rowWidthCells: Float): List<List<ShelfRow>> {
        val pages = ArrayList<List<ShelfRow>>()
        var pageRows = ArrayList<ShelfRow>()
        var rowSlots = ArrayList<ShelfSlot>()
        var cursor = 0f
        var order = 0

        fun closeRow() {
            if (rowSlots.isNotEmpty()) {
                pageRows.add(ShelfRow(index = pageRows.size, slots = rowSlots, usedWidthCells = cursor))
                rowSlots = ArrayList()
                cursor = 0f
            }
        }

        fun closePage() {
            closeRow()
            if (pageRows.isNotEmpty()) {
                pages.add(pageRows)
                pageRows = ArrayList()
            }
        }

        prepared.forEach { entry ->
            val width = entry.stackWidth
            // 单叠宽过行宽：先收口当前页，再让本叠独占一页单行。
            if (width > rowWidthCells) {
                closePage()
                val solo = listOf(buildSlot(entry, xCells = 0f, scale = 1f, orderIndex = order))
                pages.add(listOf(ShelfRow(index = 0, slots = solo, usedWidthCells = width)))
                order += 1
                return@forEach
            }
            val gap = if (rowSlots.isEmpty()) 0f else BOOK_GAP_CELLS
            if (rowSlots.isNotEmpty() && cursor + gap + width > rowWidthCells) {
                closeRow()
            }
            rowSlots.add(buildSlot(entry, xCells = cursor + gap, scale = 1f, orderIndex = order))
            cursor += gap + width
            order += 1
        }
        closePage()
        return pages
    }

    /** 排布中间产物：原书目 + 逐卷脊厚 + 叠宽；不可变，供打包 / 分页复用。 */
    private data class PreparedBook(
        val book: ShelfBook,
        val thickness: List<Float>,
        val stackWidth: Float,
    )
}

/**
 * 单卷输入（不可变纯数据；排布函数只读它，不就地改字段）。
 *
 * @param volumeId 卷次标识；同书内唯一即可，不参与几何。
 * @param pageCount 卷内页数（须 ≥ 0）；负值走 [BookshelfInsufficientReason.PAGE_COUNT_NEGATIVE]。
 * @param explicitThicknessCells 上层已知脊厚（格）；`null` 表示按页数 + 字号估算。
 *   显式值 ≤ 0 走 [BookshelfInsufficientReason.SPINE_NON_POSITIVE] 拒绝分支。
 */
data class ShelfVolume(
    val volumeId: String,
    val pageCount: Int,
    val explicitThicknessCells: Float? = null,
)

/**
 * 一本书（可能分多卷）：书架上的一个书脊条目组。
 *
 * @param bookId 书目身份键；同架内唯一，确定性兜底排序按它字典序。
 * @param title 书名；仅随快照回传展示，不参与几何推演。
 * @param openedAt 最近打开时间戳（大 = 最近打开）；排布归一为最近打开序在前。
 * @param volumes 卷次列表；空表走 [BookshelfInsufficientReason.VOLUME_COUNT_NON_POSITIVE]。
 */
data class ShelfBook(
    val bookId: String,
    val title: String,
    val openedAt: Long,
    val volumes: List<ShelfVolume>,
)

/** 叠内单卷落位快照（不可变）。 @param volumeIndex 卷序：0 = 最下卷，末卷 = 最上露脊卷。 */
data class ShelfVolumeSlot(
    val volumeId: String,
    val volumeIndex: Int,
    val offsetCells: Float,
    val spineThicknessCells: Float,
)

/**
 * 书架一叠槽位快照（不可变；上层渲染层逐槽消费，拿不到内核可变状态）。
 *
 * @param xCells 叠首（最下卷）左沿 x（格）。
 * @param stackWidthCells 叠占宽（格）：露脊厚 + 叠内偏移累计。
 * @param spineThicknessCells 最上一卷露脊厚（格）。
 * @param volumes 叠内卷次序列，自下而上；[ShelfVolumeSlot.offsetCells] 逐卷递增。
 */
data class ShelfSlot(
    val bookId: String,
    val title: String,
    val orderIndex: Int,
    val xCells: Float,
    val stackWidthCells: Float,
    val spineThicknessCells: Float,
    val volumes: List<ShelfVolumeSlot>,
)

/** 书架一行快照（不可变）。 @param usedWidthCells 本行实际占用宽（格，含书间间隙）。 */
data class ShelfRow(
    val index: Int,
    val slots: List<ShelfSlot>,
    val usedWidthCells: Float,
)

/**
 * 横向滚动区间快照（不可变）。
 *
 * @param viewportWidthCells 可视行宽（格）。
 * @param contentWidthCells 内容总宽（格，取最宽行）。
 * @param scrollWidthCells 可滚宽（格）：`max(0, content - viewport)`；为 0 表示无需横滑。
 */
data class ShelfOverflow(
    val viewportWidthCells: Float,
    val contentWidthCells: Float,
    val scrollWidthCells: Float,
)

/**
 * 书架排布封闭四态：正常安放 / 压缩安放 / 分页安放 / 数据不足，互斥禁 `null`。
 */
sealed class BookshelfStackResult {

    /** 正常安放：各行自然厚均容入行宽；[overflow] 给出横向滚动区间（无需横滑时可滚宽为 0）。 */
    data class Stacked(val rows: List<ShelfRow>, val overflow: ShelfOverflow) : BookshelfStackResult()

    /** 压缩安放：行越界后均匀压厚到 [ratio]（<1f）后排入；[reason] 写明压缩策略。 */
    data class Compressed(
        val rows: List<ShelfRow>,
        val ratio: Float,
        val reason: CompressReason,
    ) : BookshelfStackResult()

    /** 分页安放：压缩档位低于下限不再压，按页切分；[page] 为当前页号（0 起始），[reason] 写明分页原因。 */
    data class Paged(val rows: List<ShelfRow>, val page: Int, val reason: PagedReason) :
        BookshelfStackResult()

    /** 数据不足 / 输入非法：空架、行宽 / 字号 / 脊厚非法、卷数为 0、页数负等；[detail] 非空说明回补要求。 */
    data class InsufficientData(val reason: BookshelfInsufficientReason, val detail: String) : BookshelfStackResult()
}

/** 压缩原因枚举；当前仅一条策略，预留档位便于上层区分压缩来源。 */
enum class CompressReason {
    /** 行越界后按统一比例压厚，档位仍在可读下限之上。 */ WIDTH_OVERFLOW_COMPRESSED,
}

/** 分页原因枚举；每条对应一条独立推演分支。 */
enum class PagedReason {
    /** 均匀压缩比例低于 [BookshelfStack.MIN_COMPRESS_RATIO]，再压影响可读，转分页。 */
    BELOW_FLOOR_PAGED,
}

/** 数据不足 / 拒入原因枚举；与压缩 / 分页区分：输入合法但信息量 / 尺度撑不起排布。 */
enum class BookshelfInsufficientReason {
    /** 书目列表为空，无书可排。 */ BOOKSHELF_EMPTY,

    /** 行宽 ≤ 0，无合法横向预算。 */ ROW_WIDTH_NON_POSITIVE,

    /** 字号 ≤ 0，无法折算厚度档位。 */ FONT_SIZE_NON_POSITIVE,

    /** 卷数为 0 / 空卷表。 */ VOLUME_COUNT_NON_POSITIVE,

    /** 脊厚 ≤ 0（显式给定或估算夹取后仍非正）。 */ SPINE_NON_POSITIVE,

    /** 卷内页数为负。 */ PAGE_COUNT_NEGATIVE,

    /** 插入位置越界（合法区间 0..既有本数）。 */ INSERT_POSITION_OUT_OF_RANGE,
}

/** 新书插入结果：已合并 / 显式拒绝；拒绝态携带原因与回补要求，禁静默落到位置 0。 */
sealed class ShelfInsertion {

    /** 合并完成：[books] 为插入后的完整清单，顺序即插入位置序。 */
    data class Inserted(val books: List<ShelfBook>) : ShelfInsertion()

    /** 拒绝：位置越界或新书包卷次非法；[detail] 非空说明回补要求。 */
    data class Rejected(val reason: BookshelfInsufficientReason, val detail: String) : ShelfInsertion()
}
