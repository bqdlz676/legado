package io.legado.app.core.text.layout.indexrow

/** 索引层级：全书头 / 卷头 / 章。未知层级回落 [CHAPTER] 并标 assumed。 */
enum class RowLevel { WORK, VOLUME, CHAPTER }

/**
 * 索引项：id / title / prefix / volumeId / level 与留痕标记。
 *
 * 〔口径〕title 空白判 [invalid]，空章名不进索引；prefix 为「第X回」这类前缀，可空；
 * level 入参不在三类内判 [invalid]、回落 CHAPTER 标 [assumed]；volumeId 为空的 CHAPTER
 * 标 [orphanVolume]，无卷可归、单独成组。坏项不抛，原样留存供统计对账。
 *
 * @property id 索引项稳定标识；反查按它落组。
 * @property title 章名原文（未拆栏，拆栏归 Split）。
 * @property prefix 入参声明的前缀（「第一回」等），可空；未声明为 null。
 * @property volumeId 所属卷标识；null 与空白串同判无卷。
 * @property level 落定层级。
 * @property invalid 章名为空白，或层级入参未知。
 * @property assumed 层级入参未知，回落 CHAPTER。
 * @property orphanVolume CHAPTER 且无卷可归。
 */
data class Entry(
    val id: String,
    val title: String,
    val prefix: String?,
    val volumeId: String?,
    val level: RowLevel,
    val invalid: Boolean,
    val assumed: Boolean,
    val orphanVolume: Boolean,
) {

    companion object {

        /**
         * 由入参口径构造索引项。
         *
         * @param id 稳定标识；反查按它落组。
         * @param title 章名；空白判 invalid 且不进索引。
         * @param prefix 声明前缀，可空。
         * @param volumeId 所属卷，可空。
         * @param levelRaw 层级原文；WORK/VOLUME/CHAPTER 之外未知，回落 CHAPTER 标 assumed。
         */
        fun of(
            id: String,
            title: String,
            prefix: String? = null,
            volumeId: String? = null,
            levelRaw: String? = null,
        ): Entry {
            val blankTitle = title.isBlank()
            val (level, assumed) = parseLevel(levelRaw)
            val orphan = !blankTitle && level == RowLevel.CHAPTER && volumeId.isNullOrBlank()
            return Entry(
                id = id,
                title = title,
                prefix = prefix,
                volumeId = volumeId,
                level = level,
                invalid = blankTitle || assumed,
                assumed = assumed,
                orphanVolume = orphan,
            )
        }

        /** 层级原文归一；未知一律回落 CHAPTER，assumed 留痕。 */
        private fun parseLevel(raw: String?): Pair<RowLevel, Boolean> {
            return when (raw?.trim()?.uppercase()) {
                "WORK" -> RowLevel.WORK to false
                "VOLUME" -> RowLevel.VOLUME to false
                "CHAPTER" -> RowLevel.CHAPTER to false
                else -> RowLevel.CHAPTER to true
            }
        }
    }
}
