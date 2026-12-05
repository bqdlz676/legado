package io.legado.app.help.artifact

import kotlin.math.max
import kotlin.math.min

/**
 * 人物「同人异名归并 + 同姓重名消歧」纯函数（A 段写码期纯新增）。
 *
 * ## 职责边界（与 W57 / W90 的分工）
 *
 * - W57 [PersonProfileMerge]：管人物档案**字段级**合并与冲突留痕（姓名 / 字号 / 籍贯 / 生卒年
 *   等字段取信），输入是多源档案快照；本件不建档、不取信字段。
 * - W90 [KinshipAddressing]：管已登记亲属路径上「A 唤 B 作什么」的**称谓推算**；本件不推亲属边、
 *   不算辈分来系。
 * - 本件只做两件事：① 把文中出现的称谓（本名 / 字 / 号 / 官称 / 亲属称谓 / 绰号）归到同一人物
 *   实体；② 同名不同人按三条硬证据拆开。证据不足时不强并，给并列候选与缺哪条关键证据。
 *
 * 称谓快照由调用方注入只读列表；本层不内置人物年谱库、不扫库表、不联网。无状态、无 IO，
 * 边界（空称谓表 / 称谓空白 / 出现位置越界 / 共现窗口 ≤0 / 证据阈值越界 / 候选超上限）一律落到
 * sealed 分支，禁 null 兜底、禁静默降级、禁空白态。纯 JVM：不 import Android / Compose / ui 包。
 */

/** 称谓六类；[wire] 为展示名，归并互补判定与理由清单以此为准。 */
enum class AppellationKind(
    /** 中文展示名，理由清单与实体回读以此为准。 */
    val wire: String,
) {
    /** 本名：正名，立档锚点；与其余五类异称互补时构成归并正向信号。 */
    NAME("本名"),

    /** 字：古人于名之外另取的表字，属本名之外的异称。 */
    STYLE("字"),

    /** 号：别号 / 自号，属本名之外的异称。 */
    COURTESY("号"),

    /** 官称：以职官相称（如「曹丞相」），属本名之外的异称。 */
    OFFICE("官称"),

    /** 亲属称谓：以亲属身份相称（如「父亲」「兄长」），属本名之外的异称；辈分推算归 W90。 */
    KINSHIP("亲属称谓"),

    /** 绰号：诨名 / 外号（如「及时雨」），属本名之外的异称。 */
    NICKNAME("绰号"),
    ;

    companion object {
        /** 六类固定顺序；遍历与展示按此序，避免各分支顺序漂移。 */
        val ORDERED: List<AppellationKind> = entries.toList()
    }
}

/**
 * 单次出现位置（注入只读锚点）。
 *
 * @param chapter 章序，0 起；负值为越界位置，入口闸显式拒入。
 * @param paragraph 段序，0 起；负值为越界位置，入口闸显式拒入。
 */
data class Occurrence(
    val chapter: Int,
    val paragraph: Int,
)

/**
 * 人物称谓快照（注入只读一行；同一称谓在多章出现由 [occurrences] 全量保留，不取首条）。
 *
 * @param label 称谓原文；trim 后逐字比对，空白即不可立档，整条拒入。
 * @param kind 称谓类别；决定归并互补信号是否成立。
 * @param occurrences 出现位置清单；空清单表达「无任何可回读位置」，走数据不足分支。
 * @param camp 所属阵营；null 表达阵营未知，阵营冲突判据遇 null 显式跳过，不猜敌友。
 * @param activeYear 活跃年份；null 表达年份未知，同年冲突判据遇 null 显式跳过。
 * @param father 所指之父（亲属链锚点）；null 表达未登记，父子矛盾判据遇 null 显式跳过。
 */
data class PersonAppellation(
    val label: String,
    val kind: AppellationKind,
    val occurrences: List<Occurrence>,
    val camp: String? = null,
    val activeYear: Int? = null,
    val father: String? = null,
)

/** 单个异称：称谓原文 + 类别；归并后挂在实体 [DisambiguatedEntity.aliases] 下，不塞进主名字段。 */
data class PersonAlias(
    val label: String,
    val kind: AppellationKind,
)

/**
 * 消歧后落成的人物实体。
 *
 * @param mainName 主名；按频次 → 首次出现广度 → 首见章序 → 称谓逐字序选定，确定性可复现。
 * @param mainKind 主名类别；与主名一并回读。
 * @param aliases 其余异称清单；去重后保留首见顺序，不与主名重复。
 * @param frequency 主名出现频次（出现位置条数）；供上层排序与强弱展示。
 * @param breadth 主名首次出现广度（覆盖不同章数）；频次并列时以此定主名。
 */
data class DisambiguatedEntity(
    val mainName: String,
    val mainKind: AppellationKind,
    val aliases: List<PersonAlias>,
    val frequency: Int,
    val breadth: Int,
)

/** 并列候选：一簇称谓原文 + 该簇保留的理由清单；证据不足时全部候选并列，不挑近似命中。 */
data class PersonDisambiguationCandidate(
    val labels: List<String>,
    val reasons: List<String>,
)

/**
 * 人物消歧结论；四类边界各占一个分支，不返回 null、不取首条近似、不用「基本同一人」冒充归并。
 */
sealed interface PersonDisambiguationResult {

    /** 归并成立：[entity] 为唯一人物实体，[aliases] 为实体名下全部异称（与 entity.aliases 同口径回读）。 */
    data class Merged(
        val entity: DisambiguatedEntity,
        val aliases: List<PersonAlias>,
    ) : PersonDisambiguationResult

    /**
     * 同名 / 近名已拆开：[lists] 为分属不同人物的实体簇，[reason] 记三条硬证据中命中的依据；
     * 不把两簇并回单一实体。
     */
    data class Disambiguated(
        val lists: List<DisambiguatedEntity>,
        val reason: List<String>,
    ) : PersonDisambiguationResult

    /**
     * 证据不足：[candidates] 保留并列候选（受上限截断），[missing] 逐条列明缺哪条关键证据；
     * 不强并、不强行择一，交上层补证据后再判。
     */
    data class InsufficientEvidence(
        val candidates: List<PersonDisambiguationCandidate>,
        val missing: List<String>,
    ) : PersonDisambiguationResult

    /** 数据不足：称谓表为空 / 称谓空白 / 位置越界 / 窗口或阈值越界等快照残缺；区别于「有数据但判不成」。 */
    data class InsufficientData(val reason: String) : PersonDisambiguationResult
}

/**
 * 人物消歧门面；无状态、无 IO，全部判定基于注入快照。阈值、权重、上限集中在本对象常量区，
 * 改口径只改这里并回读 KDoc 依据。
 */
object PersonDisambiguator {

    /** 默认共现窗口（段）：同章内段距 ≤ 此值即视为同场并存；窗口为段落数，章间不共现。 */
    const val DEFAULT_CO_WINDOW: Int = 1

    /** 证据阈值下限：正向归并证据至少 1 条才允许并簇；小于 1 属越界参数，入口拒入。 */
    const val MIN_EVIDENCE: Int = 1

    /** 证据阈值上限：正向证据共四类（互补 / 共享章节 / 父亲一致 / 阵营一致），超过即越界。 */
    const val MAX_EVIDENCE: Int = 4

    /** 默认归并阈值：本名与异称互补 + 共享章节两条正向证据才并簇，单条弱信号不强并。 */
    const val DEFAULT_MIN_EVIDENCE: Int = 2

    /** 并列候选清单保留上限；超出部分不丢弃报数：清单截断，总数写进 [InsufficientEvidence.missing]。 */
    const val MAX_OUTPUT_CANDIDATES: Int = 6

    /** 本名 ↔ 异称类型互补分：同一人本名之外另有字 / 号 / 官称 / 亲属称 / 绰号是通行现象，记一条正向信号。 */
    const val SCORE_KIND_COMPLEMENT: Int = 1

    /** 共享章节分：两称谓在同一章出现，语境相邻，是弱正向信号；单独不足以锁定同一人。 */
    const val SCORE_SHARED_CHAPTER: Int = 1

    /** 父亲归属一致分：亲属链指向同一父，是同一性较强的旁证。 */
    const val SCORE_FATHER_ALIGNED: Int = 1

    /** 阵营一致分：同阵营且年份都登记时，作辅助旁证；阵营未知不猜。 */
    const val SCORE_CAMP_ALIGNED: Int = 1

    /**
     * 消歧入口：按 [PersonDisambiguationResult] 四态返回结论。
     *
     * 分支顺序即拦截优先级：称谓表空 → 称谓空白 / 无出现位置 → 位置越界 → 窗口 ≤0 → 阈值越界 →
     * 候选超上限 → 逐对评估三条排除证据与四条正向证据 → 并簇 → 单簇 Merged / 跨簇皆有硬证据
     * Disambiguated / 余对缺证据 InsufficientEvidence。
     */
    fun resolve(
        appellations: List<PersonAppellation>,
        coWindow: Int = DEFAULT_CO_WINDOW,
        minEvidence: Int = DEFAULT_MIN_EVIDENCE,
    ): PersonDisambiguationResult {
        // ① 称谓表为空：没有任何称谓可归并；区别于「有称谓但证据不足」。
        if (appellations.isEmpty()) {
            return PersonDisambiguationResult.InsufficientData("称谓表为空，无可归并 / 消歧的人物称谓")
        }

        // ② 称谓空白：不可立档；出现位置为空清单即无可回读语境，整条拒入。
        val blankLabels = appellations.mapIndexedNotNull { index, app ->
            index.takeIf { app.label.isBlank() }
        }
        if (blankLabels.isNotEmpty()) {
            return PersonDisambiguationResult.InsufficientData(
                "第 ${blankLabels.joinToString("、") { (it + 1).toString() }} 条称谓空白，" +
                    "拒绝消歧：人物称谓须可逐字回读",
            )
        }
        val emptyOccurrence = appellations.mapIndexedNotNull { index, app ->
            index.takeIf { app.occurrences.isEmpty() }
        }
        if (emptyOccurrence.isNotEmpty()) {
            return PersonDisambiguationResult.InsufficientData(
                "称谓「${appellations[emptyOccurrence.first()].label}」无任何出现位置，" +
                    "缺可回读语境，拒绝消歧",
            )
        }

        // ③ 出现位置越界：章 / 段序为负属无效锚点；不用 0 或空串冒充位置。
        val outOfBounds = appellations.mapIndexedNotNull { index, app ->
            val bad = app.occurrences.firstOrNull { it.chapter < 0 || it.paragraph < 0 }
            index.takeIf { bad != null }
        }
        if (outOfBounds.isNotEmpty()) {
            return PersonDisambiguationResult.InsufficientData(
                "第 ${outOfBounds.joinToString("、") { (it + 1).toString() }} 条称谓存在越界位置" +
                    "（章 / 段序为负），拒绝消歧",
            )
        }

        // ④ 共现窗口 ≤0：窗口为段落距离，非正整数时共现判定无意义，入口拒入。
        if (coWindow <= 0) {
            return PersonDisambiguationResult.InsufficientData(
                "共现窗口 $coWindow 非正整数（须 ≥1 段），拒绝消歧",
            )
        }

        // ⑤ 证据阈值越界：正向证据共四类，阈值落在 [1, 4] 之外属非法参数，入口拒入。
        if (minEvidence < MIN_EVIDENCE || minEvidence > MAX_EVIDENCE) {
            return PersonDisambiguationResult.InsufficientData(
                "归并证据阈值 $minEvidence 越界（须在 $MIN_EVIDENCE–$MAX_EVIDENCE 之间），拒绝消歧",
            )
        }

        // ⑥ 候选超上限：称谓总数超出并列清单保留上限；清单截断、总数写进缺项说明，不强压成单簇。
        if (appellations.size > MAX_OUTPUT_CANDIDATES) {
            val truncated = appellations.take(MAX_OUTPUT_CANDIDATES)
            return PersonDisambiguationResult.InsufficientEvidence(
                candidates = truncated.map {
                    PersonDisambiguationCandidate(listOf(normalize(it.label)), emptyList())
                },
                missing = listOf(
                    "候选称谓 ${appellations.size} 个，超出并列上限 $MAX_OUTPUT_CANDIDATES；" +
                        "清单截断，需分批补充时代 / 阵营 / 亲属链证据后再消歧",
                ),
            )
        }

        // ⑦ 逐对评估：硬排除证据优先于正向分；被排除的称谓对绝不并簇。
        val pairs = mutableMapOf<Pair<Int, Int>, PairEvidence>()
        for (i in appellations.indices) {
            for (j in i + 1..<appellations.size) {
                pairs[i to j] = assessPair(appellations[i], appellations[j], coWindow)
            }
        }

        // 并簇：未被硬排除且正向分达阈值，按并查集归到同一实体。
        val unionFind = UnionFind(appellations.size)
        for ((indexPair, evidence) in pairs) {
            val (i, j) = indexPair
            if (!evidence.excluded && evidence.score >= minEvidence) {
                unionFind.union(i, j)
            }
        }

        val clusters = unionFind.clusters()
        val entities = clusters.map { members -> buildEntity(members.map { appellations[it] }) }

        // ⑧ 单簇：全部称谓归并为同一实体。
        if (entities.size == 1) {
            val entity = entities.first()
            return PersonDisambiguationResult.Merged(entity, entity.aliases)
        }

        // 跨簇逐对回查：凡有一对跨簇称谓没有硬排除依据，即证据不足以把它们拆开。
        val exclusionByPair = pairs
        val unexplained = mutableListOf<Pair<PersonAppellation, PersonAppellation>>()
        val allReasons = mutableListOf<String>()
        clusters.forEachIndexed { ci, left ->
            clusters.drop(ci + 1).forEach { right ->
                left.forEach { i ->
                    right.forEach { j ->
                        val evidence = exclusionByPair[min(i, j) to max(i, j)]
                        // min / max 取自 kotlin.math（见文件头导入）；键为 Pair<Int, Int>，与 pairs 表键型一致。
                        if (evidence == null || !evidence.excluded) {
                            unexplained += appellations[i] to appellations[j]
                        } else {
                            allReasons += evidence.reasons
                        }
                    }
                }
            }
        }

        // ⑨ 跨簇皆有硬证据：同名 / 近名已按三条证据拆开。
        if (unexplained.isEmpty()) {
            return PersonDisambiguationResult.Disambiguated(
                lists = entities,
                reason = allReasons.distinct(),
            )
        }

        // ⑩ 余对缺证据：并列候选 + 缺哪条关键证据；不强并、不强拆。
        val candidates = clusters.map { members ->
            PersonDisambiguationCandidate(
                labels = members.map { normalize(appellations[it].label) },
                reasons = members.flatMap { m ->
                    pairs.filter { (k, v) -> (k.first == m || k.second == m) && v.excluded }
                        .flatMap { it.value.reasons }
                }.distinct(),
            )
        }
        val missing = missingEvidence(appellations, pairs, minEvidence)
        return PersonDisambiguationResult.InsufficientEvidence(candidates, missing)
    }

    /** 逐对评估：三条硬排除证据任一命中即排除；未排除时累加四条正向证据分。 */
    private fun assessPair(
        a: PersonAppellation,
        b: PersonAppellation,
        coWindow: Int,
    ): PairEvidence {
        val reasons = mutableListOf<String>()

        // 硬证据一：同时共现。同章且段距 ≤ 窗口即同场并存；同一人不能同时两处现身。
        if (coOccur(a, b, coWindow)) {
            reasons += "「${a.label}」与「${b.label}」在同一章同场并存（段距 ≤$coWindow），" +
                "同一人不能同时两处现身，判为两人"
        }

        // 硬证据二：时代 / 阵营冲突。分属相异阵营且同年活跃，判为两人；单侧年份 / 阵营未知不猜。
        if (campYearConflict(a, b)) {
            reasons += "「${a.label}」（${a.camp}，${a.activeYear} 年）与「${b.label}」" +
                "（${b.camp}，${b.activeYear} 年）分属敌对阵营且同年活跃，判为两人"
        }

        // 硬证据三：亲属链矛盾。同一称谓簇指向两个不同父亲，父子归属互斥，判为两人。
        if (fatherConflict(a, b)) {
            reasons += "「${a.label}」之父登记为「${a.father}」，「${b.label}」之父登记为「${b.father}」，" +
                "亲属链矛盾，判为两人"
        }

        if (reasons.isNotEmpty()) {
            return PairEvidence(excluded = true, reasons = reasons, score = 0)
        }

        var score = 0
        // 正向一：本名与异称类型互补。
        if (kindComplement(a.kind, b.kind)) score += SCORE_KIND_COMPLEMENT
        // 正向二：共享章节语境。
        if (sharedChapters(a, b).isNotEmpty()) score += SCORE_SHARED_CHAPTER
        // 正向三：父亲归属一致。
        if (alignedFather(a, b)) score += SCORE_FATHER_ALIGNED
        // 正向四：阵营一致。
        if (alignedCamp(a, b)) score += SCORE_CAMP_ALIGNED
        return PairEvidence(excluded = false, reasons = emptyList(), score = score)
    }

    /** 共现判定：任一对出现位置同章且落在同一段（段距在窗口内）即命中；章间不共现。 */
    internal fun coOccur(a: PersonAppellation, b: PersonAppellation, coWindow: Int): Boolean =
        a.occurrences.any { oa ->
            b.occurrences.any { ob ->
                oa.chapter == ob.chapter &&
                    kotlin.math.abs(oa.paragraph - ob.paragraph) < coWindow.coerceAtLeast(1)
            }
        }

    /** 阵营 / 时代冲突：两侧阵营均登记且相异，且两侧年份均登记且相同；任一未知即跳过本路判据。 */
    internal fun campYearConflict(a: PersonAppellation, b: PersonAppellation): Boolean {
        val campA = a.camp?.takeIf { it.isNotBlank() } ?: return false
        val campB = b.camp?.takeIf { it.isNotBlank() } ?: return false
        val yearA = a.activeYear ?: return false
        val yearB = b.activeYear ?: return false
        return campA != campB && yearA == yearB
    }

    /** 亲属链矛盾：两侧父亲均登记且相异；单侧未登记不构成矛盾。 */
    internal fun fatherConflict(a: PersonAppellation, b: PersonAppellation): Boolean {
        val fatherA = a.father?.takeIf { it.isNotBlank() } ?: return false
        val fatherB = b.father?.takeIf { it.isNotBlank() } ?: return false
        return fatherA != fatherB
    }

    /** 类型互补：一侧为本名、另一侧为五类异称之一；双侧同为异称或同为本名不记互补分。 */
    private fun kindComplement(left: AppellationKind, right: AppellationKind): Boolean =
        (left == AppellationKind.NAME) != (right == AppellationKind.NAME)

    /** 共享章节：章序集合交集；空白位置已在入口闸拦截，此处只做集合比对。 */
    private fun sharedChapters(a: PersonAppellation, b: PersonAppellation): List<Int> {
        val rightChapters = b.occurrences.map { it.chapter }.toSet()
        return a.occurrences.map { it.chapter }.filter { it in rightChapters }.distinct()
    }

    /** 父亲一致：两侧均登记且逐字相等。 */
    private fun alignedFather(a: PersonAppellation, b: PersonAppellation): Boolean {
        val fatherA = a.father?.takeIf { it.isNotBlank() } ?: return false
        val fatherB = b.father?.takeIf { it.isNotBlank() } ?: return false
        return fatherA == fatherB
    }

    /** 阵营一致：两侧均登记且逐字相等。 */
    private fun alignedCamp(a: PersonAppellation, b: PersonAppellation): Boolean {
        val campA = a.camp?.takeIf { it.isNotBlank() } ?: return false
        val campB = b.camp?.takeIf { it.isNotBlank() } ?: return false
        return campA == campB
    }

    /**
     * 实体落成：簇内成员按 频次降序 → 广度降序 → 本名优先 → 首见章序升序 → 称谓逐字序升序
     * 定主名；并列维度全部 tie-break 到称谓原文，保证同输入两次解析结果确定性一致。
     * 本名优先排在频次 / 广度之后：频次与广度都并列时，正名优先于异称作主名。
     */
    private fun buildEntity(members: List<PersonAppellation>): DisambiguatedEntity {
        val ranked = members.sortedWith(
            compareByDescending<PersonAppellation> { it.occurrences.size }
                .thenByDescending { it.occurrences.map { o -> o.chapter }.distinct().size }
                .thenBy { if (it.kind == AppellationKind.NAME) 0 else 1 }
                .thenBy { it.occurrences.minOf { o -> o.chapter } }
                .thenBy { normalize(it.label) },
        )
        val main = ranked.first()
        val aliases = ranked.drop(1).map { PersonAlias(normalize(it.label), it.kind) }
        return DisambiguatedEntity(
            mainName = normalize(main.label),
            mainKind = main.kind,
            aliases = aliases,
            frequency = main.occurrences.size,
            breadth = main.occurrences.map { it.chapter }.distinct().size,
        )
    }

    /** 缺项清单：按三条硬证据 + 正向阈值逐项回读缺哪条判据，供上层补证据定向。 */
    private fun missingEvidence(
        appellations: List<PersonAppellation>,
        pairs: Map<Pair<Int, Int>, PairEvidence>,
        minEvidence: Int,
    ): List<String> {
        val missing = mutableListOf<String>()

        val anyCoOccurrence = pairs.values.any { evidence ->
            evidence.reasons.any { it.contains("并存") }
        }
        if (!anyCoOccurrence) {
            missing += "缺共现证据：共现窗口内未观察到两称谓同章并存，无法用同时现身排除同人"
        }

        val campYearRegistered = appellations.all { it.camp != null && it.activeYear != null }
        if (!campYearRegistered) {
            missing += "缺时代 / 阵营判据：阵营或活跃年份未全量登记，无法判定敌对阵营同年冲突"
        }

        val fatherRegistered = appellations.all { it.father != null }
        if (!fatherRegistered) {
            missing += "缺亲属链判据：父亲归属未全量登记，无法判定父子归属矛盾"
        }

        missing += "正向归并证据未达阈值 $minEvidence（互补 / 共享章节 / 父亲一致 / 阵营一致），证据不足不强并"
        return missing
    }

    /** 文本归一：去首尾空白、剥内部空白；归一后为空返回 null 的口径沿用 W57，本层只到 trim 层级。 */
    internal fun normalize(raw: String): String =
        raw.trim().filterNot { it.isWhitespace() }

    /** 逐对评估中间结果：是否硬排除、排除理由、正向分；对外映射到 sealed 四态。 */
    private data class PairEvidence(
        val excluded: Boolean,
        val reasons: List<String>,
        val score: Int,
    )

    /** 并查集：簇内归并的最小结构；只做 union 与取簇，不持有业务字段。 */
    private class UnionFind(size: Int) {
        private val parent = IntArray(size) { it }

        /** 合并两元素所在簇；路径压缩保证同输入簇划分确定。 */
        fun union(a: Int, b: Int) {
            val ra = find(a)
            val rb = find(b)
            if (ra != rb) parent[ra] = rb
        }

        private fun find(x: Int): Int {
            var cur = x
            while (parent[cur] != cur) {
                parent[cur] = parent[parent[cur]]
                cur = parent[cur]
            }
            return cur
        }

        /** 取簇：按成员最小下标排序输出，簇间顺序确定可复现。 */
        fun clusters(): List<List<Int>> {
            val buckets = mutableMapOf<Int, MutableList<Int>>()
            for (i in parent.indices) {
                buckets.getOrPut(find(i)) { mutableListOf() } += i
            }
            return buckets.values.map { it.sorted() }.sortedBy { it.first() }
        }
    }
}
