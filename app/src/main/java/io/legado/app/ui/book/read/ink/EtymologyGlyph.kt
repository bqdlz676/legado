package io.legado.app.ui.book.read.ink

/**
 * 字源演变五字形（规格切片-04 §6 字源栏）。
 *
 * 时代序列固定：甲骨文 → 金文 → 小篆 → 隶书 → 楷书，顺序铁律不可调换；
 * 每字形存 SVG path 字符串（`<path d="M..." />` 的 d 载荷），不存位图。
 *
 * 本文件为纯 Kotlin 契约层：不引 Android / Compose / 字典单例，可进离线 JVM 单测。
 */
internal enum class EtymologyEra(
    /** 时代短名（槽位主标）。 */
    val shortName: String,
    /** 时代标注（槽位底注，对齐规格原文：甲骨文·商 / 金文·西周 / 小篆·《说文》 / 隶书·汉 / 楷书）。 */
    val note: String,
) {
    ORACLE("甲骨文", "甲骨文·商"),
    BRONZE("金文", "金文·西周"),
    SEAL("小篆", "小篆·《说文》"),
    CLERICAL("隶书", "隶书·汉"),
    REGULAR("楷书", "楷书");

    internal companion object {
        /** 五时代固定顺序（契约单源；UI 竖排与回放序列都取此表）。 */
        val ORDER: List<EtymologyEra> = entries.toList()
    }
}

/**
 * 单个时代字形的纯数据模型。
 *
 * @param era 时代枚举；决定槽位次序与底注。
 * @param svgPath SVG path 的 d 载荷；空串表示该时代暂无路径，UI 落占位字形，不崩不白屏。
 */
internal data class EtymologyGlyph(
    val era: EtymologyEra,
    val svgPath: String,
) {
    /** 时代底注（转发 [EtymologyEra.note]，渲染层不直接碰枚举字段）。 */
    val eraNote: String get() = era.note
}

/**
 * 字源数据出口（纯接口，平台无关；测试可注入桩实现覆盖空表 / 坏数据边界）。
 *
 * 为什么走接口：真实字形库（字源网 / 《说文》截形）灌库属后续单，现阶段生产持占位出口，
 * 装配与渲染层不直连字典单例，换出口不改 UI。
 */
internal interface EtymologySource {
    /** 按字头取五时代字形；无字形数据返回空列表，不猜、不编字形。 */
    fun glyphsOf(token: String): List<EtymologyGlyph>
}

/** 兜底文案：无字形数据时全屏页与 Sheet 入口共用，单源。 */
internal const val ETYMOLOGY_EMPTY_TEXT: String = "暂无字源"

/** 生产占位出口：灌库属后续单，现阶段恒返空表，UI 走兜底文案，不直连字典 / 资产。 */
internal object EmptyEtymologySource : EtymologySource {
    override fun glyphsOf(token: String): List<EtymologyGlyph> = emptyList()
}

/**
 * 装配字源字形（纯 JVM 可测）：取值包 [runCatching]，失败 / 空载按空表处理，
 * 不把异常抛进渲染层；路径空白的时代由 UI 落占位字形，槽位不空。
 */
internal fun assembleEtymology(source: EtymologySource, token: String): List<EtymologyGlyph> =
    runCatching { source.glyphsOf(token.trim()) }.getOrElse { emptyList() }
