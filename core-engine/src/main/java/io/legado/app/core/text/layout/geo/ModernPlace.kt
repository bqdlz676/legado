package io.legado.app.core.text.layout.geo

/**
 * 地名级别：古制政区（州 / 郡 / 县）、城邑、山水、不明。
 *
 * 〔口径〕级别只作「同类相重」的判据，不映射上下级隶属（州辖县是另一套拓扑，归地图层）；
 * 双方任一方为 [UNKNOWN] 都不构成级别相合，避免用「不明」去攀附确定级别。
 */
enum class PlaceLevel {
    ZHOU,
    JUN,
    XIAN,
    CHENG,
    SHANSHUI,
    UNKNOWN,
}

/**
 * 今地名候选：旧地名对照到的现代地点（附历史通行年代区间）。
 *
 * 〔坐标口径〕[lat] / [lon] 可为 null；本件坐标不参与分值，仅随结果带出供后续地图层就近排布，
 * 坐标缺失不得抛、不得折算成 0 度误判落点。
 *
 * @property name 今地名规范名。
 * @property lat 纬度，无坐标为 null。
 * @property lon 经度，无坐标为 null。
 * @property level 行政 / 地貌级别。
 * @property province 所属上级省名；上下文同名区分用。
 * @property district 所属上级区县名；上下文同名区分用。
 * @property aliases 别名 / 旧称清单；规范名自身不重复列入。
 * @property dynastyLabel 归属朝代标签，与 [PlaceMention.dynasty] 对照。
 * @property eraStart 历史通行年代区间起（公历年，前为负），无记录为 null。
 * @property eraEnd 历史通行年代区间止；与 [eraStart] 同存同缺。
 */
data class ModernPlace(
    val name: String,
    val lat: Double?,
    val lon: Double?,
    val level: PlaceLevel,
    val province: String,
    val district: String,
    val aliases: List<String> = emptyList(),
    val dynastyLabel: String? = null,
    val eraStart: Int? = null,
    val eraEnd: Int? = null,
)
