package io.legado.app.core.tocindex.nest

/**
 * 回溯封闭结果：成功成卷 / 空目录 / 条目 id 缺失 三态互斥，禁 `null`。
 */
sealed interface NestResult {

    /**
     * 回溯成功：[volumes] 为卷分组序列，真实卷在前、缺卷默认卷（若有）在后；[report] 为处置统计留痕。
     */
    data class Nested(
        val volumes: List<NestVolume>,
        val report: NestReport,
    ) : NestResult

    /** 空目录态：entries 为空表；不猜默认树、不静默兜底，上层必须显式走空态分支。 */
    data class EmptyCatalog(val reason: String) : NestResult

    /** id 缺失态：条目 id 为空白串；无 id 条目无法参与归属回传，禁止入列。 */
    data class InvalidEntry(
        val offset: Int,
        val reason: String,
    ) : NestResult
}

/**
 * 卷-章两级回溯纯规则内核（纯 JVM，零平台依赖）。
 *
 * 为什么归 core/tocindex/nest：给定原始条目快照后，「章回溯所属卷、缺卷挂默认卷、层级越界
 * 夹紧到两级」是纯拓扑规则，可在纯 JVM 下单测；本件不持有视图状态、不读时钟、不读全局
 * 状态，不 import `android.*` / `androidx.*` / `java.io.*` / `java.time.*` /
 * `kotlinx.coroutines.*`。树抓取、标题解析、面板渲染归接线层，本件只出归属分组数据。
 *
 * 〔口径冻结〕
 * - 合法层级仅两级：[NestPolicy.LEVEL_VOLUME]（0 = 卷）、[NestPolicy.LEVEL_CHAPTER]（1 = 章）；
 *   level < 0 夹紧为卷，level > 1 夹紧为章，修正留痕。
 * - 缺卷默认：章出现在首个卷之前，归入懒建的默认卷，章记 orphan；默认卷仅在有兜底章时入列。
 * - 空标题按类别占位补位，不丢行；占位序号按卷 / 章各自出现次序递增。
 * - 同输入两次调用结果逐卷逐章一致；不抛运行时异常，非法输入落封闭 sealed 分支。
 */
object NestResolver {

    /**
     * 回溯入口：id 校验 → 层级夹紧 → 卷分组归属 → 缺卷兜底 → 统计留痕一次成型。
     *
     * @param entries 原始条目列表，顺序即原目录顺序；空表落空目录态
     * @param nowMs 回溯时刻（毫秒，入参化；本层禁读系统钟）
     * @param policy 回溯口径策略；缺省走 [NestPolicy.defaultPolicy]
     */
    fun resolve(
        entries: List<NestEntry>,
        nowMs: Long,
        policy: NestPolicy = NestPolicy.defaultPolicy(),
    ): NestResult {
        if (entries.isEmpty()) {
            return NestResult.EmptyCatalog("目录为空：无卷 / 章条目可回溯归属")
        }

        // id 校验前置：空白 id 无法作为归属回传键，命中首个非法即返回，校验顺序固定保证确定性。
        entries.forEach { entry ->
            if (entry.entryId.isBlank()) {
                return NestResult.InvalidEntry(
                    offset = entry.rawOffset,
                    reason = "第 ${entry.rawOffset} 个条目 id 为空白串，无法作为归属回传键",
                )
            }
        }

        val traces = mutableListOf<NestTrace>()
        var levelCorrected = 0
        var missingVolume = 0
        var blankTitleCount = 0
        var volumeOrdinal = 0
        var blankVolumeNo = 0
        var blankChapterNo = 0

        val volumes = mutableListOf<NestVolume>()
        val currentChapters = mutableListOf<NestChapter>()
        var currentVolumeId: String? = null
        var currentVolumeTitle: String = ""
        var currentVolumeOffset: Int = -1

        // 默认卷懒建句柄：仅当孤儿章出现时才创建，避免空目录兜底卷空挂。
        var defaultChapters: MutableList<NestChapter>? = null

        /** 层级夹紧：负层级视为卷，超一层视为章；修正计数与留痕，原值不回写输入条目。 */
        fun correctedLevel(raw: Int, offset: Int): Int {
            val fixed = when {
                raw < NestPolicy.LEVEL_VOLUME -> NestPolicy.LEVEL_VOLUME
                raw > NestPolicy.LEVEL_CHAPTER -> NestPolicy.LEVEL_CHAPTER
                else -> raw
            }
            if (fixed != raw) {
                levelCorrected += 1
                traces += NestTrace("层级越界夹紧", "原始 $raw → 修正 $fixed（下标 $offset）")
            }
            return fixed
        }

        /** 空标题补位：trim 后为空才占位并计数；非空原样返回，不占占位序号。 */
        fun placeholderTitle(raw: String, prefix: String, suffix: String, counter: Int): String {
            val trimmed = raw.trim()
            return if (trimmed.isEmpty()) {
                blankTitleCount += 1
                "$prefix$counter$suffix"
            } else {
                trimmed
            }
        }

        entries.forEach { entry ->
            val level = correctedLevel(entry.level, entry.rawOffset)

            if (level == NestPolicy.LEVEL_VOLUME) {
                // 新卷开启：先封存上一卷的章列表，再开当前卷；原始下标随卷句柄直接记录，避免回查。
                if (currentVolumeId != null) {
                    volumes += NestVolume(
                        volumeId = currentVolumeId!!,
                        title = currentVolumeTitle,
                        ordinal = volumeOrdinal,
                        chapters = currentChapters.toList(),
                        rawOffset = currentVolumeOffset,
                    )
                }
                volumeOrdinal += 1
                currentVolumeId = entry.entryId
                currentVolumeOffset = entry.rawOffset
                blankVolumeNo += 1
                currentVolumeTitle = placeholderTitle(
                    entry.title,
                    policy.blankVolumePrefix,
                    "卷",
                    blankVolumeNo,
                )
                currentChapters.clear()
            } else {
                blankChapterNo += 1
                val chapterTitle = placeholderTitle(
                    entry.title,
                    policy.blankChapterPrefix,
                    "章",
                    blankChapterNo,
                )

                if (currentVolumeId == null) {
                    // 缺卷兜底：尚无当前卷，章挂默认卷并记 orphan；默认卷在遍历结束后入列。
                    missingVolume += 1
                    traces += NestTrace("缺卷兜底", "章「$chapterTitle」出现时尚无当前卷，归入默认卷")
                    val bucket = defaultChapters ?: mutableListOf<NestChapter>()
                    defaultChapters = bucket
                    bucket += NestChapter(
                        entryId = entry.entryId,
                        title = chapterTitle,
                        level = level,
                        volumeId = NestPolicy.DEFAULT_VOLUME_ID,
                        volumeTitle = policy.defaultVolumeTitle,
                        ordinalInVolume = bucket.size,
                        orphan = true,
                        rawOffset = entry.rawOffset,
                    )
                } else {
                    currentChapters += NestChapter(
                        entryId = entry.entryId,
                        title = chapterTitle,
                        level = level,
                        volumeId = currentVolumeId!!,
                        volumeTitle = currentVolumeTitle,
                        ordinalInVolume = currentChapters.size + 1,
                        orphan = false,
                        rawOffset = entry.rawOffset,
                    )
                }
            }
        }

        // 封存最后一卷；默认卷（若有）排在真实卷之后。
        if (currentVolumeId != null) {
            volumes += NestVolume(
                volumeId = currentVolumeId!!,
                title = currentVolumeTitle,
                ordinal = volumeOrdinal,
                chapters = currentChapters.toList(),
                rawOffset = currentVolumeOffset,
            )
        }
        defaultChapters?.let { bucket ->
            volumes += NestVolume(
                volumeId = NestPolicy.DEFAULT_VOLUME_ID,
                title = policy.defaultVolumeTitle,
                ordinal = volumes.size + 1,
                chapters = bucket.mapIndexed { index, chapter ->
                    chapter.copy(ordinalInVolume = index + 1)
                },
                rawOffset = -1,
            )
        }

        val report = NestReport(
            missingVolumeCount = missingVolume,
            levelCorrectedCount = levelCorrected,
            orphanChapterCount = missingVolume,
            volumeCount = volumes.size,
            chapterCount = volumes.sumOf { it.chapters.size },
            blankTitleCount = blankTitleCount,
            traces = traces,
            generatedAtMs = nowMs,
        )
        return NestResult.Nested(volumes = volumes, report = report)
    }
}
