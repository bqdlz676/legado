package io.legado.app.core.session

/**
 * 阅读会话快照：把「正在读哪本 / 哪章 / 字符偏移 / 翻页方向 / 排版参数 / 朗读进度」压成
 * 一段可版本化迁移的纯文本快照，再从快照恢复成会话状态（纯 JVM 内核，零平台依赖）。
 *
 * 〔本件定位〕
 * - 只做快照编解码与版本迁移：给定一个已摘平的 [SessionState]，压成固定字段顺序、显式版本号
 *   的文本串；给定一段文本串，按版本表对位解码、迁移缺字段、出封闭恢复结论。本件不存盘、
 *   不读时钟、不持有运行时状态，持久化落库与同步协议归接线层。
 * - 纯函数确定性：同输入两次编码逐字符相等、两次解码结论相等；不抛运行时异常，非法输入一律
 *   收口到 sealed 拒绝态，禁 `null` 兜底、禁静默降级、禁猜默认位置。
 * - 纯度：本件零 `android.*` / `androidx.*` / `io.legado.app.ui.*` import（纯度闸
 *   `data_scripts/check-core-purity.py` 机械判红），可被纯 JVM 单测直接覆盖。
 *
 * 〔格式口径·冻结〕
 * - 版本号写在首字段；v1 无朗读进度字段，v2 起带朗读进度。版本→字段数对照表集中在本件常量区，
 *   分支内不散落魔法数。
 * - 字段固定顺序；空字段以空串占位而不是省略，保证切分不歧义。
 * - 分隔符与转义规则集中定义：值内分隔符、转义引导符本身必须转义；非法转义序列落「转义非法」态。
 * - 迁移只补缺失字段的默认值并留痕，不改写既有字段；未知版本（v3+）整串拒收，不猜字段。
 *
 * 〔与相邻域分工〕
 * - `core/compute/ReadingProgressMemo`：隐式进度回忆与跨版式重定位，回答「版式变了同一处文字
 *   钉回哪」；本件只负责会话状态的序列化 / 反序列化与旧档迁移，不做重定位决策。
 * - 章目录是否存在、章长几何，由恢复阶段按调用方传入的章长表校验；本件不反查目录树。
 */
object ReadingSessionSnapshot {

    /** 当前快照格式版本号：显式写入快照首字段，编解码双方按版本表对位。 */
    const val CURRENT_VERSION: Int = 2

    /** 历史版本号 v1：无朗读进度字段，恢复时补默认 [DEFAULT_SPEECH_PROGRESS] 并标「v1 迁移」。 */
    const val V1_VERSION: Int = 1

    /** 快照字段分隔符：固定竖线；值内出现该字符必须转义，切分才不歧义。 */
    const val FIELD_SEPARATOR: String = "|"

    /** 转义引导符：反斜杠；只允许转义分隔符与自身，其余尾随序列判「转义非法」。 */
    const val ESCAPE_CHAR: Char = '\\'

    /** v1 快照字段数（不含朗读进度）；版本→字段数对照表集中在此，分支内不散落。 */
    const val V1_FIELD_COUNT: Int = 9

    /** v2 快照字段数（含朗读进度）。 */
    const val V2_FIELD_COUNT: Int = 10

    /** 朗读进度迁移默认值：v1 快照无此字段，迁移时按 0（未朗读）落位并留痕。 */
    const val DEFAULT_SPEECH_PROGRESS: Long = 0L

    /** 目录为空时「最近有效章」回退哨兵：-1 表示书内无任何章可落，禁拿 0 假装首章存在。 */
    const val NO_VALID_CHAPTER: Int = -1

    /** 翻页方向：记录保存会话时最后一次翻页朝哪走，供恢复时决定续读落点的微调方向。 */
    enum class PageDirection {
        /** 向后翻（读下一页 / 下一段）。 */
        Forward,

        /** 向前翻（回上一页 / 上一段）。 */
        Backward,

        /** 方向不明（会话刚建、未发生翻页）；编解码按 Unknown 原样往返。 */
        Unknown,
    }

    /** 页面朝向：竖排 / 横排；属排版参数指纹的一档，随快照一并带回。 */
    enum class PageOrientation {
        /** 竖排（从上到下）。 */
        Vertical,

        /** 横排（从左到右）。 */
        Horizontal,
    }

    /**
     * 排版参数快照：保存会话时的版式档位；与分章 / 分页拓扑相关，随快照一并带回。
     *
     * @param fontSize 字号（口径由接线层归一）；NaN 在解码时拒绝
     * @param orientation 页面朝向，见 [PageOrientation]
     * @param lineSpacing 行距系数；NaN 在解码时拒绝，负数无合法版式含义
     * @param paginationTier 分页档序号；负数在解码时拒绝
     */
    data class LayoutParams(
        val fontSize: Float,
        val orientation: PageOrientation,
        val lineSpacing: Float,
        val paginationTier: Int,
    )

    /**
     * 阅读会话状态（不可变纯数据）：快照编码的输入与恢复的输出都是它。
     *
     * @param bookId 书籍稳定标识；空白属缺书标识，解码拒绝
     * @param chapterIndex 章序号（0 起始）；是否在书内由恢复阶段对章长表校验
     * @param chapterOffset 章内字符偏移；越界由恢复阶段钳位并留痕
     * @param direction 最后一次翻页方向，见 [PageDirection]
     * @param layout 排版参数，见 [LayoutParams]
     * @param speechProgress 朗读进度（朗读位置，口径由接线层归一）；v1 迁移补 [DEFAULT_SPEECH_PROGRESS]
     */
    data class SessionState(
        val bookId: String,
        val chapterIndex: Int,
        val chapterOffset: Int,
        val direction: PageDirection,
        val layout: LayoutParams,
        val speechProgress: Long,
    )

    /** 快照来源标记：v2 原样解码 / v1 迁移补默认；恢复回显据此提示「旧档已迁移」。 */
    sealed interface SnapshotOrigin {

        /** v2 快照原样解码，字段齐全，无补默认。 */
        data object CurrentV2 : SnapshotOrigin

        /**
         * v1 快照迁移而来：朗读进度字段缺失，补 [DEFAULT_SPEECH_PROGRESS]。
         *
         * @param note 迁移留痕短句（中文，可回源展示给用户）
         */
        data class MigratedFromV1(val note: String) : SnapshotOrigin
    }

    /**
     * 解码封闭结果：成功解码（含来源标记）/ 六类拒绝态，互斥禁 `null`、禁静默降级。
     */
    sealed interface DecodeOutcome {

        /**
         * 解码成功：[state] 已按版本表对位，[origin] 标明是否经 v1 迁移。
         *
         * @param state 解码出的会话状态
         * @param origin 快照来源（v2 原样 / v1 迁移）
         */
        data class Decoded(val state: SessionState, val origin: SnapshotOrigin) : DecodeOutcome

        /** 空快照：入参字符串为空 / 纯空白，无字段可切。 */
        data class EmptySnapshot(val reason: String) : DecodeOutcome

        /**
         * 字段数不符：版本对应字段数与实际切出条数不一致。
         *
         * @param expected 该版本期望字段数
         * @param actual 实际切出字段数
         * @param reason 不符原因短句
         */
        data class FieldCountMismatch(val expected: Int, val actual: Int, val reason: String) : DecodeOutcome

        /** 转义非法：反斜杠尾随分隔符 / 自身以外字符，或字段 / 快照末尾残留反斜杠。 */
        data class EscapingInvalid(val reason: String) : DecodeOutcome

        /** 缺书标识：书 id 字段为空 / 纯空白，会话无法归属到书。 */
        data class MissingBookId(val reason: String) : DecodeOutcome

        /** 版本过新：快照版本号高于本内核可接受的最高版本（v3+），拒收不猜字段。 */
        data class VersionTooNew(val version: Int, val reason: String) : DecodeOutcome

        /** 其余解码非法：版本号非整数、数值解析失败、枚举方向 / 朝向未知、NaN 等；原因见 [reason]。 */
        data class DecodeError(val reason: String) : DecodeOutcome
    }

    /**
     * 恢复封闭结果：落点确定（含钳位留痕）/ 章不存在；互斥禁 `null`、禁猜默认位置。
     */
    sealed interface RestoreOutcome {

        /**
         * 落点确定：[state] 中偏移 / 朗读进度已按当前章长钳位；[notes] 逐条记录钳位与迁移留痕。
         *
         * @param state 恢复后的会话状态（越界值已钳位）
         * @param notes 钳位 / 迁移留痕短句列表；无调整时为空表
         */
        data class Restored(val state: SessionState, val notes: List<String>) : RestoreOutcome

        /**
         * 章不存在：章序号不在当前书目录内。
         *
         * @param chapterIndex 快照里的原章序号
         * @param nearestValidChapter 最近有效章序号；目录为空时为 [NO_VALID_CHAPTER]
         * @param reason 不存在原因短句（含目录章数）
         */
        data class ChapterNotFound(
            val chapterIndex: Int,
            val nearestValidChapter: Int,
            val reason: String,
        ) : RestoreOutcome
    }

    /**
     * 编码入口：把会话状态压成 v2 纯文本快照；字段固定顺序、空字段以空串占位、值内分隔符转义。
     * 纯函数：同输入两次编码结果逐字符相等；不读时钟、不就地改动入参。
     *
     * @param state 待编码的会话状态
     * @return v2 快照文本串
     */
    fun encode(state: SessionState): String {
        val tokens = listOf(
            CURRENT_VERSION.toString(),
            state.bookId,
            state.chapterIndex.toString(),
            state.chapterOffset.toString(),
            state.direction.name,
            state.layout.fontSize.toString(),
            state.layout.orientation.name,
            state.layout.lineSpacing.toString(),
            state.layout.paginationTier.toString(),
            state.speechProgress.toString(),
        )
        return tokens.joinToString(FIELD_SEPARATOR) { escapeValue(it) }
    }

    /**
     * 解码入口：按版本表对位切分、转义还原、字段校验与迁移，出封闭结果。
     * 纯函数：同输入两次解码结论一致；不抛运行时异常，非法输入落对应 sealed 拒绝态。
     *
     * @param raw 快照文本串；空 / 纯空白落 [DecodeOutcome.EmptySnapshot]
     */
    fun decode(raw: String): DecodeOutcome {
        if (raw.isBlank()) {
            return DecodeOutcome.EmptySnapshot("快照字符串为空 / 纯空白，无字段可解码")
        }

        val split = splitTokens(raw)
        val parts = when (split) {
            is SplitResult.Invalid -> return DecodeOutcome.EscapingInvalid(split.reason)
            is SplitResult.Ok -> split.parts
        }
        val parts = (split as SplitResult.Ok).parts
        if (parts.isEmpty()) {
            return DecodeOutcome.EmptySnapshot("快照切分后无字段")
        }

        val versionText = unescapeToken(parts[0])
        if (versionText.invalid != null) {
            return DecodeOutcome.EscapingInvalid(versionText.invalid)
        }
        val version = versionText.value.trim().toIntOrNull()
            ?: return DecodeOutcome.DecodeError("版本号「${versionText.value}」非整数，无法对位版本表")

        if (version > CURRENT_VERSION) {
            return DecodeOutcome.VersionTooNew(
                version = version,
                reason = "快照版本 v$version 过新，本内核仅接受 v$V1_VERSION / v$CURRENT_VERSION，拒收不猜字段",
            )
        }
        if (version < V1_VERSION) {
            return DecodeOutcome.DecodeError("版本号 v$version 低于已知历史版本 v$V1_VERSION，无对应迁移口径")
        }

        val expected = when (version) {
            V1_VERSION -> V1_FIELD_COUNT
            CURRENT_VERSION -> V2_FIELD_COUNT
            else -> return DecodeOutcome.VersionTooNew(
                version = version,
                reason = "快照版本 v$version 超出本内核已知版本表，拒收",
            )
        }
        if (parts.size != expected) {
            return DecodeOutcome.FieldCountMismatch(
                expected = expected,
                actual = parts.size,
                reason = "v$version 快照期望 $expected 个字段，实际切出 ${parts.size} 个",
            )
        }

        val unescaped = ArrayList<String>(parts.size)
        for (part in parts) {
            val token = unescapeToken(part)
            if (token.invalid != null) {
                return DecodeOutcome.EscapingInvalid(token.invalid)
            }
            unescaped.add(token.value)
        }

        val bookId = unescaped[1]
        if (bookId.isBlank()) {
            return DecodeOutcome.MissingBookId("书 id 为空 / 纯空白，会话无法归属到书籍")
        }

        val chapterIndex = parseIntField(unescaped[2])
            ?: return DecodeOutcome.DecodeError("章序号「${unescaped[2]}」非整数")
        val chapterOffset = parseIntField(unescaped[3])
            ?: return DecodeOutcome.DecodeError("字符偏移「${unescaped[3]}」非整数")

        val direction = runCatching { PageDirection.valueOf(unescaped[4]) }.getOrNull()
            ?: return DecodeOutcome.DecodeError("翻页方向「${unescaped[4]}」未知，不在 ${PageDirection.entries.joinToString("/")}")

        val fontSize = unescaped[5].toFloatOrNull()
            ?: return DecodeOutcome.DecodeError("字号「${unescaped[5]}」非数值")
        if (fontSize.isNaN()) {
            return DecodeOutcome.DecodeError("字号为 NaN，无可夹取方向")
        }

        val orientation = runCatching { PageOrientation.valueOf(unescaped[6]) }.getOrNull()
            ?: return DecodeOutcome.DecodeError("页面朝向「${unescaped[6]}」未知，不在 ${PageOrientation.entries.joinToString("/")}")

        val lineSpacing = unescaped[7].toFloatOrNull()
            ?: return DecodeOutcome.DecodeError("行距「${unescaped[7]}」非数值")
        if (lineSpacing.isNaN() || lineSpacing < 0f) {
            return DecodeOutcome.DecodeError("行距为 NaN 或负数（${unescaped[7]}），无合法版式含义")
        }

        val paginationTier = parseIntField(unescaped[8])
            ?: return DecodeOutcome.DecodeError("分页档「${unescaped[8]}」非整数")
        if (paginationTier < 0) {
            return DecodeOutcome.DecodeError("分页档 $paginationTier 为负，无合法版式含义")
        }

        val origin: SnapshotOrigin
        val speechProgress: Long
        if (version == V1_VERSION) {
            speechProgress = DEFAULT_SPEECH_PROGRESS
            origin = SnapshotOrigin.MigratedFromV1("v1 快照迁移：无朗读进度字段，补默认 $DEFAULT_SPEECH_PROGRESS")
        } else {
            speechProgress = unescaped[9].toLongOrNull()
                ?: return DecodeOutcome.DecodeError("朗读进度「${unescaped[9]}」非整数")
            origin = SnapshotOrigin.CurrentV2
        }

        val state = SessionState(
            bookId = bookId,
            chapterIndex = chapterIndex,
            chapterOffset = chapterOffset,
            direction = direction,
            layout = LayoutParams(
                fontSize = fontSize,
                orientation = orientation,
                lineSpacing = lineSpacing,
                paginationTier = paginationTier,
            ),
            speechProgress = speechProgress,
        )
        return DecodeOutcome.Decoded(state = state, origin = origin)
    }

    /**
     * 恢复入口：把解码出的会话状态对当前章长表落位——章序号在书内则钳位偏移并留痕，章序号
     * 不在书内则出「章不存在」态并给最近有效章。纯函数：不就地改动入参，同输入两次结论一致。
     *
     * @param state 解码出的会话状态
     * @param chapterLengths 当前书各章字符长度表（序号 0 起始，非负）；空表表示目录为空
     */
    fun restore(state: SessionState, chapterLengths: List<Int>): RestoreOutcome {
        val chapterCount = chapterLengths.size
        if (state.chapterIndex < 0 || state.chapterIndex >= chapterCount) {
            val nearest = if (chapterCount == 0) {
                NO_VALID_CHAPTER
            } else {
                state.chapterIndex.coerceIn(0, chapterCount - 1)
            }
            return RestoreOutcome.ChapterNotFound(
                chapterIndex = state.chapterIndex,
                nearestValidChapter = nearest,
                reason = "章序号 ${state.chapterIndex} 不在本书目录（共 $chapterCount 章）",
            )
        }

        val notes = mutableListOf<String>()
        val chapterLength = chapterLengths[state.chapterIndex].coerceAtLeast(0)

        var offset = state.chapterOffset
        when {
            offset < 0 -> {
                notes += "字符偏移为负（$offset），钳到章首 0"
                offset = 0
            }
            offset > chapterLength -> {
                notes += "字符偏移 $offset 超出本章长度 $chapterLength，钳到章末 $chapterLength"
                offset = chapterLength
            }
        }

        var speech = state.speechProgress
        if (speech < 0) {
            notes += "朗读进度为负（$speech），钳到默认 $DEFAULT_SPEECH_PROGRESS"
            speech = DEFAULT_SPEECH_PROGRESS
        }

        return RestoreOutcome.Restored(
            state = state.copy(chapterOffset = offset, speechProgress = speech),
            notes = notes,
        )
    }

    /** 编码转义：反斜杠先转义自身，再转义分隔符；顺序固定避免二次反转。 */
    private fun escapeValue(raw: String): String {
        val sb = StringBuilder()
        for (c in raw) {
            when (c) {
                ESCAPE_CHAR -> sb.append(ESCAPE_CHAR).append(ESCAPE_CHAR)
                FIELD_SEPARATOR[0] -> sb.append(ESCAPE_CHAR).append(FIELD_SEPARATOR)
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    /** 切分结果：成功出未还原的字段串列表；非法转义出原因短句。 */
    private sealed interface SplitResult {
        data class Ok(val parts: List<String>) : SplitResult
        data class Invalid(val reason: String) : SplitResult
    }

    /** 按未转义的分隔符切字段；转义序列整体保留在字段串内，还原交给 [unescapeToken]。 */
    private fun splitTokens(raw: String): SplitResult {
        val parts = mutableListOf<String>()
        val cur = StringBuilder()
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == ESCAPE_CHAR) {
                if (i + 1 >= raw.length) {
                    return SplitResult.Invalid("转义引导符残留于快照末尾，无后继字符")
                }
                val next = raw[i + 1]
                if (next != ESCAPE_CHAR && next != FIELD_SEPARATOR[0]) {
                    return SplitResult.Invalid("反斜杠后尾随非法字符「$next」，只允许转义分隔符或自身")
                }
                cur.append(c).append(next)
                i += 2
            } else if (c == FIELD_SEPARATOR[0]) {
                parts.add(cur.toString())
                cur.clear()
                i += 1
            } else {
                cur.append(c)
                i += 1
            }
        }
        parts.add(cur.toString())
        return SplitResult.Ok(parts)
    }

    /** 单字段转义还原结果：成功出还原值；非法出原因短句。 */
    private class UnescapeResult(val value: String, val invalid: String?)

    /** 还原字段内转义序列；尾随反斜杠 / 非法尾随字符判 [UnescapeResult.invalid]。 */
    private fun unescapeToken(raw: String): UnescapeResult {
        val out = StringBuilder()
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == ESCAPE_CHAR) {
                if (i + 1 >= raw.length) {
                    return UnescapeResult("", "转义引导符残留于字段末尾，无后继字符")
                }
                val next = raw[i + 1]
                if (next != ESCAPE_CHAR && next != FIELD_SEPARATOR[0]) {
                    return UnescapeResult("", "反斜杠后尾随非法字符「$next」，只允许转义分隔符或自身")
                }
                out.append(next)
                i += 2
            } else {
                out.append(c)
                i += 1
            }
        }
        return UnescapeResult(out.toString(), null)
    }

    /** 整数字段解析：空白 / 非整数返回 null，由调用方落「字段非法」态。 */
    private fun parseIntField(text: String): Int? = text.trim().toIntOrNull()
}
