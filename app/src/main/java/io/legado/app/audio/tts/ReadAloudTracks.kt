package io.legado.app.audio.tts

/**
 * 朗读多轨（AUDIO-TTS-01）：原文 / 译文 / 注释三条轨的纯 JVM 模型。
 *
 * 〔规格口径〕朗读可按轨读原文、译文、注释；同一章内轨数有上限（[MAX_TRACKS] = 3），
 * 超出上限的轨不进入可播集，并给出上限提示；轨与句段下标同口径（UTF-16 半开区间）。
 *
 * 〔边界〕工厂 [create] 做校验：空轨列表、重复轨类、非法区间都拒绝，返回失败原因文案，
 * 不抛异常；壳层面板按返回结果渲染上限提示与可播轨列表。
 */
enum class ReadAloudTrackKind {
    /** 原文轨。 */
    ORIGINAL,

    /** 译文轨。 */
    TRANSLATION,

    /** 注释轨。 */
    NOTE,
}

/**
 * 单条朗读轨。
 *
 * @param kind 轨类别。
 * @param text 轨内文本原样切片。
 * @param charStart 句首 UTF-16 下标（含）。
 * @param charEnd 句尾 UTF-16 下标（不含）。
 */
data class ReadAloudTrack(
    val kind: ReadAloudTrackKind,
    val text: String,
    val charStart: Int,
    val charEnd: Int,
) {
    init {
        require(charStart >= 0) { "轨首下标不能为负: $charStart" }
        require(charEnd > charStart) { "轨尾下标必须大于轨首: [$charStart, $charEnd)" }
        require(text.length == charEnd - charStart) { "切片长度与区间不一致: $text" }
    }

    /** 轨类展示名。 */
    val label: String
        get() = when (kind) {
            ReadAloudTrackKind.ORIGINAL -> "原文"
            ReadAloudTrackKind.TRANSLATION -> "译文"
            ReadAloudTrackKind.NOTE -> "注释"
        }
}

/**
 * 一章朗读轨集合。
 *
 * @param chapterUrl 所属章节标识，回执与高亮按它归位。
 * @param tracks 已校验通过的轨列表。
 * @param maxTracks 可播轨上限；默认 [MAX_TRACKS]。
 */
class ReadAloudTrackSet private constructor(
    val chapterUrl: String,
    val tracks: List<ReadAloudTrack>,
    val maxTracks: Int,
    overflowCount: Int = 0,
) {

    /** 当前可播轨下标，默认 0（原文轨）。 */
    var activeIndex: Int = 0
        private set

    /** 超出上限被截断的轨数；0 表示未触上限。由工厂按截断前总数传入，不能用已截断列表反推。 */
    val overflow: Int = overflowCount.coerceAtLeast(0)

    /** 当前可播轨；无可播轨返回 null。 */
    fun activeTrack(): ReadAloudTrack? = tracks.getOrNull(activeIndex)

    /** 切换可播轨；下标越界返回 false。 */
    fun select(index: Int): Boolean {
        if (index < 0 || index >= tracks.size) return false
        activeIndex = index
        return true
    }

    /** 上限提示文案；未触上限返回 null。 */
    val overflowHint: String?
        get() = if (overflow > 0) {
            "最多朗读 $maxTracks 条轨（原文 / 译文 / 注释），其余 $overflow 条暂不朗读"
        } else {
            null
        }

    companion object {
        /** 朗读轨上限：原文 / 译文 / 注释。 */
        const val MAX_TRACKS: Int = 3

        /**
         * 工厂校验并构造轨集合；失败返回带原因文案的 [Result]。
         *
         * 校验项：轨列表非空；轨类不重复；区间合法；轨数不超出上限时全部进入可播集，
         * 超出上限时只保留前 [MAX_TRACKS] 条并记 overflow。
         */
        fun create(
            chapterUrl: String,
            tracks: List<ReadAloudTrack>,
            maxTracks: Int = MAX_TRACKS,
        ): Result<ReadAloudTrackSet> {
            if (chapterUrl.isBlank()) {
                return Result.failure(IllegalArgumentException("章节标识不能为空"))
            }
            if (tracks.isEmpty()) {
                return Result.failure(IllegalArgumentException("朗读轨列表为空"))
            }
            val kinds = tracks.map { it.kind }
            if (kinds.toSet().size != kinds.size) {
                return Result.failure(IllegalArgumentException("轨类重复，同一章不得挂两条同类轨"))
            }
            val overflowCount = (tracks.size - maxTracks).coerceAtLeast(0)
            val kept = tracks.take(maxTracks)
            val set = ReadAloudTrackSet(chapterUrl, kept, maxTracks, overflowCount)
            return Result.success(set)
        }
    }
}
