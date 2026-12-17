package io.legado.app.help.audio.bgm

/**
 * D26 推演 BGM 五段资产 · 时长 / 来源台账（纯 JVM 数据，不触达 Android API 与音频硬件）。
 *
 * 时长来自 `data_scripts/parse-bgm-ogg-duration.py` 离线解析入库 OGG（Vorbis 头采样率 +
 * 末页 granulePosition）：2026-12-18 复测五段各 11.40s、合计 57.0s（<60s 红线，判据
 * docs/落文-规格切片/切片-22-推演BGM.md:79）。素材重新生成后必须重跑脚本对账，时长不许
 * 手抄第二份。
 *
 * 来源按仓内已有登记记录落档，不编造作者 / 外部链接：五段计划为「自编 MIDI → 对应乐器
 * 采样合成」，采样音源候选全公版 / CC0（VSCO Community、FreePats、MuseScore 公版 MIDI
 * 导出，切片-22:45）；不用完整古人录音。文件级合成链路在 main 基线未登记，各段标
 * [Entry.needsSource] = true 待补登；CC0 来源表本体仍待建（docs/路线-D26-推演BGM.md:292），
 * 条目号位归 [BgmAssetRegistry] 口径，本账只记「出处是否在册、来源字段是否齐全」。
 */
object BgmAssetLedger {

    /** 五段总时长红线（秒）：判据 22-7④「五段资产总时长 <60s」。 */
    const val LIMIT_SECONDS: Double = 60.0

    /** 五段共用出处口径（仓内计划 + 公版/CC0 候选采样音源；文件级链路未登记）。 */
    private const val SOURCE_ATTRIBUTION: String =
        "仓内登记来源计划：自编 MIDI → 对应乐器采样合成；采样音源候选全公版/CC0（VSCO Community 管弦乐采样、FreePats 中国民乐采样、MuseScore 公版 MIDI 导出，切片-22:45）；不用完整古人录音。文件级合成链路、作者与外部链接在 main 基线未登记。"

    /** 五段共用落档路径；逐段片段表行号在各条目追加。 */
    private val COMMON_ARCHIVE_PATHS: List<String> = listOf(
        "docs/落文-BGM资产清单-占位.json",
        "docs/路线-D26-推演BGM.md:130-137",
    )

    /** 待补备注：文件级合成链路未随资产入库，补登脚本 / 实测表后复核。 */
    private const val NOTE_PENDING_SOURCE: String =
        "文件级合成链路未随资产入库；补登生成脚本 / 实测表后复核时长与出处。"

    /** 单段台账条目。键位见 [BgmAssetKeys]，文件名与 [BgmAssetRegistry.assetPath] 同源推导。 */
    data class Entry(
        val assetKey: String,
        val fileName: String,
        val durationSeconds: Double?,
        val sampleRateHz: Int?,
        val sourcePlan: String,
        val sourceAttribution: String,
        val sourceArchivePaths: List<String>,
        val needsSource: Boolean,
        val note: String = "",
    ) {
        /** 时长已解析且为正；待核段不算合规时长，不按 0 放行。 */
        val durationVerified: Boolean
            get() = durationSeconds != null && durationSeconds > 0.0

        /** 来源字段是否齐全：文件名 / 出处 / 落档路径均非空。 */
        val sourceComplete: Boolean
            get() = fileName.isNotBlank() &&
                sourceAttribution.isNotBlank() &&
                sourceArchivePaths.isNotEmpty()
    }

    /** 五段台账全表；顺序与 [BgmAssetKeys.ALL] 一致，只追加既有键，不改名。 */
    val ENTRIES: List<Entry> = listOf(
        Entry(
            assetKey = BgmAssetKeys.DRUM_BASS,
            fileName = "drum_bass.ogg",
            durationSeconds = 11.4,
            sampleRateHz = 32000,
            sourcePlan = "自编 MIDI → 太鼓音色采样合成",
            sourceAttribution = SOURCE_ATTRIBUTION,
            sourceArchivePaths = COMMON_ARCHIVE_PATHS + "docs/落文-规格切片/切片-22-推演BGM.md:39",
            needsSource = true,
            note = NOTE_PENDING_SOURCE,
        ),
        Entry(
            assetKey = BgmAssetKeys.PIPA_SCRATCH,
            fileName = "pipa_scratch.ogg",
            durationSeconds = 11.4,
            sampleRateHz = 32000,
            sourcePlan = "自编 MIDI → 琵琶采样合成",
            sourceAttribution = SOURCE_ATTRIBUTION,
            sourceArchivePaths = COMMON_ARCHIVE_PATHS + "docs/落文-规格切片/切片-22-推演BGM.md:40",
            needsSource = true,
            note = NOTE_PENDING_SOURCE,
        ),
        Entry(
            assetKey = BgmAssetKeys.XIAO_ECHO,
            fileName = "xiao_echo.ogg",
            durationSeconds = 11.4,
            sampleRateHz = 32000,
            sourcePlan = "自编 MIDI → 箫采样合成",
            sourceAttribution = SOURCE_ATTRIBUTION,
            sourceArchivePaths = COMMON_ARCHIVE_PATHS + "docs/落文-规格切片/切片-22-推演BGM.md:41",
            needsSource = true,
            note = NOTE_PENDING_SOURCE,
        ),
        Entry(
            assetKey = BgmAssetKeys.ERHU_SHORT_BOW,
            fileName = "erhu_short_bow.ogg",
            durationSeconds = 11.4,
            sampleRateHz = 32000,
            sourcePlan = "自编 MIDI → 二胡采样合成",
            sourceAttribution = SOURCE_ATTRIBUTION,
            sourceArchivePaths = COMMON_ARCHIVE_PATHS + "docs/落文-规格切片/切片-22-推演BGM.md:42",
            needsSource = true,
            note = NOTE_PENDING_SOURCE,
        ),
        Entry(
            assetKey = BgmAssetKeys.CELLO_PIZZICATO,
            fileName = "cello_pizzicato.ogg",
            durationSeconds = 11.4,
            sampleRateHz = 32000,
            sourcePlan = "自编 MIDI → 弦乐采样合成",
            sourceAttribution = SOURCE_ATTRIBUTION,
            sourceArchivePaths = COMMON_ARCHIVE_PATHS + "docs/落文-规格切片/切片-22-推演BGM.md:43",
            needsSource = true,
            note = NOTE_PENDING_SOURCE,
        ),
    )

    /**
     * 台账校验结果：超线 / 待核 / 零时长 / 来源缺字段 / 缺出处逐条可诊断。
     * [totalSeconds] 已解析段求和；待核段不计入（不按 0 放行）。
     */
    data class Validation(
        val totalSeconds: Double,
        val unverified: List<Entry>,
        val nonPositive: List<Entry>,
        val incompleteSource: List<Entry>,
        val missingSource: List<Entry>,
    ) {
        /** 合计是否在红线内（仅时长维度；待核段单列，不混入求和）。 */
        val withinDurationLimit: Boolean
            get() = totalSeconds < LIMIT_SECONDS

        /** 台账整体合规：在红线内、无待核 / 零时长、来源字段齐全、无缺出处条目。 */
        val isCompliant: Boolean
            get() = withinDurationLimit &&
                unverified.isEmpty() &&
                nonPositive.isEmpty() &&
                incompleteSource.isEmpty() &&
                missingSource.isEmpty()

        /** 诊断文本清单：每条点名段名与问题，供告警 / 验收逐条回源。 */
        val problems: List<String>
            get() {
                val out = mutableListOf<String>()
                if (!withinDurationLimit) {
                    out += "BGM 五段合计 ${totalSeconds}s ≥ ${LIMIT_SECONDS}s 红线"
                }
                unverified.forEach {
                    out += "段 ${it.fileName}（${it.assetKey}）时长待核：OGG 未解析出有效时长"
                }
                nonPositive.forEach {
                    out += "段 ${it.fileName}（${it.assetKey}）时长非正：${it.durationSeconds}s"
                }
                incompleteSource.forEach {
                    out += "段 ${it.fileName}（${it.assetKey}）来源字段缺项"
                }
                missingSource.forEach {
                    out += "段 ${it.fileName}（${it.assetKey}）出处未在册，待补登"
                }
                return out
            }
    }

    /** 已解析段时长求和；待核段不计入（不按 0 放行）。 */
    fun totalDurationSeconds(): Double =
        ENTRIES.sumOf { it.durationSeconds ?: 0.0 }

    /** 台账校验：合计 <60s、逐段非零或待核、来源字段齐全、缺出处单列。 */
    fun validate(): Validation {
        val unverified = ENTRIES.filter { it.durationSeconds == null }
        val nonPositive = ENTRIES.filter { it.durationSeconds != null && it.durationSeconds <= 0.0 }
        val incompleteSource = ENTRIES.filter { !it.sourceComplete }
        val missingSource = ENTRIES.filter { it.needsSource }
        return Validation(
            totalSeconds = totalDurationSeconds(),
            unverified = unverified,
            nonPositive = nonPositive,
            incompleteSource = incompleteSource,
            missingSource = missingSource,
        )
    }
}
