package io.legado.app.help.bubble

import io.legado.app.help.chrono.Chronology
import io.legado.app.ui.map.globe.astro.cosmo.Jieqi
import io.legado.app.ui.map.globe.astro.cosmo.Wuxing
import io.legado.app.ui.map.globe.astro.cosmo.Yueling

/**
 * 切片-27 缺口 27-8 · 阅读侧国学宇宙观多字词识别器（纯 JVM 内核，不触达 Android / Compose）。
 *
 * 五类白名单整词：节气 / 月令 / 干支 / 星宿 / 五行；单字不命中（冲突 8）；最长匹配优先（4→2 词窗）。
 * 节气名 / 月次名 / 德行派生自 [Jieqi] / [Yueling] / [Wuxing] 既有表，不复制第二份；
 * 干支合法性复用 [Chronology.ganzhiIndex]（六十甲子闭合校验，错配如「甲丑」不命中），不重抄六十甲子表。
 */
enum class CosmoCategory(
    /** 卡面类别标签（中文原文字面值）。 */
    val label: String,
    /** `Action.OpenArtifact.type` 自由串；分发层按此前缀分流道相路由，不改冻结五子类 Action。 */
    val cosmoType: String,
) {
    JIEQI("节气", "cosmo-jieqi"),
    YUELING("月令", "cosmo-yueling"),
    GANZHI("干支", "cosmo-ganzhi"),
    XIUXIU("星宿", "cosmo-xiuxiu"),
    WUXING("五行", "cosmo-wuxing"),
}

/** 一次命中：[token] 整词原文，[category] 五类之一；纯标量，不持 Provider / Context 引用。 */
data class CosmoHit(val token: String, val category: CosmoCategory)

object CosmoTermRecognizer {

    /** 词窗上限：盛德短语「盛德在木」4 字；其余词条均 2 字。 */
    private const val MAX_LEN = 4

    /** 二十四节气名（唯一源 [Jieqi.JIEQI_TABLE]）。 */
    private val JIEQI_NAMES: Set<String> = Jieqi.JIEQI_TABLE.map { it.name }.toSet()

    /** 十二月次名（唯一源 [Yueling.YUELING_TABLE]）。 */
    private val YUELING_NAMES: Set<String> = Yueling.YUELING_TABLE.map { it.monthName }.toSet()

    /** 二十八宿两名形（角宿…轸宿；源 `assets/astro/asterisms.csv:5-32`，仓内无 Kotlin 宿名常量）。 */
    private val XIUXIU_NAMES: Set<String> = setOf(
        "角宿", "亢宿", "氐宿", "房宿", "心宿", "尾宿", "箕宿",
        "斗宿", "牛宿", "女宿", "虚宿", "危宿", "室宿", "壁宿",
        "奎宿", "娄宿", "胃宿", "昴宿", "毕宿", "觜宿", "参宿",
        "井宿", "鬼宿", "柳宿", "星宿", "张宿", "翼宿", "轸宿",
    )

    /**
     * 五行多字词：总称「五行」+ 洪范五德 + 月令「盛德在X」；五单字刻意不入表
     * （冲突 8：高频常用字全局高亮会误中河水 / 火灾 / 木材 / 金属 / 土地）。
     */
    private val WUXING_TERMS: Set<String> = buildSet {
        add("五行")
        Wuxing.Wuxing.values().forEach { element ->
            add(element.virtue)
            // 盛德短语只取《月令》木/火/金/水四段原文；中央土段无「盛德在土」原句，不造词。
            if (element.element != "土") add("盛德在${element.element}")
        }
    }

    /** 整词识别；单字 / 普通词 / 干支错配返回 null，不凭字形猜身份。 */
    fun recognize(token: String): CosmoHit? {
        val clean = BubbleSupport.cleanToken(token)
        // 单字闸门：五类词条最短 2 字，长度不足直接不命中，机制上挡掉单字高亮。
        if (clean.length < 2) return null
        return when {
            clean in JIEQI_NAMES -> CosmoHit(clean, CosmoCategory.JIEQI)
            clean in YUELING_NAMES -> CosmoHit(clean, CosmoCategory.YUELING)
            clean in XIUXIU_NAMES -> CosmoHit(clean, CosmoCategory.XIUXIU)
            clean in WUXING_TERMS -> CosmoHit(clean, CosmoCategory.WUXING)
            Chronology.ganzhiIndex(clean) != null -> CosmoHit(clean, CosmoCategory.GANZHI)
            else -> null
        }
    }

    /** 段落位置命中：以 [pos] 为中心最长词优先（[BubbleSupport.windows] 4→2 降序），首命中即返回。 */
    fun matchAt(paragraph: String, pos: Int): CosmoHit? {
        if (paragraph.isEmpty() || pos !in paragraph.indices) return null
        if (!BubbleSupport.isHan(paragraph[pos])) return null
        for (span in BubbleSupport.windows(paragraph, pos, MAX_LEN)) {
            if (span.length < 2) continue
            recognize(span.token)?.let { return it }
        }
        return null
    }
}
