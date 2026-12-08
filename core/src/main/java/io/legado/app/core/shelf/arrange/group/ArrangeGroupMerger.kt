package io.legado.app.core.shelf.arrange.group

/**
 * 分组归并门面（纯 JVM，零平台 / 协程 / IO / 日志 / 随机 / 系统钟依赖）。
 *
 * 口径顺序：名称规范化 → 同名分组合并（别名留痕）→ 组内同 id 去重保首条 → 空组剔除留痕。
 * 任一折叠都留痕，禁 `null` 兜底、禁静默丢弃；输入列表本身不被改写（纯函数）。
 */
object ArrangeGroupMerger {

    /** 空白连续段：半角空白与全角空格一并作为折叠切点；Java 正则 `\s` 不含 U+3000，须显式列出。 */
    private val WHITESPACE_RUN = Regex("[\\s\\u3000]+")

    /**
     * 规范化分组名：全角空格转半角 → 去首尾空白 → 内部连续空白压成单个半角空格；全空回落兜底名。
     *
     * 为什么规范化在合并前：「武侠 」「武侠」「武侠　」是同一组，若按原文键分组会裂成三组；
     * 纯函数：同一原文两次规范化逐位一致，不依赖 Locale / 系统钟。
     */
    fun normalizeName(raw: String?): String {
        val halfWidth = raw?.replace(ArrangeGroupConstants.FULL_WIDTH_SPACE, ArrangeGroupConstants.NAME_SEPARATOR).orEmpty()
        val collapsed = halfWidth.trim()
            .split(WHITESPACE_RUN)
            .filter { it.isNotEmpty() }
            .joinToString(ArrangeGroupConstants.NAME_SEPARATOR.toString())
        return collapsed.ifEmpty { ArrangeGroupConstants.FALLBACK_GROUP_NAME }
    }

    /**
     * 归并整架书籍。
     *
     * @param books 本次参与归并的书籍快照；次序即首条保留次序。
     * @param seededGroups 上层已存在的组名（可空）；先作为空组壳播种，本次仍无书者由剔除闸清掉。
     * @return 归并报告：分组（首现序）+ 三类留痕。
     */
    fun merge(
        books: List<ArrangeGroupBook>,
        seededGroups: List<String> = emptyList(),
    ): ArrangeGroupReport {
        val buckets = LinkedHashMap<String, MutableList<ArrangeGroupBook>>()
        val firstRaw = LinkedHashMap<String, String>()
        val recordedAliases = mutableSetOf<String>()
        val traces = mutableListOf<ArrangeGroupTrace>()

        // 播种既有组壳：让历史空组也走一遍剔除闸，避免「上次留下的空组壳」在新架上复活占位。
        for (seed in seededGroups) {
            val norm = normalizeName(seed)
            if (!buckets.containsKey(norm)) {
                buckets[norm] = mutableListOf()
                firstRaw[norm] = seed
            }
        }

        for (book in books) {
            val norm = normalizeName(book.rawGroup)
            val rawOriginal = book.rawGroup
            val bucket = buckets.getOrPut(norm) { mutableListOf() }

            // 别名留痕：同规范化名下出现另一种非空原文拼写时记一次；同一别名只记一次，防重复刷痕。
            // 比对与留痕均用未折叠的原文拼写（不能先 trim，否则「武侠 」与「武侠」被当成同拼写漏记别名）。
            val knownRaw = firstRaw[norm]
            if (knownRaw == null) {
                firstRaw[norm] = rawOriginal
            } else if (knownRaw != rawOriginal && rawOriginal.isNotEmpty() && recordedAliases.add(rawOriginal)) {
                traces.add(
                    ArrangeGroupTrace(
                        kind = ArrangeGroupTraceKind.MERGED_ALIAS,
                        detail = "$rawOriginal → $norm",
                    ),
                )
            }

            // 组内去重保首条：空白 id 无法可靠标识，不作去重键，原样保留；后续重复条目在此留痕后丢弃。
            if (book.id.isNotEmpty() && bucket.any { it.id == book.id }) {
                traces.add(
                    ArrangeGroupTrace(
                        kind = ArrangeGroupTraceKind.DEDUP_DROPPED,
                        detail = "${book.id}|${book.title}",
                    ),
                )
                continue
            }
            bucket.add(book)
        }

        // 空组剔除闸：归并后无书的组壳移除并留痕；不保留空壳占位，避免界面出现空分组。
        val finalBuckets = mutableListOf<ArrangeGroupBucket>()
        for ((name, list) in buckets) {
            if (list.isEmpty()) {
                traces.add(ArrangeGroupTrace(ArrangeGroupTraceKind.EMPTY_DROPPED, name))
            } else {
                finalBuckets.add(ArrangeGroupBucket(name = name, books = list.toList()))
            }
        }

        return ArrangeGroupReport(buckets = finalBuckets, traces = traces.toList())
    }
}
