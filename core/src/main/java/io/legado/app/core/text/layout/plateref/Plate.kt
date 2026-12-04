package io.legado.app.core.text.layout.plateref

/** 图版种类：地图、年表、世系图、其他；外部未知串兜底归入 [OTHER]。 */
enum class PlateKind { MAP, TIMELINE, GENEALOGY, OTHER }

/**
 * 图版：正文可跳转的一张地图 / 年表 / 世系图。
 *
 * 〔分工口径〕本层只登记图版身份与所在页序，不画版图、不查地理或谱系数据；
 * 题注供上层展示与歧义消歧，版面几何归图框层另单接。
 *
 * @property plateId 图版稳定键；空串判 [invalid]，空图版不参与索引。
 * @property kind 图版种类；未知外部串归 [PlateKind.OTHER] 并由 [assumed] 标记。
 * @property pageIndex 图版所在页序；<0 判 [invalid]，空图版不参与索引。
 * @property caption 图版题注，可空。
 * @property assumed 种类由未知串兜底归入 OTHER；种类不可信，只按占位图版用。
 */
data class Plate(
    val plateId: String,
    val kind: PlateKind,
    val pageIndex: Int,
    val caption: String = "",
    val assumed: Boolean = false,
) {

    /** 空键、负页序或种类兜底：图版落不到可信版面上，索引层不收。 */
    val invalid: Boolean get() = plateId.isEmpty() || pageIndex < 0 || assumed

    companion object {

        /**
         * 按外部原始种类串解析图版；未知串归 OTHER 并标 assumed / invalid。
         *
         * 为什么兜底不抛：上游数据源种类词表不全是常态，宁可占位挂起，
         * 不让一个坏词表打断整条图版索引；处置权留给上层补词表。
         */
        fun parse(rawKind: String, plateId: String, pageIndex: Int, caption: String = ""): Plate {
            val normalized = rawKind.trim().uppercase()
            val kind = when (normalized) {
                "MAP" -> PlateKind.MAP
                "TIMELINE" -> PlateKind.TIMELINE
                "GENEALOGY" -> PlateKind.GENEALOGY
                "OTHER" -> PlateKind.OTHER
                else -> PlateKind.OTHER
            }
            val assumed = kind == PlateKind.OTHER && normalized != "OTHER"
            return Plate(plateId, kind, pageIndex, caption, assumed)
        }
    }
}
