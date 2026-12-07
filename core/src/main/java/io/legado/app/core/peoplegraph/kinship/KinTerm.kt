package io.legado.app.core.peoplegraph.kinship

/**
 * 亲属称谓归一与亲等角色判定（规则常量与纯函数集中一处，校验／测试两侧同口径）。
 *
 * 为什么规则单列：称谓异体写法多，归一表与亲等表若散落到处理器里，
 * 校验侧与出参侧容易各判一套；收成单一来源，调表只改本件。
 */
object KinTermRule {

    /** 亲等角色：长辈（上行亲等）。 */
    const val ROLE_ANCESTOR: String = "ANCESTOR"

    /** 亲等角色：平辈（兄弟姊妹）。 */
    const val ROLE_PEER: String = "PEER"

    /** 亲等角色：晚辈（下行亲等）。 */
    const val ROLE_DESCENDANT: String = "DESCENDANT"

    /** 亲等角色：配偶（同门配偶线，不并入平辈）。 */
    const val ROLE_SPOUSE: String = "SPOUSE"

    /** 亲等角色：未收录称谓，不硬猜亲等，交上层存疑处置。 */
    const val ROLE_UNKNOWN: String = "UNKNOWN"

    /**
     * 异体称谓 → 标准称谓显式映射。
     * 为什么用显式表而不是模糊匹配：古文称谓异体有限可枚举；模糊前缀／相似度归一
     * 会把不同亲等的称谓错并（如「叔」与「侄」），故只认收录项，未收录原样回落。
     */
    private val ALIASES: Map<String, String> = mapOf(
        // 上行
        "父亲" to "父", "父亲大人" to "父", "家父" to "父", "家严" to "父",
        "母亲" to "母", "家母" to "母", "家慈" to "母",
        "舅氏" to "舅", "舅父" to "舅",
        "叔父" to "叔",
        "伯父" to "伯", "伯兄" to "伯",
        "姑母" to "姑", "姑氏" to "姑",
        "姨母" to "姨",
        // 平辈
        "兄长" to "兄", "家兄" to "兄", "哥哥" to "兄",
        "贤弟" to "弟", "弟弟" to "弟",
        "姊姊" to "姐", "家姐" to "姐",
        "舍妹" to "妹",
        // 配偶
        "妻子" to "妻", "内子" to "妻", "内人" to "妻", "夫人" to "妻",
        "丈夫" to "夫", "外子" to "夫",
        // 下行
        "儿子" to "子", "男" to "子", "令子" to "子",
        "女儿" to "女", "令爱" to "女",
        "侄子" to "侄", "侄男" to "侄",
        "外甥" to "甥",
        "孙子" to "孙", "孙儿" to "孙",
    )

    /** 标准称谓 → 亲等角色；归一后的角色判定只查此表，未命中落 [ROLE_UNKNOWN]。 */
    private val ROLES: Map<String, String> = buildMap {
        listOf("父", "母", "舅", "叔", "伯", "姑", "姨").forEach { put(it, ROLE_ANCESTOR) }
        listOf("兄", "弟", "姐", "妹").forEach { put(it, ROLE_PEER) }
        listOf("妻", "夫").forEach { put(it, ROLE_SPOUSE) }
        listOf("子", "女", "侄", "甥", "孙").forEach { put(it, ROLE_DESCENDANT) }
    }

    /**
     * 称谓归一：去首尾空白；收录异体映射到标准称谓；未收录原样回落。
     * 为什么不做内部空白压缩：亲属称谓均为短词，无长空格语境；空串由调用方拦为坏边。
     */
    fun normalize(raw: String): String {
        val trimmed = raw.trim()
        return ALIASES[trimmed] ?: trimmed
    }

    /** 亲等角色判定：先归一再查表；未收录称谓返回 [ROLE_UNKNOWN]，不猜。 */
    fun classify(canonical: String): String = ROLES[normalize(canonical)] ?: ROLE_UNKNOWN

    /** 是否为可识别亲属：角色非 [ROLE_UNKNOWN]；用于上层把亲属线与盟友线分开画。 */
    fun isKnown(canonical: String): Boolean = classify(canonical) != ROLE_UNKNOWN
}
