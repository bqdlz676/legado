package io.legado.app.core.sky.anomaly.mansion

/**
 * 二十八宿目录纯数据（批号 W617 · 星空异象面补强）。
 *
 * 纯 JVM 纯函数：不读时钟、不联网、不引日期库、不做 IO；角度一律规范到 [0, 360)。
 * 本件与既有 `core/sky/TwentyEightMansions` 并存作对照组，不删不改既有件。
 *
 * 〔口径冻结〕
 * - 宿序：角亢氐房心尾箕 / 斗牛女虚危室壁 / 奎娄胃昴毕觜参 / 井鬼柳星张翼轸，共 28 宿。
 * - 区间左闭右开 [startDeg, endDeg)：压在起度上归属本宿；末宿收尾于 360°，不另出 360 重复段。
 * - 距度为等分兜底 360/28：古法宿距度数值本层不擅自编造，一期只做环带定性归属。
 */

/** 四方七宿分组：东方苍龙 / 北方玄武 / 西方白虎 / 南方朱雀。 */
enum class MansionQuadrant(val label: String) {
    /** 东方苍龙七宿：角亢氐房心尾箕。 */
    AZURE_DRAGON("东方苍龙七宿"),

    /** 北方玄武七宿：斗牛女虚危室壁。 */
    BLACK_TORTOISE("北方玄武七宿"),

    /** 西方白虎七宿：奎娄胃昴毕觜参。 */
    WHITE_TIGER("西方白虎七宿"),

    /** 南方朱雀七宿：井鬼柳星张翼轸。 */
    VERMILION_BIRD("南方朱雀七宿"),
}

/**
 * 一宿条目（不可变纯数据）。
 *
 * @param code 宿名拼音代码（稳定标识，不随展示文案漂移）。
 * @param name 宿名（逐字含「宿」字）。
 * @param quadrant 四方分组。
 * @param startDeg 起度（含，黄经度，∈ [0,360)）。
 * @param endDeg 止度（不含，黄经度；末宿为 360°）。
 */
data class AnomalyMansion(
    val code: String,
    val name: String,
    val quadrant: MansionQuadrant,
    val startDeg: Double,
    val endDeg: Double,
)

/** 宿表与区间常量单一来源；纯函数，阈值集中此处供单测逐例核对。 */
object MansionCatalog {

    /** 整圈黄经（度）。 */
    const val FULL_CIRCLE_DEG: Double = 360.0

    /** 二十八宿数目。 */
    const val MANSION_COUNT: Int = 28

    /** 等分兜底单宿距度：360 / 28；日后考订古法距度只替换本表 span 口径。 */
    val EQUAL_SPAN_DEG: Double = FULL_CIRCLE_DEG / MANSION_COUNT

    /** 内置宿表：顺序与分组逐字固定；区间由等分距度累加而成，末段收尾 360°。 */
    val TABLE: List<AnomalyMansion> = buildTable()

    private fun buildTable(): List<AnomalyMansion> {
        // 名称与分组同位对齐：每组七宿，先东、次北、次西、后南。
        val entries: List<Pair<Pair<String, String>, MansionQuadrant>> = listOf(
            "jiao" to "角宿" to MansionQuadrant.AZURE_DRAGON,
            "kang" to "亢宿" to MansionQuadrant.AZURE_DRAGON,
            "di" to "氐宿" to MansionQuadrant.AZURE_DRAGON,
            "fang" to "房宿" to MansionQuadrant.AZURE_DRAGON,
            "xin" to "心宿" to MansionQuadrant.AZURE_DRAGON,
            "wei" to "尾宿" to MansionQuadrant.AZURE_DRAGON,
            "ji" to "箕宿" to MansionQuadrant.AZURE_DRAGON,
            "dou" to "斗宿" to MansionQuadrant.BLACK_TORTOISE,
            "niu" to "牛宿" to MansionQuadrant.BLACK_TORTOISE,
            "nv" to "女宿" to MansionQuadrant.BLACK_TORTOISE,
            "xu" to "虚宿" to MansionQuadrant.BLACK_TORTOISE,
            "wei2" to "危宿" to MansionQuadrant.BLACK_TORTOISE,
            "shi" to "室宿" to MansionQuadrant.BLACK_TORTOISE,
            "bi" to "壁宿" to MansionQuadrant.BLACK_TORTOISE,
            "kui" to "奎宿" to MansionQuadrant.WHITE_TIGER,
            "lou" to "娄宿" to MansionQuadrant.WHITE_TIGER,
            "wei3" to "胃宿" to MansionQuadrant.WHITE_TIGER,
            "mao" to "昴宿" to MansionQuadrant.WHITE_TIGER,
            "bi2" to "毕宿" to MansionQuadrant.WHITE_TIGER,
            "zi" to "觜宿" to MansionQuadrant.WHITE_TIGER,
            "shen" to "参宿" to MansionQuadrant.WHITE_TIGER,
            "jing" to "井宿" to MansionQuadrant.VERMILION_BIRD,
            "gui" to "鬼宿" to MansionQuadrant.VERMILION_BIRD,
            "liu" to "柳宿" to MansionQuadrant.VERMILION_BIRD,
            "xing" to "星宿" to MansionQuadrant.VERMILION_BIRD,
            "zhang" to "张宿" to MansionQuadrant.VERMILION_BIRD,
            "yi" to "翼宿" to MansionQuadrant.VERMILION_BIRD,
            "zhen" to "轸宿" to MansionQuadrant.VERMILION_BIRD,
        )
        return entries.mapIndexed { index, pair ->
            val codeName = pair.first
            val quadrant = pair.second
            val start = index * EQUAL_SPAN_DEG
            // 末宿止度对齐整圈 360°，避免浮点累加把收尾度压到 359.999…。
            val end = if (index == entries.lastIndex) FULL_CIRCLE_DEG else (index + 1) * EQUAL_SPAN_DEG
            AnomalyMansion(codeName.first, codeName.second, quadrant, start, end)
        }
    }

    /** 按稳定序 0-based 取宿；越界返回 null，交上层落兜底分支，不抛异常。 */
    fun byIndex(index: Int, table: List<AnomalyMansion> = TABLE): AnomalyMansion? =
        table.getOrNull(index)

    /** 角度比较容差（度）：压界判定共用，吸收浮点噪声。 */
    const val EPS_DEG: Double = 1.0e-9
}
