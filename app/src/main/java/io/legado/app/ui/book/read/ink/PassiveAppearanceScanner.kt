package io.legado.app.ui.book.read.ink

import io.legado.app.help.person.PersonDirectory
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * 阅读期被动出场扫描器（Q-783）。
 *
 * 职责边界：只做「章节正文 → 档案已知人名/别名字面量命中 → 交 [AppearanceStore.record]
 * 登记」的纯匹配收口；档案归并 / 同名消歧 / 出场表容量裁剪 / 落盘格式全部留在
 * [PersonDirectory] / [AppearanceTable]，本件不复制去重与裁剪逻辑、不改既有签名。
 *
 * 与点字路径的关系：点字路径（[InkReadController.registerAppearance]）由 Resolver 命中
 * 人物后登记；本件补被动通道——章节正文出现人名即登记。两条通道共用同一写入入口
 * [AppearanceStore.record]，bookId / chapterId / order / chapterTitle 口径与点字路径一致。
 *
 * 性能口径：匹配为 CPU 密集活，由控制器挂在 `Dispatchers.Default` 协程内调用；按段落
 * 分块，块间 [ensureActive] 响应切章取消；单章登记条数有硬上限，防长章爆炸。
 *
 * 兜底口径：人物表为空 / 正文为空 / 名称含正则元字符 / 中途取消 / 匹配异常，一律静默
 * 跳过不抛；本件不碰 UI 文案与布局，不触发主线程 IO。
 */
internal object PassiveAppearanceScanner {

    /** 单章最多登记人数上限：防超长章人名密集命中撑爆本章候选；超出部分静默不记。 */
    private const val MAX_APPEARANCES_PER_CHAPTER = 200

    /** 章节正文超过此 UTF-8 字节数（1MB）即不再全量扫描，只扫前 [TRUNCATE_SCAN_BYTES]。 */
    private const val FULL_SCAN_BYTES = 1_000_000

    /** 超长章截断扫描窗口：只扫前 200KB，保证后台匹配耗时有上界。 */
    private const val TRUNCATE_SCAN_BYTES = 200_000

    /** 参与匹配的最短称呼长度：单字称呼（如单字「字」）歧义过大，不参与被动登记。 */
    private const val MIN_NAME_LENGTH = 2

    /** 出场段落摘要上限：对齐点字路径 APPEARANCE_LINE_MAX 与 AppearanceTable.trimLine 的 46 字口径。 */
    private const val LINE_CONTEXT_MAX = 46

    /**
     * 通用称谓 / 敬称停用表（Q-792）：两字泛称在古文里出现频率极高且不指特定人物，
     * 字面量包含命中会把非人物泛称误登记成出场记录。命中即跳过，即便档案里真有同名人物也不记——
     * 保守口径：宁可漏记一个真人物，不错记一条泛称；同名真人物被漏记的取舍由回执注记写明。
     */
    private val HONORIFIC_STOP_WORDS: Set<String> = setOf(
        "公子", "夫人", "小姐", "大人", "先生", "姑娘", "老爷", "太太", "少爷",
        "师父", "师兄", "师妹", "掌柜", "小二", "老夫", "在下", "陛下", "殿下",
        "丞相", "将军", "奴家", "官人", "娘子", "员外", "师太", "道长",
    )

    /** 回执固定取舍注记：停用表与两字别称按保守口径跳过，同名真人物可能被漏记，倾向不误记。 */
    private const val HONORIFIC_SKIP_NOTE =
        "通用敬称停用表与两字别称保守口径下，同名真人物可能漏记，倾向不误记"

    /**
     * 被动匹配候选（Q-792 两字门槛分层用）：[realName] 为 true 表示该称呼来自档案本名；
     * false 表示来自字 / 号 / 封号 / 别称。两字称呼只有本名允许登记，别称须三字以上。
     */
    internal data class CallCandidate(
        val name: String,
        val personId: String,
        val realName: Boolean,
    )

    /**
     * 扫描结果回执（仅供控制器 / 报告核对取舍口径，不上屏、不弹错）。
     *
     * @param candidateNames 参与本轮匹配的称呼条数（长度达标、档案可解析）；
     * @param registered 本轮实际登记人数（同章同人只记一次，且不超 [MAX_APPEARANCES_PER_CHAPTER]）；
     * @param truncated 正文是否超过 1MB 而截断到 200KB 扫描；
     * @param reason 截断 / 跳过的取舍说明（含 Q-792 保守口径注记）。
     */
    data class ScanSummary(
        val candidateNames: Int,
        val registered: Int,
        val truncated: Boolean,
        val reason: String,
    )

    /**
     * 扫描一章正文并登记命中人物。
     *
     * @param bookId 书标识，口径同点字路径取 `ReadBook.book.bookUrl`；
     * @param chapterId 章标识，取当前章 `chapter.url`；
     * @param order 章序号，取 `ReadBook.durChapterIndex`；
     * @param chapterTitle 章标题，空白由出场表层统一归一，本层不猜标题；
     * @param paragraphs 章节正文按段落切分后的文本块；空列表直接返回空回执。
     */
    suspend fun scan(
        bookId: String,
        chapterId: String,
        order: Int,
        chapterTitle: String,
        paragraphs: List<String>,
    ): ScanSummary {
        // bookId / chapterId 空白不登记：与 AppearanceStore.record 的双空白拦截同口径，不造空主键记录。
        if (bookId.isBlank() || chapterId.isBlank()) return ScanSummary(0, 0, false, "bookId/chapterId 为空，跳过")
        if (paragraphs.isEmpty()) return ScanSummary(0, 0, false, "章节正文为空，跳过")

        val nameIndex = buildCallNameIndex()
        if (nameIndex.isEmpty()) return ScanSummary(0, 0, false, "人物表为空，跳过")

        val (scannedParagraphs, truncated) = truncateByBytes(paragraphs)
        val truncationReason = if (truncated) "正文超 1MB，仅扫前 200KB；" else ""
        // 回执写明 Q-792 取舍：停用表 / 两字别称跳过属保守口径，同名真人物可能漏记，倾向不误记。
        val reason = truncationReason + HONORIFIC_SKIP_NOTE

        // 同章同人只记一次：personId 去重集合；写层另有同书同章覆盖兜底，双保险。
        val seenPersonIds = HashSet<String>()
        var registered = 0

        for (paragraph in scannedParagraphs) {
            // 块间响应切章取消：旧章 job 被 cancel 后此处抛 CancellationException，由控制器 runCatching 收敛。
            currentCoroutineContext().ensureActive()
            if (registered >= MAX_APPEARANCES_PER_CHAPTER) break
            val text = paragraph.replace(Regex("\\s+"), " ").trim()
            if (text.isEmpty()) continue

            // 剩余候选：排除本章已登记 personId 的称呼；命中判定 / 停用表跳过 / 两字门槛分层 / 名单去重 /
            // 上限收口下沉到纯函数 matchGuardedNames，该纯函数不接触协程上下文与档案类，可直接 JVM 单测锁定边界。
            val remaining = nameIndex.filter { it.personId !in seenPersonIds }
            val hits = matchGuardedNames(
                text = text,
                candidates = remaining,
                limit = MAX_APPEARANCES_PER_CHAPTER - registered,
            )
            for (candidate in hits) {
                currentCoroutineContext().ensureActive()
                if (registered >= MAX_APPEARANCES_PER_CHAPTER) break
                val personId = candidate.personId
                if (personId in seenPersonIds) continue
                // 写表前二次活性判断：上一次 ensureActive 到 AppearanceStore.record 之间仍隔着一段未被检查的窗口；
                // 协程取消是协作式的，检查点之后、record 之前的代码无法被中断。这里再判一次，把迟到写表窗口压到
                // 「检查点 → record 调用」单条语句内；残留极小窗口由写层 @Synchronized + runCatching 兜底，
                // 且 chapterId 在触发时已固化为本章，迟到记录只能落到旧章自身行，不会串入新章。
                currentCoroutineContext().ensureActive()
                seenPersonIds += personId
                val hitIndex = text.indexOf(candidate.name)
                AppearanceStore.record(
                    personId = personId,
                    bookId = bookId,
                    chapterId = chapterId,
                    order = order,
                    chapterTitle = chapterTitle,
                    line = lineContext(text, hitIndex),
                )
                registered++
            }
        }
        return ScanSummary(nameIndex.size, registered, truncated, reason)
    }

    /**
     * 构建「归一化称呼 → 候选」索引：只读 [PersonDirectory] 公开查询能力
     * （[PersonDirectory.allRecords] + [PersonProfile] 公开字段 name / courtesyName / styleName /
     * titles / aliases + [PersonDirectory.profileOf]），不新增档案侧入口、不改既有签名。
     * 本名与别称分别打 [CallCandidate.realName] 标记供两字门槛分层；同名撞称时走 profileOf 的
     * 默认消歧结果，与点字路径默认命中口径一致。
     */
    private fun buildCallNameIndex(): List<CallCandidate> {
        val out = LinkedHashMap<String, CallCandidate>()
        val records = runCatching { PersonDirectory.allRecords() }.getOrElse { emptyList() }
        for (profile in records) {
            // 本名与别称分开标记：两字门槛分层只认本名；字 / 号 / 封号 / 别称一律按别称口径。
            // 区分依据为 PersonProfile 公开字段（name / courtesyName / styleName / titles / aliases），
            // 不依赖档案侧新增查询入口；若日后档案模型无法区分本名与别名，再退化为「两字一律不登记」。
            val entries = buildList<Pair<String, Boolean>> {
                add(profile.name to true)
                profile.courtesyName?.let { add(it to false) }
                profile.styleName?.let { add(it to false) }
                addAll(profile.titles.map { it to false })
                addAll(profile.aliases.map { it to false })
            }
            for ((call, realName) in entries) {
                val key = PersonDirectory.normalize(call)
                // 长度门槛在归一化后判定：去空白后不足 2 字的称呼歧义过大，不参与被动登记。
                if (key.length < MIN_NAME_LENGTH) continue
                if (out.containsKey(key)) continue
                val resolved = runCatching { PersonDirectory.profileOf(key)?.personId }.getOrNull()
                    ?: profile.personId
                out[key] = CallCandidate(key, resolved, realName)
            }
        }
        return out.values.toList()
    }

    /**
     * 纯函数：在一段文本中字面量命中给定称呼，返回去重后的命中名单（按输入顺序，截断到 [limit] 条）。
     *
     * 抽出为纯函数的原因：命中规则只依赖字符串比较，不接触协程上下文 / 档案 / Android 类，
     * 可在 JVM 单测里直接锁定五类边界（空表 / 空文本 / 上限 / 名单去重 / 元字符字面量）。
     *
     * 口径：字面量 [String.indexOf] 查找，称呼里的 `.` `*` `+` `?` `()` `[]` 等正则元字符按普通字符处理；
     * 返回名单在本函数内按称呼去重；personId 级去重、长度门槛与写表仍由 [scan] / [buildCallNameIndex] 外层承担。
     */
    internal fun matchNames(text: String, names: List<String>, limit: Int): List<String> {
        if (text.isEmpty() || names.isEmpty() || limit <= 0) return emptyList()
        val out = LinkedHashSet<String>()
        for (name in names) {
            if (out.size >= limit) break
            if (name.isEmpty()) continue
            if (text.indexOf(name) >= 0) out += name
        }
        return out.toList()
    }

    /**
     * 纯函数（Q-792 接线扫描主路径）：在一段文本中字面量命中给定候选，返回去重后的命中候选
     * （按输入顺序，截断到 [limit] 条）。在 [matchNames] 字面量 / 去重 / 上限口径之上，
     * 增加两道确定性拦截：
     *
     * 1. 停用表：称呼命中 [HONORIFIC_STOP_WORDS] 即跳过，不进名单；即便档案真有同名人物也漏记，
     *    保守口径见回执注记 [HONORIFIC_SKIP_NOTE]；
     * 2. 两字门槛分层：长度恰为两字的称呼，只有 [CallCandidate.realName]（本名）允许登记；
     *    来自字 / 号 / 封号 / 别称的两字称呼一律跳过，须三字以上才参与匹配。
     *
     * 单独命名而非复用 [matchNames] 重载：避免 `List<out E>` 协变下 `emptyList()` 在两个
     * List 参数型重载间产生重载歧义；字面量 [String.indexOf] 查找口径与 [matchNames] 一致，
     * 正则元字符按普通字符处理；personId 级去重、长度门槛与写表仍由 [scan] / [buildCallNameIndex] 外层承担。
     */
    internal fun matchGuardedNames(
        text: String,
        candidates: List<CallCandidate>,
        limit: Int,
    ): List<CallCandidate> {
        if (text.isEmpty() || candidates.isEmpty() || limit <= 0) return emptyList()
        val out = LinkedHashSet<CallCandidate>()
        for (candidate in candidates) {
            if (out.size >= limit) break
            val name = candidate.name
            if (name.isEmpty()) continue
            // 停用表优先于匹配：通用敬称 / 泛称命中即跳过，不进入名单；同名真人物在此被漏记，口径见回执。
            if (name in HONORIFIC_STOP_WORDS) continue
            // 两字门槛分层：两字别称 / 字号 / 封号 / 别称歧义过大，一律跳过；两字本名与三字以上称呼放行。
            if (name.length == MIN_NAME_LENGTH && !candidate.realName) continue
            if (text.indexOf(name) >= 0) out += candidate
        }
        return out.toList()
    }

    /**
     * 超长章按 UTF-8 字节截断：总字节 ≤1MB 全量扫；>1MB 只保留前 200KB 的段落，
     * 末段按字节余量截断，避免把一个字符切成半个代理对。
     */
    private fun truncateByBytes(paragraphs: List<String>): Pair<List<String>, Boolean> {
        val total = paragraphs.sumOf { utf8Bytes(it) }
        if (total <= FULL_SCAN_BYTES) return paragraphs to false
        val kept = ArrayList<String>()
        var used = 0
        for (paragraph in paragraphs) {
            val bytes = utf8Bytes(paragraph)
            if (used + bytes > TRUNCATE_SCAN_BYTES) {
                kept.add(truncateParagraphByBytes(paragraph, TRUNCATE_SCAN_BYTES - used))
                break
            }
            kept.add(paragraph)
            used += bytes
        }
        return kept to true
    }

    /** 按 UTF-8 字节预算截一段文本；预算耗尽即停，保留完整字符；尾部孤高代理整对舍弃。 */
    private fun truncateParagraphByBytes(text: String, budget: Int): String {
        if (budget <= 0) return ""
        val sb = StringBuilder()
        var used = 0
        for (ch in text) {
            val b = utf8ByteSize(ch)
            if (used + b > budget) break
            sb.append(ch)
            used += b
        }
        // 代理对收口：UTF-16 高代理（0xD800..0xDBFF）必须与紧随的低代理成对出现；当预算余量只够高代理 4 字节、
        // 低代理被断在外侧时，尾部会留下未配对的孤高代理，后续按码点解码会把它当替换符并错位吞掉下一个字符。
        // 因此边界再退一个 code unit，把这半个代理对整对舍弃：宁可少留一个补充平面字符，不留坏代理。
        sb.lastOrNull()?.let { last ->
            if (last.isHighSurrogate()) sb.deleteCharAt(sb.length - 1)
        }
        return sb.toString()
    }

    /** UTF-8 字节估算：ASCII 1 字节，BMP 内非 ASCII 2~3 字节，代理对按 4 字节计。 */
    private fun utf8Bytes(text: String): Int = text.sumOf { utf8ByteSize(it) }

    private fun utf8ByteSize(ch: Char): Int = when {
        ch.code < 0x80 -> 1
        ch.code < 0x800 -> 2
        ch.isSurrogate() -> 4
        else -> 3
    }

    /**
     * 命中位置上下文截取：以首次出现下标为中心取 46 字窗口；超出 46 字按既有口径
     * 截到 45 字加省略号，与点字路径 / [AppearanceTable.trimLine] 同一摘要长度。
     */
    private fun lineContext(text: String, hitIndex: Int): String {
        if (text.length <= LINE_CONTEXT_MAX) return text
        val half = LINE_CONTEXT_MAX / 2
        val start = (hitIndex - half).coerceIn(0, (text.length - LINE_CONTEXT_MAX).coerceAtLeast(0))
        return text.substring(start, start + LINE_CONTEXT_MAX - 1) + "…"
    }
}
