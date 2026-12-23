package io.legado.app.core.bubble

/**
 * 气泡「类型判定与词条长度闸」纯 JVM 内核（B-S8 闭环首件）。
 *
 * 〔规格回源〕`docs/落文-规格切片/切片-02-气泡协议.md:21`：识别优先级六类——
 * 纪年 / 干支 / 朔望、典故、人名、地名、多字词、单字；本件在此之上补 D16 名物一档
 * （`app/help/bubble/ArtifactBubbleProvider` 名物槽，2~5 字专名），与规格八值
 * [Kind] 对齐回挂。类型判定只吃上层注入的槽位 / 形状证据，不查词表、不内置全量人名地名表。
 *
 * 〔职责边界〕
 *  - 同名 / 多义消歧不在本件：一律交 [ContextAnchorResolver] 这一全 app 唯一消歧入口，
 *    本件不另造同名判定；
 *  - 优先级先后取舍归 [BubbleProviderChain]，本件不重复排槽；
 *  - 气泡文案 / 动作装配归 [BubbleContentAssembler] 与 [BubbleActionDispatcher]。
 *
 * 〔词长口径回源〕典故 2~4 字（切片 :21 典故条）；多字词 2~5 字（切片 :21 多字词条）；
 * 名物专名 2~5 字（ArtifactBubbleProvider `ENTITY_MAX_LEN = 5`）；纪年形如「鲁隐公元年」
 * 兜底上限 8 字；人名 1~4、地名 1~6、单字恰 1 字。超上限落 [ClassifyOutcome.Overlong]
 * 出口，不在本件内静默截断；不足下限落 [ClassifyOutcome.Invalid]，交上层复核切段。
 *
 * 〔纯 JVM 口径〕不可变数据 + 纯函数；不依赖 Android / Compose / 网络 / 时钟 / 随机；
 * 同输入两次调用结论逐字段一致。
 */
object BubbleTypeClassifier {

    /** 纪年 / 干支 / 朔望词条兜底上限（字）：「周平王49年」一类带王朝 + 王号 + 年数的最长形态。 */
    const val ERA_MAX_LEN: Int = 8

    /** 典故词条上限（字）：切片 :21「词表命中的 2~4 字」。 */
    const val ALLUSION_MAX_LEN: Int = 4

    /** 人名词条上限（字）：本名 + 字 / 号 / 封号连称兜底口径，超此长度按未切分处理。 */
    const val PERSON_MAX_LEN: Int = 4

    /** 地名词条上限（字）：古名 / 今址连称兜底口径。 */
    const val PLACE_MAX_LEN: Int = 6

    /** 名物词条上限（字）：对齐名物槽 `ENTITY_MAX_LEN = 5`。 */
    const val ARTIFACT_MAX_LEN: Int = 5

    /** 多字词条上限（字）：切片 :21「zh_ci 里 2~5 字」。 */
    const val WORD_MAX_LEN: Int = 5

    /** 单字词条长度：恰 1 字。 */
    const val CHAR_LEN: Int = 1

    /**
     * 类型判定入口。
     *
     * 裁决次序：词面空白闸 → 家族归位（名物证据优先于槽位）→ 长度下限闸 → 长度上限闸 →
     * 回挂 [Kind]。任一非法维度落封闭 sealed 分支，禁 `null` 兜底、禁抛异常。
     *
     * @param token 命中词面（原文片段，如「晋」「鲁隐公元年」「画蛇添足」）；空白落 [ClassifyOutcome.Invalid]。
     * @param evidence 上层注入的类型证据：槽位、下划线、纪年形状、名物类目；本件不反推词表。
     * @return 三态之一：[ClassifyOutcome.Typed] / [ClassifyOutcome.Overlong] / [ClassifyOutcome.Invalid]。
     */
    fun classify(token: String, evidence: TypeEvidence): ClassifyOutcome {
        val clean = token.trim()
        if (clean.isEmpty()) {
            return ClassifyOutcome.Invalid("命中词面为空，须上层回传非空白查询词")
        }

        val family = familyOf(evidence)
        val minLen = minLengthOf(family)
        val maxLen = maxLengthOf(family)

        if (clean.length < minLen) {
            return ClassifyOutcome.Invalid(
                "词条「$clean」${clean.length} 字，低于 ${family.label} 下限 $minLen 字，交上层复核切段",
            )
        }
        if (clean.length > maxLen) {
            return ClassifyOutcome.Overlong(
                token = clean,
                length = clean.length,
                maxLength = maxLen,
                family = family,
            )
        }

        return ClassifyOutcome.Typed(
            family = family,
            kind = kindOf(family, evidence),
            maxLength = maxLen,
        )
    }

    // ---- 内部实现 ----

    /** 家族归位：名物类目证据优先（槽位枚举无名物档）；其余按冻结六级槽位回挂。 */
    private fun familyOf(evidence: TypeEvidence): BubbleFamily = when {
        !evidence.artifactCategory.isNullOrBlank() -> BubbleFamily.ARTIFACT
        evidence.slot == Slot.DATE -> BubbleFamily.ERA
        evidence.slot == Slot.ALLUSION -> BubbleFamily.ALLUSION
        evidence.slot == Slot.PERSON -> BubbleFamily.PERSON
        evidence.slot == Slot.PLACE -> BubbleFamily.PLACE
        evidence.slot == Slot.WORD -> BubbleFamily.WORD
        evidence.slot == Slot.CHAR -> BubbleFamily.CHAR
        else -> BubbleFamily.CHAR
    }

    private fun minLengthOf(family: BubbleFamily): Int = when (family) {
        BubbleFamily.ALLUSION, BubbleFamily.WORD, BubbleFamily.ARTIFACT -> 2
        BubbleFamily.CHAR -> CHAR_LEN
        else -> 1
    }

    private fun maxLengthOf(family: BubbleFamily): Int = when (family) {
        BubbleFamily.ERA -> ERA_MAX_LEN
        BubbleFamily.ALLUSION -> ALLUSION_MAX_LEN
        BubbleFamily.PERSON -> PERSON_MAX_LEN
        BubbleFamily.PLACE -> PLACE_MAX_LEN
        BubbleFamily.ARTIFACT -> ARTIFACT_MAX_LEN
        BubbleFamily.WORD -> WORD_MAX_LEN
        BubbleFamily.CHAR -> CHAR_LEN
    }

    /** 家族回挂规格八值 [Kind]；名物在核心 DTO 八值内无独立档，就近回挂 [Kind.WORD]，
     *  名物身份经 [BubbleActionDispatcher] 的名物载体带出，不改冻结八值枚举。 */
    private fun kindOf(family: BubbleFamily, evidence: TypeEvidence): Kind = when (family) {
        BubbleFamily.ERA -> when {
            evidence.ganzhi -> Kind.GANZHI
            evidence.phase -> Kind.PHASE
            else -> Kind.ERA
        }
        BubbleFamily.ALLUSION -> Kind.ALLUSION
        BubbleFamily.PERSON -> Kind.PERSON
        BubbleFamily.PLACE -> Kind.PLACE
        BubbleFamily.ARTIFACT -> Kind.WORD
        BubbleFamily.WORD -> Kind.WORD
        BubbleFamily.CHAR -> Kind.CHAR
    }
}

/**
 * 类型证据快照（不可变纯数据；由上层 Provider / 正则层注入，本件不自行识别词表）。
 *
 * @param slot 命中槽位（六级之一）；名物槽在槽位枚举内无档，以 [artifactCategory] 标明。
 * @param underlined 是否已下划线；已下划线整词锁定（准入判定归链与消歧件，本件只透传）。
 * @param eraShape 上层正则判定的纪年 / 干支 / 朔望形状；本件不做历法换算。
 * @param ganzhi 形状为干支（如「甲子」）；仅 [slot == Slot.DATE] 时生效。
 * @param phase 形状为朔望月相（如「朔」「望」）；仅 [slot == Slot.DATE] 时生效。
 * @param artifactCategory 名物类目 wire 名（草木 / 鸟兽 / 器物 / 建筑 / 天文 …）；非空即名物家族。
 */
data class TypeEvidence(
    val slot: Slot,
    val underlined: Boolean = false,
    val eraShape: Boolean = false,
    val ganzhi: Boolean = false,
    val phase: Boolean = false,
    val artifactCategory: String? = null,
)

/**
 * 气泡家族七值：DoD 点名五类（人名 / 地名 / 纪年 / 典故 / 名物）+ 多字词 / 单字两兜底。
 *
 * [label] 为中文原文字面值，供留痕与候选标注；不对外落库，落库仍走 [Kind.wire]。
 */
enum class BubbleFamily(val label: String) {

    /** 人名：本名 + 身份；动作 OpenPerson / OpenRelation。 */
    PERSON("人名"),

    /** 地名：古名今址；动作 OpenMap。 */
    PLACE("地名"),

    /** 纪年 / 干支 / 朔望：公元年 + 干支对照；动作 OpenTimeline。 */
    ERA("纪年"),

    /** 典故：词表命中整词；无可执行跳转。 */
    ALLUSION("典故"),

    /** 名物：草木 / 鸟兽 / 器物 / 建筑 / 天文等专名；动作 OpenArtifact（经名物载体映射）。 */
    ARTIFACT("名物"),

    /** 普通多字词：2~5 字；无可执行跳转。 */
    WORD("多字词"),

    /** 单字：字义 + 说文 + 用例；无可执行跳转。 */
    CHAR("单字"),
}

/**
 * 类型判定密封结论（sealed 三分支；调用方按态分支，不允许把任一态读成 `null` 兜底）。
 */
sealed class ClassifyOutcome {

    /**
     * 可受理类型：家族、回挂 [Kind]、该家族长度上限齐备。
     *
     * @param family 判定家族。
     * @param kind 回挂规格八值类型。
     * @param maxLength 该家族词条长度上限（字）。
     */
    data class Typed(
        val family: BubbleFamily,
        val kind: Kind,
        val maxLength: Int,
    ) : ClassifyOutcome()

    /**
     * 超长词条出口：词长超过家族上限；不在本件截断，交上层回退更短词窗或单字槽。
     *
     * @param token 超长短语面。
     * @param length 实际字数。
     * @param maxLength 家族上限字数。
     * @param family 判定家族。
     */
    data class Overlong(
        val token: String,
        val length: Int,
        val maxLength: Int,
        val family: BubbleFamily,
    ) : ClassifyOutcome()

    /**
     * 不可受理态：词面空白或低于家族长度下限；不补默认类型结论。
     *
     * @param reason 非法定位说明；非空。
     */
    data class Invalid(val reason: String) : ClassifyOutcome()
}
