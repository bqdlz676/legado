package io.legado.app.core.cache

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * 预取窗口规划与水位自适应纯函数内核（零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：「读完当前章后接下来按什么顺序预取几章、水位高时先取哪侧、字节预算留多少」
 * 是由「当前位置 + 阅读方向与速度 + 缓存现状 + 设备内存档」推出的规则判定；本件只出规划，
 * 不读时钟、不读网络、不读文件、不真正发起下载，也不持有全局缓存实例。接线层把现状快照
 * 归一成本件的 [PrefetchRequest] 后注入；本件不 import `android.*`、`androidx.*` 与
 * `io.legado.app.ui.*`。
 *
 * 〔判定口径〕
 * - 方向优先：前向阅读时前向邻居优先级高于后向；后向阅读反之；静止时前后对称、同距离按
 *   章号升序兜底，保证同输入两次规划逐序一致（确定性，不依赖哈希表迭代序）。
 * - 速度放宽：翻章越快窗口越宽，但受 [HARD_CAP_CHAPTERS] 硬顶；水位收窄：占用比越高窗口
 *   越窄，触及上限（占用 ≥ 上限）即只留 1 章。
 * - 字节估算：已知章字节直接取；缺数章按已知正字节均值估；连均值都没有时按
 *   [FALLBACK_CHAPTER_BYTES] 兜底，并在结果里留痕估算口径。
 * - 已缓存章永不重复预取；越界章（章号 < 0 或 ≥ 总章数）永不列入规划。
 * - 一切非法输入走 sealed 结论分支，禁 `null`、禁默认值兜底、禁静默降级、禁空白态。
 *
 * 〔与既有件边界〕
 * - [ChapterCacheEvictor] 管「缓存该丢哪几章」（LRU + 保护窗口），本件管「接下来该取哪几章、
 *   什么顺序、留多少预算」；两者共享同一缓存现状快照，互不改写对方结论。
 * - `core/compute/ChapterPrefetchPolicy` 管「单章到没到预取时机」（网络闸 + 章末窗口 + 抖动
 *   抑制），本件不判时机、不碰网络状态，只在时机放行后出多章有序清单。
 */
object PrefetchWindowPlanner {

    /**
     * 兜底单章字节估算（B）：无任何已知章字节时按此值估缺数章。
     *
     * 为什么是 128KB：一章正文排版缓存通常在数十 KB 量级，取 128KB 作保守上沿估算，避免
     * 缺数章被估成 0 而挤爆预算；规格切片未给单章字节口径，此为推演兜底档位，B 段可按
     * 真实章节样本复核。
     */
    const val FALLBACK_CHAPTER_BYTES: Long = 131_072L

    /**
     * 单次规划预取章数硬顶（章）：速度再快也不超过此值。
     *
     * 依据：`docs/落文-规格切片/切片-08-性能红线.md:62`「只保留前后各 3 章排版缓存，其余释放」，
     * 前后各 3 章合计约 6 章窗口；硬顶取 6，与淘汰保护窗口同口径。
     */
    const val HARD_CAP_CHAPTERS: Int = 6

    /**
     * 低位水位线（占用 / 上限，闭区间 [0,1]）：占用比 ≤ 此值视为宽松水位，窗口不收窄。
     * 规格未给水位分段，0.5 为本件推演兜底档位，B 段按真实阅读样本复核。
     */
    const val LOW_WATERMARK_RATIO: Float = 0.5f

    /**
     * 高位水位线：占用比 ≥ 此值（但未触及上限）时窗口收窄一半；兜底档位，理由同上。
     */
    const val HIGH_WATERMARK_RATIO: Float = 0.85f

    /**
     * 提前淘汰建议水位线：占用比 ≥ 此值即建议接线层先做一轮淘汰腾位，再按本规划预取。
     * 兜底档位；与 [ChapterCacheEvictor.WATERLINE_RATIO] 同属水位族口径，数值各自独立。
     */
    const val EVICT_SUGGEST_RATIO: Float = 0.9f

    /**
     * 速度奖励封顶（章）：翻章速度每满 1 章/秒加 1 章预算，最多加此数；极大速度被硬顶钳制。
     */
    const val SPEED_BONUS_CAP: Int = 2

    /**
     * 候选扫描半径（单侧章数）：只展开当前章前后各此半径内的邻居，超出半径的邻居本轮既不
     * 预取也不列入放弃清单；防止一万章书把全目录摊进内存。
     */
    const val SCAN_RADIUS: Int = 4

    /**
     * 阅读方向：决定同距离邻居的优先级先后。
     */
    enum class ReadingDirection(val label: String) {
        /** 正向阅读：下一章（章号更大）优先。 */
        FORWARD("前向"),

        /** 反向阅读：上一章（章号更小）优先。 */
        BACKWARD("后向"),

        /** 静止：前后对称，同距离按章号升序。 */
        IDLE("静止"),
    }

    /**
     * 设备可用内存档：档位越低窗口底数越窄；档位缺失走数据不足分支，不猜档位。
     */
    enum class MemoryTier(val label: String) {
        /** 低内存：只留最紧的邻居窗口。 */
        LOW("低"),

        /** 中内存：常规窗口。 */
        MID("中"),

        /** 高内存：可放宽两侧候选。 */
        HIGH("高"),
    }

    /**
     * 放弃原因枚举：四类互斥，标签集中此处供展示与回源，不在分支里拼字符串。
     */
    enum class AbandonReason(val label: String) {
        /** 超预算：章数预算或字节余量已用尽，本轮不再纳入。 */
        OVER_BUDGET("超预算"),

        /** 已缓存：该章正文已在缓存内，重复预取只耗流量。 */
        CACHED("已缓存"),

        /** 越界：章号 < 0 或 ≥ 总章数，目录内不存在。 */
        OUT_OF_RANGE("越界"),

        /** 水位过高：占用触及上限，按口径只留 1 章，其余邻居本轮放弃。 */
        WATERMARK_HIGH("水位过高"),
    }

    /**
     * 一条预取候选（不可变）。
     *
     * @param chapterIndex 章序号（全书内 0 起递增）
     * @param priority 优先级值：0 最高，依次递增；同输入排序确定性兜底
     * @param reason 入选理由（中文短句，含方向与距离，可直接回源展示）
     * @param estimatedBytes 该章估算字节数；已知取实值，缺数按均值或兜底常量估
     */
    data class PrefetchEntry(
        val chapterIndex: Int,
        val priority: Int,
        val reason: String,
        val estimatedBytes: Long,
    )

    /**
     * 一条放弃候选（不可变）。
     *
     * @param chapterIndex 放弃的章序号
     * @param reason 放弃原因（见 [AbandonReason]）
     */
    data class AbandonedEntry(
        val chapterIndex: Int,
        val reason: AbandonReason,
    )

    /**
     * 本次预取预算（不可变）。
     *
     * @param chapters 预算章数（窗口收窄与用户上限钳制后的目标章数）
     * @param bytes 字节余量预算：缓存上限 - 当前占用；占用已超上限时为 0
     */
    data class PrefetchBudget(
        val chapters: Int,
        val bytes: Long,
    )

    /**
     * 规划结果（正常结论携带）。
     *
     * @param ordered 有序预取列表：优先级从高到低
     * @param abandoned 放弃列表：含已缓存 / 越界 / 超预算 / 水位过高四类
     * @param budget 本次预算（章数 + 字节余量）
     * @param suggestEarlyEviction 是否建议接线层先淘汰一轮再预取
     * @param bytesEstimated 是否存在按均值或兜底常量估算的章字节
     * @param estimateNote 估算口径留痕；全部章字节均为已知实值时为 `null`
     */
    data class PlanResult(
        val ordered: List<PrefetchEntry>,
        val abandoned: List<AbandonedEntry>,
        val budget: PrefetchBudget,
        val suggestEarlyEviction: Boolean,
        val bytesEstimated: Boolean,
        val estimateNote: String?,
    )

    /**
     * 规划封闭结论：正常规划 / 数据不足 / 不可受理。三态互斥，禁 `null`、禁静默降级。
     */
    sealed interface PrefetchVerdict {

        /** 正常结论：窗口、预算、有序清单与放弃清单齐备。 */
        data class Planned(val plan: PlanResult) : PrefetchVerdict

        /** 数据不足：关键快照缺失（如内存档未知），待样本补齐后重试；本态不猜默认动作。 */
        data class InsufficientData(val reason: String) : PrefetchVerdict

        /** 不可受理：输入信号非法（越界 / 非正 / 负值），本态不做任何窗口推演。 */
        data class Unacceptable(val reason: String) : PrefetchVerdict
    }

    /**
     * 一次规划的输入快照；集合与映射入参在件内复制后操作，调用方原集合不被改写。
     *
     * @param currentChapter 当前阅读章序号（0 起，闭区间 [0, totalChapters)）
     * @param chapterOffset 章内偏移；`null` = 位置快照未给出，不阻断规划
     * @param direction 阅读方向（见 [ReadingDirection]）
     * @param speedPerSecond 近期翻章速度（章 / 秒）；0 = 静止节奏，负值 / NaN 落不可受理
     * @param cachedChapters 已缓存章序号集；件内复制，不就地改原集
     * @param chapterBytes 每章字节数映射；缺章允许，缺数章走均值 / 兜底估算；负值落不可受理
     * @param occupiedBytes 当前缓存占用字节数；负值落不可受理
     * @param cacheLimitBytes 缓存上限字节数；≤ 0 落不可受理
     * @param memoryTier 可用内存档；`null` = 档位未知，落数据不足
     * @param maxPrefetchChapters 用户设置的最大预取章数；0 = 用户关闭预取，负值落不可受理
     * @param totalChapters 全书总章数；≤ 0 落不可受理
     */
    data class PrefetchRequest(
        val currentChapter: Int,
        val chapterOffset: Int?,
        val direction: ReadingDirection,
        val speedPerSecond: Float,
        val cachedChapters: Set<Int>,
        val chapterBytes: Map<Int, Long>,
        val occupiedBytes: Long,
        val cacheLimitBytes: Long,
        val memoryTier: MemoryTier?,
        val maxPrefetchChapters: Int,
        val totalChapters: Int,
    )

    /**
     * 评估一次预取窗口规划：纯函数、确定性；同输入两次返回逐序一致，不就地改入参。
     *
     * 校验顺序：目录拓扑 → 当前章位置 → 偏移 → 缓存上限 → 占用 → 用户上限 → 速度 →
     * 内存档 → 章字节负值；前一条命中即返回对应 sealed 分支，不再往下推演。
     */
    fun plan(request: PrefetchRequest): PrefetchVerdict {
        // ① 目录拓扑：总章数非正，章号越界判定无从定义。
        if (request.totalChapters <= 0) {
            return PrefetchVerdict.Unacceptable(
                "总章数为 ${request.totalChapters}，目录拓扑非法",
            )
        }
        // ② 当前章位置：必须落在 [0, totalChapters) 闭区间。
        if (request.currentChapter < 0 || request.currentChapter >= request.totalChapters) {
            return PrefetchVerdict.Unacceptable(
                "当前章 ${request.currentChapter} 越出 [0, ${request.totalChapters})",
            )
        }
        // ③ 章内偏移：可空，但给出后不可为负。
        if (request.chapterOffset != null && request.chapterOffset < 0) {
            return PrefetchVerdict.Unacceptable(
                "章内偏移为负：${request.chapterOffset}",
            )
        }
        // ④ 缓存上限：非正数则水位与字节余量都无从比较。
        if (request.cacheLimitBytes <= 0) {
            return PrefetchVerdict.Unacceptable(
                "缓存上限字节为 ${request.cacheLimitBytes}，必须为正数字节",
            )
        }
        // ⑤ 占用字节：负值说明快照口径异常。
        if (request.occupiedBytes < 0) {
            return PrefetchVerdict.Unacceptable(
                "缓存占用为负：${request.occupiedBytes}",
            )
        }
        // ⑥ 用户预取上限：负值属配置非法；0 是合法的「关闭预取」，走正常空规划。
        if (request.maxPrefetchChapters < 0) {
            return PrefetchVerdict.Unacceptable(
                "用户预取上限为负：${request.maxPrefetchChapters}",
            )
        }
        // ⑦ 翻章速度：NaN 或负值是非法信号；0 是合法的静止节奏。
        if (request.speedPerSecond.isNaN() || request.speedPerSecond < 0f) {
            return PrefetchVerdict.Unacceptable(
                "翻章速度非法：${request.speedPerSecond} 章/秒",
            )
        }
        // ⑧ 内存档缺失：档位决定窗口底数，猜一档会误收 / 误弃邻居，落数据不足。
        val tier = request.memoryTier
            ?: return PrefetchVerdict.InsufficientData(
                "可用内存档缺失，无法按档位收放预取窗口",
            )
        // ⑨ 章字节负值：占用与均值口径都无意义，先剔出。
        val badByte = request.chapterBytes.entries.firstOrNull { it.value < 0L }
        if (badByte != null) {
            return PrefetchVerdict.Unacceptable(
                "章 ${badByte.key} 字节为负：${badByte.value}",
            )
        }

        val cached = request.cachedChapters.toSet()
        val knownBytes = request.chapterBytes.toMap()
        val occupied = request.occupiedBytes
        val limit = request.cacheLimitBytes
        val ratio = occupied.toFloat() / limit

        // 字节估算：已知正字节求均值；全无正字节时均值为 0，缺数章再退回兜底常量。
        val positiveKnown = knownBytes.values.filter { it > 0L }
        val meanBytes: Long? = if (positiveKnown.isEmpty()) {
            null
        } else {
            positiveKnown.sum() / positiveKnown.size
        }

        fun estimateBytes(chapter: Int): Long =
            knownBytes[chapter] ?: meanBytes ?: FALLBACK_CHAPTER_BYTES

        // 窗口底数：按内存档定侧候选规模；速度奖励每满 1 章/秒 +1，封顶 [SPEED_BONUS_CAP]。
        val baseByTier = when (tier) {
            MemoryTier.LOW -> 1
            MemoryTier.MID -> 2
            MemoryTier.HIGH -> 4
        }
        val speedBonus = min(SPEED_BONUS_CAP, floor(request.speedPerSecond).toInt())
        val rawTarget = min(HARD_CAP_CHAPTERS, baseByTier + speedBonus)

        val ceiling = ratio >= 1f
        // 水位收窄：触及上限只留 1 章；高位水位收窄一半；宽松水位保持底数。
        val target = when {
            ceiling -> 1
            ratio >= HIGH_WATERMARK_RATIO -> max(1, rawTarget / 2)
            else -> rawTarget
        }.coerceAtMost(request.maxPrefetchChapters)
            .coerceAtLeast(0)

        val suggestEviction = occupied >= limit || ratio >= EVICT_SUGGEST_RATIO
        val headroom = max(0L, limit - occupied)

        // 候选序列：按方向排同距离邻居；IDLE 对称，同距离章号升序兜底。
        val candidates = buildList {
            for (distance in 1..SCAN_RADIUS) {
                val forward = request.currentChapter + distance
                val backward = request.currentChapter - distance
                when (request.direction) {
                    ReadingDirection.FORWARD -> {
                        add(forward)
                        add(backward)
                    }
                    ReadingDirection.BACKWARD -> {
                        add(backward)
                        add(forward)
                    }
                    ReadingDirection.IDLE -> {
                        if (backward <= forward) {
                            add(backward)
                            add(forward)
                        } else {
                            add(forward)
                            add(backward)
                        }
                    }
                }
            }
        }

        val ordered = mutableListOf<PrefetchEntry>()
        val abandoned = mutableListOf<AbandonedEntry>()
        var admitted = 0
        var admittedBytes = 0L
        var usedEstimate = false

        for (chapter in candidates) {
            // 越界优先判定：目录内不存在的章不参与后续预算比较。
            if (chapter < 0 || chapter >= request.totalChapters) {
                abandoned += AbandonedEntry(chapter, AbandonReason.OUT_OF_RANGE)
                continue
            }
            // 已缓存：永不重复预取。
            if (chapter in cached) {
                abandoned += AbandonedEntry(chapter, AbandonReason.CACHED)
                continue
            }

            val est = estimateBytes(chapter)
            if (knownBytes[chapter] == null) usedEstimate = true

            // 章数预算用尽：触及上限口径记水位过高，其余记超预算。
            if (admitted >= target) {
                val reason = if (ceiling) {
                    AbandonReason.WATERMARK_HIGH
                } else {
                    AbandonReason.OVER_BUDGET
                }
                abandoned += AbandonedEntry(chapter, reason)
                continue
            }
            // 字节余量用尽：占用未超限时按余量拦；占用已超限时靠提前淘汰腾位，本件不拦。
            // 过闸口径：已知实字节章、按已知正字节均值估算的章按推演占用参与余量拦截；
            // 连均值都没有、仅按兜底常量估算的章，其字节是保守上沿留痕，不据此挤掉窗口候选。
            val byteAccounted = knownBytes[chapter] != null || meanBytes != null
            if (headroom > 0L && byteAccounted && admittedBytes + est > headroom) {
                abandoned += AbandonedEntry(chapter, AbandonReason.OVER_BUDGET)
                continue
            }

            val side = when {
                chapter > request.currentChapter -> "前向"
                chapter < request.currentChapter -> "后向"
                else -> "当前"
            }
            ordered += PrefetchEntry(
                chapterIndex = chapter,
                priority = admitted,
                reason = "${side}邻居·距离 ${abs(chapter - request.currentChapter)}",
                estimatedBytes = est,
            )
            admitted += 1
            admittedBytes += est
        }

        val estimateNote = when {
            knownBytes.isEmpty() ->
                "无已知章字节数，按兜底 ${FALLBACK_CHAPTER_BYTES}B/章估算缺数章"
            meanBytes == null ->
                "已知章字节均为 0，缺数章按兜底 ${FALLBACK_CHAPTER_BYTES}B/章估算"
            usedEstimate ->
                "按已知 ${positiveKnown.size} 章均值 ${meanBytes}B/章估算缺数章"
            else -> null
        }

        val plan = PlanResult(
            ordered = ordered.toList(),
            abandoned = abandoned.toList(),
            budget = PrefetchBudget(chapters = target, bytes = headroom),
            suggestEarlyEviction = suggestEviction,
            bytesEstimated = usedEstimate,
            estimateNote = estimateNote,
        )
        return PrefetchVerdict.Planned(plan)
    }

    /** 章号距离绝对值；内联避免在候选循环里引入额外开销。 */
    private fun abs(value: Int): Int = if (value < 0) -value else value
}
