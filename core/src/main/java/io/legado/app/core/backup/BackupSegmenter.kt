package io.legado.app.core.backup

/**
 * 备份分段与校验器（纯规则内核，零平台依赖）。
 *
 * 为什么归 core：一库数据（书 / 章节 / 书签 / 批注 / 进度）打包备份时「怎么按字节上限切段、
 * 每段给什么校验值、回包后怎么判定缺段 / 乱序 / 篡改」是纯拓扑与哈希规则，不碰落盘、
 * 不碰 WebDAV、不读时钟，可在纯 JVM 下单测；本件不 import `android.*` / `androidx.*` /
 * `io.legado.app.ui.*` / `java.security` / `java.util.zip`（纯度闸 `check-core-purity.py`
 * 与任务书机械判红）。真实字节序列化、压缩、传输归接线层，本件只对已经摘出来的条目列表
 * 出「段列表 + 段校验值」并对回包段序与校验值出封闭结论，不写盘、不抛运行时异常。
 *
 * 〔口径冻结〕
 * - 段序号 1 起始，与条目下标不同源；条目按输入顺序装填，段内保序。
 * - 单段字节上限、最大分片数、FNV 常数与 hex 宽度全部集中在本件顶部定义，禁分支内散落魔法数。
 * - 单条目字节数超过单段上限时独占一段并标 [BackupSegment.oversizedSingle]，绝不把一条切成残片。
 * - 任何残缺 / 非法输入一律落封闭 [SegmentResult] / [VerifyResult] 失败分支；禁 `null`、
 *   禁静默降级、禁空白态；避让 / 超段 / 拒绝动作都在 notes 或结论字段里留痕，可回源核对。
 */
object BackupSegmenter {

    /**
     * 单段字节上限缺省值：4MB。
     *
     * 依据：规格切片未给备份分段字节数（见交付报告引文与兜底声明），按单段 4MB 兜底；
     * 上限集中此处定义，调用方可经 [segment] 的 segmentBytesLimit 覆盖，分支里不另写阈值。
     */
    const val DEFAULT_SEGMENT_BYTES_LIMIT: Long = 4L * 1024L * 1024L

    /**
     * 最大分片数缺省值：1024 段。
     *
     * 依据：规格切片未给分片上限，按 1024 段兜底，防止条目异常膨胀产出上千碎段；
     * 超过即落 [SegmentResult.OverShardLimit] 并回报需要的段数，不静默丢数据。
     */
    const val DEFAULT_MAX_SEGMENT_COUNT: Int = 1024

    /** FNV-1a 32 位初始偏移基线（FNV 规范常数；改动即历史备份段全部不可校验，禁调）。 */
    private const val FNV_OFFSET_BASIS: Long = 2166136261L

    /** FNV-1a 32 位质数（FNV 规范常数；改动即校验口径漂移，禁调）。 */
    private const val FNV_PRIME: Long = 16777619L

    /** 32 位掩码：FNV 乘 / 异或按低 32 位回绕，与无符号 32 位结果逐位一致。 */
    private const val MASK_32: Long = 0xFFFFFFFFL

    /** 校验值十六进制宽度：32 位 = 8 个 hex 字符，补零到固定宽度，禁宽窄不一。 */
    private const val CHECKSUM_HEX_WIDTH: Int = 8

    /**
     * 备份条目类别：书 / 章节 / 书签 / 批注 / 进度。
     *
     * 为什么枚举化：校验值与段留痕要按类别区分来源；用枚举而非裸字符串，类别拼错在编译期
     * 就能暴露，避免接线层传别名导致同类条目被算成两种东西。
     */
    enum class BackupEntryKind {
        /** 书籍本体条目。 */
        Book,

        /** 章节正文条目。 */
        Chapter,

        /** 书签条目。 */
        Bookmark,

        /** 画板 / 正文批注条目。 */
        Annotation,

        /** 阅读进度条目（bookId + chapterId + 字符偏移）。 */
        Progress,
    }

    /**
     * 待备份条目（不可变纯数据；切段函数只读它，不就地改字段）。
     *
     * @param kind 条目类别，见 [BackupEntryKind]。
     * @param label 条目回源名（书名 / 章节名 / 书签摘录等），仅用于留痕与校验值输入。
     * @param byteSize 预估字节量；负数落 [SegmentResult.InvalidEntry]，零字节合法可入段。
     */
    data class BackupEntry(
        val kind: BackupEntryKind,
        val label: String,
        val byteSize: Long,
    )

    /**
     * 切出的单个备份段。
     *
     * @param segmentNo 段序号，1 起始；与条目下标不同源，回包校验按它对齐。
     * @param entries 段内条目，保输入顺序；单段不跨条目切残片。
     * @param estimatedBytes 段预估字节量（段内各条目 byteSize 求和）。
     * @param checksum 段内容校验值：自实现 FNV-1a 32 位，转 8 位小写十六进制串。
     * @param oversizedSingle 段内仅一条且该条超过单段上限；true 表示它是被「单条超段」
     *   独占成段的，落盘 / 传输层需按超大单条单独处理，不能再按普通段合并。
     */
    data class BackupSegment(
        val segmentNo: Int,
        val entries: List<BackupEntry>,
        val estimatedBytes: Long,
        val checksum: String,
        val oversizedSingle: Boolean,
    )

    /**
     * 回包段（校验入参）：只带序号与收到的校验值，不带正文；正文比对由校验值代表。
     *
     * @param segmentNo 段序号；≤0 落 [VerifyResult.InvalidSequence]。
     * @param checksum 回包侧算出的校验值，与 [BackupSegment.checksum] 逐串比对。
     */
    data class ReceivedSegment(
        val segmentNo: Int,
        val checksum: String,
    )

    /**
     * 校验不符条目：序号 + 两侧校验值，便于回包层定位是哪一段、期望值与实收值各是什么。
     *
     * @param segmentNo 不符段序号。
     * @param expectedChecksum 切段时本地算出的校验值。
     * @param receivedChecksum 回包侧带来的校验值。
     */
    data class MismatchItem(
        val segmentNo: Int,
        val expectedChecksum: String,
        val receivedChecksum: String,
    )

    /**
     * 切段结果封闭结论：成功出段列表，或六类失败态互斥，禁 `null` 兜底。
     */
    sealed interface SegmentResult {

        /**
         * 切段成功：段列表按输入顺序排好，序号连续、字节量与校验值齐备。
         *
         * @param segments 段列表；段序号从 1 连续递增，段内条目保序不重叠。
         * @param notes 单条超段等留痕条目（中文短句，可直接展示核对）。
         */
        data class Segmented(
            val segments: List<BackupSegment>,
            val notes: List<String>,
        ) : SegmentResult

        /** 无数据：条目列表为空，无可切段内容；上层走空状态提示，不得解释为已切段。 */
        data class EmptyData(val reason: String) : SegmentResult

        /** 段上限非法：单段字节上限 ≤0，无法判定段界。 */
        data class InvalidSegmentLimit(val reason: String) : SegmentResult

        /** 分片上限非法：最大分片数 ≤0，无法判定是否超量。 */
        data class InvalidShardLimit(val reason: String) : SegmentResult

        /** 条目非法：存在字节量为负的条目；负字节不是合法体积，不按 0 静默兜底。 */
        data class InvalidEntry(val reason: String, val offendingLabels: List<String>) : SegmentResult

        /**
         * 超分片数：切出段数超过最大分片数，拒绝继续，防止碎段爆炸。
         *
         * @param neededSegments 按上限贪心切完实际需要的段数。
         * @param maxSegments 本次传入的分片上限。
         */
        data class OverShardLimit(
            val reason: String,
            val neededSegments: Int,
            val maxSegments: Int,
        ) : SegmentResult
    }

    /**
     * 校验结果封闭结论：完整，或六类异常态互斥，禁 `null`、禁静默降级。
     */
    sealed interface VerifyResult {

        /** 完整：期望段全部到齐、无重复、顺序正确、校验值逐一相符。 */
        data class Complete(val segmentCount: Int) : VerifyResult

        /** 段缺失：期望序号未在回包中出现；missing 按期望序号升序列出。 */
        data class MissingSegment(val missing: List<Int>) : VerifyResult

        /**
         * 段乱序：回包相邻两段出现首处逆序。
         *
         * @param firstInversion 首处逆序对（前一段序号, 后一段序号），前 > 后。
         * @param position 逆序在回包列表中的相邻下标位置（0 起始）。
         */
        data class OutOfOrder(val firstInversion: Pair<Int, Int>, val position: Int) : VerifyResult

        /** 校验不符：到齐且有序但校验值对不上；items 按回包顺序列出不符段与两侧值。 */
        data class CheckMismatch(val items: List<MismatchItem>) : VerifyResult

        /** 重复段：同一序号在回包中出现多次；duplicates 列出被重复的序号（升序）。 */
        data class DuplicateSegment(val duplicates: List<Int>) : VerifyResult

        /** 未知段：回包出现切段阶段从未产出的序号；unexpected 升序列出。 */
        data class UnexpectedSegment(val unexpected: List<Int>) : VerifyResult

        /** 序号非法：回包段序号 ≤0；offending 列出全部非法序号。 */
        data class InvalidSequence(val offending: List<Int>) : VerifyResult
    }

    /**
     * 切段主入口：按输入顺序贪心装填，单段不超字节上限，单条超上限独占一段。
     *
     * 校验顺序：空条目闸 → 段上限闸 → 分片上限闸 → 条目字节闸 → 贪心装填 → 段数超量闸 →
     * 逐段算校验值。本函数纯：不读时钟、不抛运行时异常、不就地改动入参列表；同输入两次结果一致。
     *
     * @param entries 待备份条目列表；空列表落 [SegmentResult.EmptyData]。
     * @param segmentBytesLimit 单段字节上限；≤0 落 [SegmentResult.InvalidSegmentLimit]。
     * @param maxSegments 最大分片数；≤0 落 [SegmentResult.InvalidShardLimit]。
     */
    fun segment(
        entries: List<BackupEntry>,
        segmentBytesLimit: Long = DEFAULT_SEGMENT_BYTES_LIMIT,
        maxSegments: Int = DEFAULT_MAX_SEGMENT_COUNT,
    ): SegmentResult {
        if (entries.isEmpty()) {
            return SegmentResult.EmptyData("无数据：条目列表为空，无可切段内容")
        }
        if (segmentBytesLimit <= 0) {
            return SegmentResult.InvalidSegmentLimit(
                "段上限非法：单段字节上限=$segmentBytesLimit，必须为正整数",
            )
        }
        if (maxSegments <= 0) {
            return SegmentResult.InvalidShardLimit(
                "分片上限非法：最大分片数=$maxSegments，必须为正整数",
            )
        }
        val offending = entries.filter { it.byteSize < 0 }
        if (offending.isNotEmpty()) {
            return SegmentResult.InvalidEntry(
                "条目非法：存在字节量为负的条目，体积不能为负",
                offending.map { it.label },
            )
        }

        val packed = pack(entries, segmentBytesLimit)
        if (packed.segments.size > maxSegments) {
            return SegmentResult.OverShardLimit(
                "超分片数：切出 ${packed.segments.size} 段，超过分片上限 $maxSegments，未静默丢弃任何条目",
                neededSegments = packed.segments.size,
                maxSegments = maxSegments,
            )
        }

        val segments = packed.segments.mapIndexed { index, group ->
            val oversized = group.size == 1 && group.first().byteSize > segmentBytesLimit
            BackupSegment(
                segmentNo = index + 1,
                entries = group,
                estimatedBytes = group.sumOf { it.byteSize },
                checksum = checksumOf(group),
                oversizedSingle = oversized,
            )
        }
        return SegmentResult.Segmented(segments, packed.notes)
    }

    /**
     * 校验主入口：拿切段产出的期望段与回包段逐一比对，出封闭结论。
     *
     * 判定顺序：序号合法闸 → 重复段闸 → 段缺失闸 → 段乱序闸 → 未知段闸 → 校验不符闸 → 完整。
     * 顺序即优先级：先结构后内容，任一闸命中即返回对应 sealed 分支，不混报、不降级。
     * 本函数纯：不读时钟、不抛异常；同输入两次结论一致。
     */
    fun verify(expected: List<BackupSegment>, received: List<ReceivedSegment>): VerifyResult {
        val invalid = received.filter { it.segmentNo <= 0 }.map { it.segmentNo }
        if (invalid.isNotEmpty()) {
            return VerifyResult.InvalidSequence(invalid)
        }

        val duplicates = received
            .groupingBy { it.segmentNo }
            .eachCount()
            .filterValues { it > 1 }
            .keys
            .sorted()
        if (duplicates.isNotEmpty()) {
            return VerifyResult.DuplicateSegment(duplicates)
        }

        val expectedNos = expected.map { it.segmentNo }
        val receivedNos = received.map { it.segmentNo }
        val missing = expectedNos.filter { it !in receivedNos }
        if (missing.isNotEmpty()) {
            return VerifyResult.MissingSegment(missing)
        }

        for (i in 0 until receivedNos.size - 1) {
            if (receivedNos[i] > receivedNos[i + 1]) {
                return VerifyResult.OutOfOrder(
                    firstInversion = receivedNos[i] to receivedNos[i + 1],
                    position = i,
                )
            }
        }

        val unexpected = receivedNos.filter { it !in expectedNos }.sorted()
        if (unexpected.isNotEmpty()) {
            return VerifyResult.UnexpectedSegment(unexpected)
        }

        val expectedByNo = expected.associateBy { it.segmentNo }
        val mismatches = received.mapNotNull { item ->
            val expectedSegment = expectedByNo[item.segmentNo] ?: return@mapNotNull null
            if (expectedSegment.checksum == item.checksum) {
                null
            } else {
                MismatchItem(
                    segmentNo = item.segmentNo,
                    expectedChecksum = expectedSegment.checksum,
                    receivedChecksum = item.checksum,
                )
            }
        }
        if (mismatches.isNotEmpty()) {
            return VerifyResult.CheckMismatch(mismatches)
        }

        return VerifyResult.Complete(received.size)
    }

    /** 贪心装填：当前段加不下就另起一段；单条超上限独占一段并留痕，不切残片。 */
    private fun pack(
        entries: List<BackupEntry>,
        segmentBytesLimit: Long,
    ): Packed {
        val groups = mutableListOf<MutableList<BackupEntry>>()
        val notes = mutableListOf<String>()
        var current = mutableListOf<BackupEntry>()
        var currentBytes = 0L

        for (entry in entries) {
            if (entry.byteSize > segmentBytesLimit) {
                if (current.isNotEmpty()) {
                    groups += current
                    current = mutableListOf()
                    currentBytes = 0L
                }
                groups += mutableListOf(entry)
                notes += "单条超段：条目「${entry.label}」${entry.byteSize} 字节超过单段上限 " +
                    "$segmentBytesLimit，独占一段，不切残片"
                continue
            }
            when {
                current.isEmpty() -> {
                    current += entry
                    currentBytes = entry.byteSize
                }
                currentBytes + entry.byteSize <= segmentBytesLimit -> {
                    current += entry
                    currentBytes += entry.byteSize
                }
                else -> {
                    groups += current
                    current = mutableListOf(entry)
                    currentBytes = entry.byteSize
                }
            }
        }
        if (current.isNotEmpty()) {
            groups += current
        }
        return Packed(groups, notes)
    }

    /** 段校验值：段内条目描述串逐条 FNV-1a 32，转 8 位小写十六进制。 */
    private fun checksumOf(entries: List<BackupEntry>): String {
        val payload = entries.joinToString("\n") { "${it.kind.name}|${it.label}|${it.byteSize}" }
        return fnv1a32Hex(payload)
    }

    /**
     * FNV-1a 32 位哈希：逐字符异或再乘质数，低 32 位回绕；自实现以保证跨平台 / 跨版本稳定，
     * 不用平台 `hashCode`（它跨实现不保证稳定）。
     */
    private fun fnv1a32Hex(text: String): String {
        var hash = FNV_OFFSET_BASIS
        for (ch in text) {
            hash = (hash xor ch.code.toLong()) * FNV_PRIME
            hash = hash and MASK_32
        }
        return hash.toString(16).padStart(CHECKSUM_HEX_WIDTH, '0').lowercase()
    }

    /** 装填中间产物：段内条目组 + 留痕条目；不对外暴露，仅切段内部传递。 */
    private data class Packed(
        val segments: List<List<BackupEntry>>,
        val notes: List<String>,
    )
}
