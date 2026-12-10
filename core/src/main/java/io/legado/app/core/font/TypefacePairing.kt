package io.legado.app.core.font

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 阅读页三档字体配对与字重取用纯 JVM 内核（A 段纯新增，零平台依赖，不加载真实字体文件）。
 *
 * 为什么存在：阅读屏同一屏共存标题 / 正文 / 注释三档文字，本件决定「每一档用哪套字体族、
 * 取哪个字重、落到哪个字号档、行距倍率多少、是否斜体」，并把用户偏好不可满足时的降级链
 * 与被降级原因逐条随结果回传。本件只出语义描述（族名 / 字重 / 字号 / 行距 / 斜体），
 * 不出文件路径、不构造平台字体句柄、不读系统字体、不读时钟、不读网络；同输入必得同输出。
 *
 * 〔与回退链的分工〕本件决定「用哪一套」；某个具体字符在选定族内缺字、再由哪条回退链承接，
 * 归 `core/compute/FontFallbackChain.kt`。两界缝：本件输出的族名清单由上层装配成回退链注入
 * 回退件，本件不查字符覆盖表、不做单字缺字裁决。
 *
 * 〔规格口径锚点〕
 *  - 正文 Noto Serif SC（思源宋体），18sp，行距 1.8x：`docs/落文-规格切片/切片-09-阅读页竖排.md:7`
 *  - 标题思源宋体 SemiBold，比正文大 2sp 加粗：`docs/落文-规格切片/切片-09-阅读页竖排.md:7`
 *  - 注释（注音小字）Noto Sans SC Light 10sp，无衬线：`docs/落文-规格切片/切片-14-字体系统.md:7`
 *  - 数字 / 年份走等宽或专用拉丁族：`docs/落文-规格切片/切片-14-字体系统.md:7`
 *
 * 〔边界口径〕sealed 两态互斥，禁 `null` 兜底、禁静默降级：清单为空落
 * [FontPairingResult.InsufficientData] 并带非空原因；其余可迂回情形（仅拉丁族、偏好族不存在、
 * 字重不支持、字号基准非法 / 极大、竖排遇拉丁族）一律在成功态内显式标记 [TierPairing.degraded]
 * 与降级原因，逐条记入 [PairingSuccess.degradation]，不抛异常。
 */
object FontPairing {

    // ---- 常量集中区：改口径只改这里，并回读上方 KDoc 依据 ----

    /** 正文字号基准默认值（sp）：基准非法（0 / 负数 / 非有限）时迂回回此值，口径出自切片-09:7。 */
    const val DEFAULT_BODY_SIZE_SP: Int = 18

    /** 正文字号可读下限（sp）：基准被压到此线以下不再下探，保正文可读。兜底取值。 */
    const val MIN_BODY_SIZE_SP: Int = 12

    /** 正文字号基准极大值（sp）：任务边界给定 72sp；超过即夹到此线，防字号档发散。兜底取值。 */
    const val MAX_BODY_SIZE_SP: Int = 72

    /** 注释档可读下限（sp）：切片-14:7 注音小字 10sp；再小注释不可读，下探到此为止。 */
    const val MIN_NOTE_SIZE_SP: Int = 10

    /** 标题档相对正文的字号增量（sp）：切片-09:7「比正文大 2sp」。 */
    const val TITLE_SIZE_DELTA_SP: Int = 2

    /** 注释档相对正文的字号比例：10sp / 18sp，切片-14:7 与切片-09:7 交叉锁定。 */
    const val NOTE_SIZE_RATIO: Double = 10.0 / 18.0

    /** 标题档行距倍率：规格未单列，兜底取 1.5；标题少行、行距略紧于正文。 */
    const val TITLE_LINE_RATIO: Double = 1.5

    /** 正文档行距倍率：切片-09:7「行距 = 字号 × 1.8」。 */
    const val BODY_LINE_RATIO: Double = 1.8

    /** 注释档行距倍率：规格未单列，兜底取 1.5；小字注疏行距略紧。 */
    const val NOTE_LINE_RATIO: Double = 1.5

    /** 标题档目标字重（SemiBold 600）：切片-14:7「标题思源宋体 SemiBold」。 */
    const val WEIGHT_TITLE: Int = 600

    /** 正文档目标字重（Regular 400）：常规正文档，与回退件默认字重口径对齐。 */
    const val WEIGHT_BODY: Int = 400

    /** 注释档目标字重（Light 300）：切片-14:7「Noto Sans SC Light」。 */
    const val WEIGHT_NOTE: Int = 300

    /** 用户偏好加粗时正文字重（Bold 700）：仅正文档响应加粗偏好，标题本就加粗。兜底取值。 */
    const val WEIGHT_BODY_BOLD: Int = 700

    /** 合法字重下界（含本值）：与平台字重口径 100~900 对齐，本层只比较距离。 */
    const val MIN_WEIGHT: Int = 100

    /** 合法字重上界（含本值）：超出即按非法偏好处置，不猜字重。 */
    const val MAX_WEIGHT: Int = 900

    /**
     * 单入口：按输入为标题 / 正文 / 注释三档各自定族名、字重、字号档、行距倍率、斜体。
     *
     * 为什么收口在本入口：可用族清单与用户偏好只由上层注入，本入口不就地改写；三档降级
     * 只随本入口推进，同输入配对结论一致。
     *
     * @param input 可用族清单、用户偏好（可选覆盖）、正文字号基准、是否竖排、正文加粗偏好。
     * @return 两态封闭结论；清单为空等不可迂回情形落 [FontPairingResult.InsufficientData]，
     *         其余落 [PairingSuccess]，降级逐条带原因。
     */
    fun pair(input: PairingInput): FontPairingResult {
        // 边界分支一：清单为空；无任何族可配，显式拒绝而非取系统默认族冒充正常。
        if (input.available.isEmpty()) {
            return FontPairingResult.InsufficientData(
                "可用字体族清单为空：三档均无可配族；须上层先经字体装配层注入非空清单",
            )
        }

        val degradation = mutableListOf<DegradationEntry>()

        val bodySize = resolveBodySize(
            raw = input.bodySizeSp,
            degradation = degradation,
        )

        // 竖排承接 CJK 文字时，仅拉丁族不能承接汉字；先分池，缺 CJK 族时显式标记。
        val cjkCapable = input.available.filter { !it.latinOnly }
        val cjkPool = if (cjkCapable.isEmpty()) input.available else cjkCapable

        val title = pairTier(
            role = TierRole.Title,
            pool = cjkPool,
            preferSerif = true,
            targetWeight = WEIGHT_TITLE,
            sizeSp = bodySize + TITLE_SIZE_DELTA_SP,
            lineRatio = TITLE_LINE_RATIO,
            input = input,
            degradation = degradation,
            cjkPoolEmpty = cjkCapable.isEmpty(),
        )
        val body = pairTier(
            role = TierRole.Body,
            pool = cjkPool,
            preferSerif = true,
            targetWeight = if (input.preferBoldBody) WEIGHT_BODY_BOLD else WEIGHT_BODY,
            sizeSp = bodySize,
            lineRatio = BODY_LINE_RATIO,
            input = input,
            degradation = degradation,
            cjkPoolEmpty = cjkCapable.isEmpty(),
        )
        val note = pairTier(
            role = TierRole.Note,
            pool = cjkPool,
            preferSerif = false,
            targetWeight = WEIGHT_NOTE,
            sizeSp = noteSizeOf(bodySize),
            lineRatio = NOTE_LINE_RATIO,
            input = input,
            degradation = degradation,
            cjkPoolEmpty = cjkCapable.isEmpty(),
        )

        // 边界分支二：三档字号严格递减；若注释档被可读下限抬到不小于正文档，说明基准过小，
        // 把注释档压到正文档下一档，保同屏层级不打架。
        val adjustedNote = if (note.sizeSp >= body.sizeSp) {
            note.copy(sizeSp = maxOf(MIN_NOTE_SIZE_SP, body.sizeSp - 1))
        } else {
            note
        }

        val latinSecondary = pickLatinSecondary(
            available = input.available,
            primaryFamily = body.familyName,
        )

        return FontPairingResult.PairingSuccess(
            tiers = listOf(title, body, adjustedNote),
            latinSecondary = latinSecondary,
            degradation = degradation.toList(),
        )
    }

    // ---- 内部实现 ----

    /** 字号基准收敛：非法（非有限 / 非正）回默认值并记降级；合法则夹到可读区间。 */
    private fun resolveBodySize(raw: Double, degradation: MutableList<DegradationEntry>): Int {
        if (!raw.isFinite() || raw <= 0.0) {
            degradation += DegradationEntry(
                role = TierRole.Body,
                requested = "正文字号基准 raw=$raw",
                chosen = "默认正文 ${DEFAULT_BODY_SIZE_SP}sp",
                reason = "字号基准非法（0 / 负数 / 非有限）：迂回回规格默认 ${DEFAULT_BODY_SIZE_SP}sp，不抛异常",
            )
            return DEFAULT_BODY_SIZE_SP
        }
        val clamped = raw.coerceIn(MIN_BODY_SIZE_SP.toDouble(), MAX_BODY_SIZE_SP.toDouble())
        val rounded = clamped.roundToInt()
        if (abs(clamped - raw) > 1e-9) {
            degradation += DegradationEntry(
                role = TierRole.Body,
                requested = "正文字号基准 raw=${raw.toInt()}sp",
                chosen = "正文 $rounded sp（夹到 [$MIN_BODY_SIZE_SP, $MAX_BODY_SIZE_SP]）",
                reason = "字号基准超出可读 / 极大区间：夹到区间内后四舍五入取整",
            )
        }
        return rounded
    }

    /** 注释档字号：按比例随正文缩放并四舍五入，下探到可读下限为止。 */
    private fun noteSizeOf(bodySize: Int): Int =
        maxOf(MIN_NOTE_SIZE_SP, (bodySize * NOTE_SIZE_RATIO).roundToInt())

    /** 单档配对：选族 → 定字重 → 组档；任何不满足用户偏好的迂回都记入降级链。 */
    private fun pairTier(
        role: TierRole,
        pool: List<FontFamilyCandidate>,
        preferSerif: Boolean,
        targetWeight: Int,
        sizeSp: Int,
        lineRatio: Double,
        input: PairingInput,
        degradation: MutableList<DegradationEntry>,
        cjkPoolEmpty: Boolean,
    ): TierPairing {
        val preferred = input.preference?.familyName?.trim().orEmpty()
        val chosen: FontFamilyCandidate

        if (preferred.isNotEmpty()) {
            val matched = pool.firstOrNull { it.name.trim().equals(preferred, ignoreCase = true) }
            if (matched != null) {
                chosen = matched
            } else {
                // 边界分支：用户指定族不在清单内；不猜近似族，回该档默认选族并记原因。
                val fallback = defaultFamily(pool, preferSerif)
                chosen = fallback
                degradation += DegradationEntry(
                    role = role,
                    requested = "用户偏好族「$preferred」",
                    chosen = "默认族「${fallback.name}」",
                    reason = "偏好族不在可用清单内：按该档衬线 / 无衬线口径回默认族，原偏好被降级",
                )
            }
        } else {
            chosen = defaultFamily(pool, preferSerif)
        }

        // 边界分支：清单内没有任何 CJK 可承接族（全为拉丁族）；三档都显式记一条降级，
        // 汉字字形留给缺字回退层兜底，本层不冒充已承接汉字。
        if (cjkPoolEmpty) {
            degradation += DegradationEntry(
                role = role,
                requested = "CJK 承接族",
                chosen = "拉丁族「${chosen.name}」",
                reason = "清单内仅拉丁族：汉字字形须由缺字回退层兜底，本族仅承接拉丁 / 数字",
            )
        }

        val requestedWeight = input.preference?.weight ?: targetWeight
        val weight = resolveWeight(
            role = role,
            family = chosen,
            requestedWeight = requestedWeight,
            targetWeight = targetWeight,
            degradation = degradation,
        )

        val degraded = degradation.any { it.role == role } || cjkPoolEmpty
        val reason = when {
            cjkPoolEmpty -> "清单内仅拉丁族：汉字字形须由缺字回退层兜底，本族仅承接拉丁 / 数字"
            degraded -> degradation.lastOrNull { it.role == role }?.reason
            else -> null
        }

        return TierPairing(
            role = role,
            familyName = chosen.name,
            weight = weight,
            sizeSp = sizeSp,
            lineHeightRatio = lineRatio,
            italic = false,
            degraded = degraded,
            reason = reason,
        )
    }

    /** 该档默认选族：标题 / 正文优先衬线，注释优先无衬线；同口径内按输入原序取首个。 */
    private fun defaultFamily(pool: List<FontFamilyCandidate>, preferSerif: Boolean): FontFamilyCandidate {
        val matchedStyle = pool.firstOrNull { it.serif == preferSerif }
        return matchedStyle ?: pool.first()
    }

    /**
     * 字重取用：请求字重落在族支持集内即直取；不支持则按最近距离降一档，平手取较低字重
     * （降一级优先于升一级）；请求字重越界按该档目标字重处置并记原因。
     */
    private fun resolveWeight(
        role: TierRole,
        family: FontFamilyCandidate,
        requestedWeight: Int,
        targetWeight: Int,
        degradation: MutableList<DegradationEntry>,
    ): Int {
        if (requestedWeight !in MIN_WEIGHT..MAX_WEIGHT) {
            degradation += DegradationEntry(
                role = role,
                requested = "请求字重 $requestedWeight",
                chosen = "目标字重 $targetWeight",
                reason = "偏好字重越界（须在 [$MIN_WEIGHT, $MAX_WEIGHT]）：回该档目标字重",
            )
            return nearestWeight(family.weights, targetWeight, role, degradation)
        }
        return nearestWeight(family.weights, requestedWeight, role, degradation)
    }

    /** 在族支持集内取最近距离字重；支持集为空或请求不命中时，记降级并回退到距离最近者。 */
    private fun nearestWeight(
        weights: Set<Int>,
        requested: Int,
        role: TierRole,
        degradation: MutableList<DegradationEntry>,
    ): Int {
        if (weights.isEmpty()) {
            // 边界分支：族未给字重集合；不抛异常，回目标字重并显式标记。
            degradation += DegradationEntry(
                role = role,
                requested = "族支持字重集为空",
                chosen = "请求字重 $requested",
                reason = "该族未声明任何字重档位：按请求字重出档，真实粗细以加载侧为准",
            )
            return requested
        }
        if (requested in weights) return requested

        val winner = weights.sortedWith(
            compareBy<Int>({ abs(it - requested) }, { it }),
        ).first()
        degradation += DegradationEntry(
            role = role,
            requested = "请求字重 $requested",
            chosen = "族内字重 $winner",
            reason = "族不支持请求字重：按最近距离降一档取用，平手取较低字重",
        )
        return winner
    }

    /** 拉丁混排第二族：主族之外存在专用拉丁族时取首个；没有则不另配，混排由主族承接。 */
    private fun pickLatinSecondary(available: List<FontFamilyCandidate>, primaryFamily: String): String? =
        available.firstOrNull { it.latinOnly && it.name != primaryFamily }?.name
}

/**
 * 可用字体族候选（不可变纯数据，由上层从真实字体元数据采集后注入；本件不解析字体文件）。
 *
 * @param name 族名；空白属键字段缺失，上层装配时应拦截。
 * @param weights 该族支持的字重档位集合（100~900）；空集表示未声明，按降级口径处置。
 * @param serif 是否衬线：标题 / 正文优先衬线，注释优先无衬线。
 * @param latinOnly 是否仅覆盖拉丁 / 数字：竖排与 CJK 档不得以此族承接汉字。
 */
data class FontFamilyCandidate(
    val name: String,
    val weights: Set<Int>,
    val serif: Boolean,
    val latinOnly: Boolean,
)

/**
 * 用户字体偏好（可选覆盖）；任一字段为空表示该档沿用规格默认口径。
 *
 * @param familyName 偏好族名；清单内查不到即回默认族并记降级。
 * @param weight 偏好字重；族不支持即按最近距离降一档，越界回目标字重。
 */
data class FontPreference(
    val familyName: String? = null,
    val weight: Int? = null,
)

/**
 * 配对输入（不可变纯数据）。
 *
 * @param available 可用族清单；空清单落数据不足态。
 * @param preference 用户偏好覆盖；`null` 表示全量走规格默认。
 * @param bodySizeSp 正文字号基准（sp）；0 / 负数 / 非有限迂回回默认 18sp。
 * @param vertical 是否竖排：竖排时仅拉丁族不承接 CJK 档。
 * @param preferBoldBody 正文加粗偏好：仅正文档响应，标题本就加粗。
 */
data class PairingInput(
    val available: List<FontFamilyCandidate>,
    val preference: FontPreference? = null,
    val bodySizeSp: Double,
    val vertical: Boolean = false,
    val preferBoldBody: Boolean = false,
)

/** 三档角色：标题 / 正文 / 注释；同屏共存，字号严格递减。 */
enum class TierRole(
    /** 中文类目名，写进原因串与诊断供回源核对。 */
    val label: String,
) {
    /** 标题档：衬线 SemiBold，比正文大 2sp。 */
    Title("标题"),

    /** 正文档：衬线 Regular（或加粗偏好 Bold），规格行距 1.8x。 */
    Body("正文"),

    /** 注释档：无衬线 Light，小字注疏。 */
    Note("注释"),
}

/**
 * 单档配对结论（不可变纯数据）。
 *
 * @param role 档位角色。
 * @param familyName 实际取用族名；不出文件路径、不出平台句柄。
 * @param weight 实际取用字重；与请求不一致时 [degraded] 为真。
 * @param sizeSp 该档字号档（sp，四舍五入取整）。
 * @param lineHeightRatio 行距倍率（相对本档字号）。
 * @param italic 是否斜体；CJK 阅读档一律正体，恒为 `false`。
 * @param degraded 是否发生过降级（偏好族 / 字重不满足，或清单仅拉丁族）。
 * @param reason 被降级原因；未降级为 `null`。
 */
data class TierPairing(
    val role: TierRole,
    val familyName: String,
    val weight: Int,
    val sizeSp: Int,
    val lineHeightRatio: Double,
    val italic: Boolean,
    val degraded: Boolean,
    val reason: String?,
)

/**
 * 降级链条目：记录「原本要什么 → 实际取什么 → 为什么」，供上层诊断与读者侧提示。
 *
 * @param role 发生降级的档位。
 * @param requested 被放弃的请求口径（族名 / 字重 / 字号基准）。
 * @param chosen 实际取用口径。
 * @param reason 降级依据与处置方向，非空。
 */
data class DegradationEntry(
    val role: TierRole,
    val requested: String,
    val chosen: String,
    val reason: String,
)

/**
 * 配对封闭结果（sealed 两态互斥，禁 `null`）。
 *
 * 视觉样式落地、真实字体加载、字符缺字回退不在本件，归装配层与回退链件。
 */
sealed class FontPairingResult {

    /**
     * 配对成功：三档结论按标题 / 正文 / 注释次序排列，附拉丁混排第二族与降级链。
     *
     * @param tiers 三档配对结论，次序固定为标题、正文、注释。
     * @param latinSecondary 拉丁 / 数字混排第二族；无专用拉丁族时为 `null`，混排由主族承接。
     * @param degradation 降级链；空表表示三档均按规格默认口径直取。
     */
    data class PairingSuccess(
        val tiers: List<TierPairing>,
        val latinSecondary: String?,
        val degradation: List<DegradationEntry>,
    ) : FontPairingResult()

    /**
     * 数据 / 参数不足：清单为空等不可迂回情形；上层须先补数据再配对，不得猜默认族兜底。
     */
    data class InsufficientData(val reason: String) : FontPairingResult()
}
