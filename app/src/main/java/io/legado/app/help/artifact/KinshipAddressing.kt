package io.legado.app.help.artifact

/**
 * 人物称谓与亲属关系推算纯函数（A 段写码期纯新增；W90）。分工：W57 [PersonProfileMerge]
 * 管档案字段合并与冲突留痕，本层不建档不消歧；W77 [ArtifactGraphQuery] 管最短路与邻居聚合，
 * 本层不推边不找通路，只把已登记路径翻译成「A 唤 B 作什么」。无状态、无 IO、不联网；称谓表
 * 为内置常量 [KIN_TERM_CLUSTERS]，依据传统汉族父系宗族通行口径（《尔雅·释亲》《礼记·丧服》），
 * 不引外部表。辈分随 [GenerationTier]、来系随 [LineageSide] 回读；堂表区分到三服以内；
 * 拟制单列 [KinshipAddressingResult.Fictive] 不作血缘计。纯 JVM，不 import Android / ui 包，
 * 边界全部进 sealed 结果，禁 null 兜底、禁静默降级。
 */

/** 性别登记；[UNKNOWN] 表达未登记，需要性别的称谓分支遇此即显式拒入。 */
enum class KinGender { MALE, FEMALE, UNKNOWN }

/** 长幼排行；兄弟姐妹 / 堂表亲称谓按此区分，[UNKNOWN] 表达未登记排行。 */
enum class AgeOrder { ELDER, YOUNGER, UNKNOWN }

/** 关系分支：血缘 / 姻亲 / 拟制；拟制不计入血缘推算，单独出 Fictive 态。 */
enum class KinBranch {
    /** 血亲：父子、祖孙、兄弟姊妹、堂表等由出生血缘结成。 */
    BLOOD,
    /** 姻亲：由婚姻结成，如配偶、配偶父母。 */
    AFFINE,
    /** 拟制：结拜、义亲、干亲，形式上如亲而无血缘，单列标注。 */
    FICTIVE,
}

/**
 * 已登记亲属关系边类型注册表；[wire] 为展示名，[branch] 标定分支。未登记键由入口闸拦到
 * [KinshipAddressingResult.InsufficientData]，不在推算期猜句式。
 */
enum class KinRelation(
    /** 中文展示名，理由清单与留痕以此为准。 */
    val wire: String,
    /** 分支归类：决定走血亲 / 姻亲推算还是拟制单标。 */
    val branch: KinBranch,
) {
    /** 上溯一步男性长辈：A 的父亲。 */
    PARENT_MALE("父", KinBranch.BLOOD),
    /** 上溯一步女性长辈：A 的母亲。 */
    PARENT_FEMALE("母", KinBranch.BLOOD),
    /** 下衍一步男性晚辈：A 的儿子。 */
    CHILD_MALE("子", KinBranch.BLOOD),
    /** 下衍一步女性晚辈：A 的女儿。 */
    CHILD_FEMALE("女", KinBranch.BLOOD),
    /** 平辈年长男性：兄。 */
    SIBLING_OLDER_MALE("兄", KinBranch.BLOOD),
    /** 平辈年幼男性：弟。 */
    SIBLING_YOUNGER_MALE("弟", KinBranch.BLOOD),
    /** 平辈年长女性：姐。 */
    SIBLING_OLDER_FEMALE("姐", KinBranch.BLOOD),
    /** 平辈年幼女性：妹。 */
    SIBLING_YOUNGER_FEMALE("妹", KinBranch.BLOOD),
    /** 配偶；称谓按 B 方性别分夫 / 妻，属姻亲。 */
    SPOUSE("配偶", KinBranch.AFFINE),
    /** 结拜兄弟；长幼按步上 [AgeOrder]，拟制不计血缘。 */
    SWORN_BROTHER("结拜兄弟", KinBranch.FICTIVE),
    /** 结拜姊妹；长幼按步上 [AgeOrder]，拟制不计血缘。 */
    SWORN_SISTER("结拜姐妹", KinBranch.FICTIVE),
    /** 义父母；称谓按 B 方性别分义父 / 义母，拟制不计血缘。 */
    ADOPTIVE_PARENT("义父母", KinBranch.FICTIVE),
    /** 义子女；称谓按 B 方性别分义子 / 义女，拟制不计血缘。 */
    ADOPTIVE_CHILD("义子女", KinBranch.FICTIVE),
    /** 干爹 / 干娘；称谓按 B 方性别分干爹 / 干娘，拟制不计血缘。 */
    GOD_PARENT("干亲长辈", KinBranch.FICTIVE),
    /** 干儿 / 干女；称谓按 B 方性别分干儿 / 干女，拟制不计血缘。 */
    GOD_CHILD("干亲晚辈", KinBranch.FICTIVE),
    ;

    companion object {
        /** 按登记键（枚举名）逐字反查；未登记返回 null，交入口闸走显式分支。 */
        fun byKey(key: String): KinRelation? = entries.firstOrNull { it.name == key }
    }
}

/** 辈分三档；长辈 / 平辈 / 晚辈随结果回读，展示层与排序以此为准。 */
enum class GenerationTier { ELDER, PEER, JUNIOR }

/** 来系区分：父系 / 母系 / 姻亲 / 平辈未分系；堂表与祖辈称谓据此区分。 */
enum class LineageSide { PATERNAL, MATERNAL, AFFINE, NONE }

/**
 * 人物快照（注入只读一行；性别缺省 [KinGender.UNKNOWN]，不补默认性别）。
 * @param name 正名；trim 后逐字比对，空白即不可立档，整条拒入。
 * @param gender 性别；需要性别的称谓分支遇 [KinGender.UNKNOWN] 走显式拒入分支。
 */
data class KinPerson(
    val name: String,
    val gender: KinGender = KinGender.UNKNOWN,
)

/**
 * 路径一步：从当前人物到下一位亲属的已登记关系边。
 * @param relation 登记键，取 [KinRelation] 枚举名；未登记键入口即拦 InsufficientData。
 * @param order 长幼排行；兄弟姐妹 / 堂表亲 / 结拜兄弟姊妹步骤用，其余默认 [AgeOrder.UNKNOWN]。
 */
data class KinStep(
    val relation: String,
    val order: AgeOrder = AgeOrder.UNKNOWN,
)

/** 推算结果 sealed 五态：五种出口一一对应一条边界分支，禁 null、禁裸抛、禁静默降级。 */
sealed interface KinshipAddressingResult {

    /** 称谓确定唯一：[term] 为 A 唤 B 的称谓，[path] 原样回读；[tier] 辈分，[side] 来系。 */
    data class Addressed(
        val term: String,
        val path: List<KinStep>,
        val tier: GenerationTier,
        val side: LineageSide,
    ) : KinshipAddressingResult

    /** 多称并列：[terms] 为原著不同章异称簇（首条为主称），[reason] 记并列依据；不拆成多条关系。 */
    data class AddressedMultiple(
        val terms: List<String>,
        val reason: String,
        val tier: GenerationTier,
        val side: LineageSide,
    ) : KinshipAddressingResult

    /** 拟制关系：[term] 为义 / 干 / 结拜称谓，[path] 原样回读；不作血缘计，不入血亲桶。 */
    data class Fictive(
        val term: String,
        val path: List<KinStep>,
    ) : KinshipAddressingResult

    /** 非血亲可推算关系：同一人、组合未登记、超出三服等；[reason] 记拒绝依据。 */
    data class Unrelated(val reason: String) : KinshipAddressingResult

    /** 数据不足：路径为空、类型未登记、性别 / 排行缺失、人物名空白等；[reason] 记拒入依据。 */
    data class InsufficientData(val reason: String) : KinshipAddressingResult
}

/** 称谓推算门面；无状态、无 IO，全部判定基于注入快照。阈值、称谓簇集中在本对象常量区。 */
object KinshipAddressing {

    /**
     * 三服上限：路径边数 ≤ 此值才推算堂表以内称谓；超出按 Unrelated 拒绝。取 3 的依据：
     * 堂表亲最远三跳可及（父 / 母 → 伯叔舅姨 → 堂表兄弟姊妹），三跳以外属远亲，不猜称谓。
     */
    const val MAX_KIN_HOPS: Int = 3

    /** 称谓簇内置常量表：键为登记关系，值为原著通行异称并列（首条为主称）。依据《尔雅·释亲》
     * 《礼记·丧服》父系宗族通行称谓，仅收三服以内常用称法；不联网、不引外部表。 */
    internal val KIN_TERM_CLUSTERS: Map<KinRelation, List<String>> = mapOf(
        // 父 / 母 / 子 / 女 / 弟 / 妹 为单称唯一出口；长幼平辈中的兄长、姐姐才收原著异称并列。
        KinRelation.PARENT_MALE to listOf("父"),
        KinRelation.PARENT_FEMALE to listOf("母"),
        KinRelation.CHILD_MALE to listOf("子"),
        KinRelation.CHILD_FEMALE to listOf("女"),
        KinRelation.SIBLING_OLDER_MALE to listOf("兄长", "大兄", "家兄"),
        KinRelation.SIBLING_YOUNGER_MALE to listOf("弟"),
        KinRelation.SIBLING_OLDER_FEMALE to listOf("姐", "姊姊"),
        KinRelation.SIBLING_YOUNGER_FEMALE to listOf("妹"),
    )

    /**
     * 推算入口：按五态返回结论。分支顺序即拦截优先级：人物名空白 → 同一人 → 路径为空 →
     * 类型未登记 → 超三服 → 拟制单标 → 血亲 / 姻亲模式匹配；匹配不上走 Unrelated，
     * 缺性别 / 排行走 InsufficientData。
     */
    fun address(a: KinPerson, b: KinPerson, steps: List<KinStep>): KinshipAddressingResult {
        val aName = a.name.trim()
        val bName = b.name.trim()

        // ① 人物名空白：不可立档，区别于「有名字但查不到关系」。
        if (aName.isEmpty() || bName.isEmpty()) {
            return KinshipAddressingResult.InsufficientData("人物姓名空白，无法推算称谓；快照须带可回读的正名")
        }

        // ② 两人同一人：自我无跨人物亲属路径，不走「无关系通路」口径。
        if (aName == bName) {
            return KinshipAddressingResult.Unrelated("两人为同一人「$aName」，无跨人物亲属路径可推算称谓")
        }

        // ③ 路径为空：没有任何一步关系可走；区别于「有路径但组合未登记」。
        if (steps.isEmpty()) {
            return KinshipAddressingResult.InsufficientData("关系路径为空，无可推算的血缘 / 姻亲步骤")
        }

        // ④ 类型未登记：逐键反查注册表，未登记键逐条列入理由，不在推算期猜句式。
        val unknownKeys = steps.map { it.relation.trim() }.filter { KinRelation.byKey(it) == null }
        if (unknownKeys.isNotEmpty()) {
            return KinshipAddressingResult.InsufficientData(
                "关系类型「${unknownKeys.distinct().joinToString("、")}」未登记入亲属称谓注册表",
            )
        }

        val relations = steps.map { KinRelation.byKey(it.relation.trim())!! }

        // ⑤ 路径超三服：边数超出上限即拒，不向外推远亲称谓。
        if (relations.size > MAX_KIN_HOPS) {
            return KinshipAddressingResult.Unrelated(
                "路径 ${relations.size} 跳，超出三服上限 $MAX_KIN_HOPS 跳；三服以外亲属本层不推算称谓",
            )
        }

        // ⑥ 拟制单标：任一步为结拜 / 义亲 / 干亲，整条路径按拟制出 Fictive，不作血缘计。
        val fictiveIndex = relations.indexOfFirst { it.branch == KinBranch.FICTIVE }
        if (fictiveIndex >= 0) {
            return resolveFictive(steps, steps[fictiveIndex], relations[fictiveIndex], b)
        }

        // ⑦ 血亲 / 姻亲模式匹配；内部把缺数据与组合未登记分成两个出口。
        return when (val resolution = resolveBloodOrAffine(a, b, steps, relations)) {
            is Resolution.Resolved -> composeAddressed(resolution, steps)
            is Resolution.Missing -> KinshipAddressingResult.InsufficientData(resolution.reason)
            is Resolution.NoMatch -> KinshipAddressingResult.Unrelated(resolution.reason)
        }
    }

    /** 称谓簇落成 Addressed / AddressedMultiple：单称唯一出 Addressed，多称并列出 AddressedMultiple。 */
    private fun composeAddressed(
        resolution: Resolution.Resolved,
        steps: List<KinStep>,
    ): KinshipAddressingResult {
        val terms = resolution.terms
        return if (terms.size == 1) {
            KinshipAddressingResult.Addressed(terms.first(), steps, resolution.tier, resolution.side)
        } else {
            KinshipAddressingResult.AddressedMultiple(
                terms = terms,
                reason = "同一关系在原著不同章存在多种称法并列：${terms.joinToString("、")}；" +
                    "首条为通行主称，其余为异称留痕，不按出现顺序择一",
                tier = resolution.tier,
                side = resolution.side,
            )
        }
    }

    /** 血亲 / 姻亲路径匹配入口：按跳数分派一步 / 两步 / 三步模式表。 */
    private fun resolveBloodOrAffine(
        a: KinPerson,
        b: KinPerson,
        steps: List<KinStep>,
        relations: List<KinRelation>,
    ): Resolution = when (relations.size) {
        1 -> resolveSingle(relations.first(), b)
        2 -> resolvePair(a, relations[0], relations[1])
        3 -> resolveTriple(relations, steps)
        else -> Resolution.NoMatch("路径 ${relations.size} 跳组合未登记称谓模式表")
    }

    /** 一步直边：血亲平辈 / 上下辈 + 配偶姻亲；称谓取内置称谓簇。 */
    private fun resolveSingle(rel: KinRelation, b: KinPerson): Resolution = when (rel) {
        KinRelation.PARENT_MALE -> Resolution.Resolved(cluster(rel), GenerationTier.ELDER, LineageSide.PATERNAL)
        KinRelation.PARENT_FEMALE -> Resolution.Resolved(cluster(rel), GenerationTier.ELDER, LineageSide.MATERNAL)
        KinRelation.CHILD_MALE -> Resolution.Resolved(cluster(rel), GenerationTier.JUNIOR, LineageSide.NONE)
        KinRelation.CHILD_FEMALE -> Resolution.Resolved(cluster(rel), GenerationTier.JUNIOR, LineageSide.NONE)
        KinRelation.SIBLING_OLDER_MALE -> Resolution.Resolved(cluster(rel), GenerationTier.PEER, LineageSide.NONE)
        KinRelation.SIBLING_YOUNGER_MALE -> Resolution.Resolved(cluster(rel), GenerationTier.PEER, LineageSide.NONE)
        KinRelation.SIBLING_OLDER_FEMALE -> Resolution.Resolved(cluster(rel), GenerationTier.PEER, LineageSide.NONE)
        KinRelation.SIBLING_YOUNGER_FEMALE -> Resolution.Resolved(cluster(rel), GenerationTier.PEER, LineageSide.NONE)
        KinRelation.SPOUSE -> when (b.gender) {
            KinGender.MALE -> Resolution.Resolved(listOf("夫"), GenerationTier.PEER, LineageSide.AFFINE)
            KinGender.FEMALE -> Resolution.Resolved(listOf("妻"), GenerationTier.PEER, LineageSide.AFFINE)
            KinGender.UNKNOWN -> Resolution.Missing("配偶称谓需登记 B 方性别，当前性别信息缺失")
        }
        // 拟制边在入口⑥已拦截；余下未覆盖的一步类型按组合未登记交 NoMatch。
        else -> Resolution.NoMatch("一步关系「${rel.wire}」未登记称谓模式")
    }

    /** 两步路径：祖辈、伯叔姑舅姨、侄甥、孙辈、配偶父母（姻亲）。 */
    private fun resolvePair(
        a: KinPerson,
        first: KinRelation,
        second: KinRelation,
    ): Resolution = when {
        // 祖辈：父之父 / 父之母 / 母之父 / 母之母，父系母系分别立称。
        first == KinRelation.PARENT_MALE && second == KinRelation.PARENT_MALE ->
            Resolution.Resolved(listOf("祖父"), GenerationTier.ELDER, LineageSide.PATERNAL)
        first == KinRelation.PARENT_MALE && second == KinRelation.PARENT_FEMALE ->
            Resolution.Resolved(listOf("祖母"), GenerationTier.ELDER, LineageSide.PATERNAL)
        first == KinRelation.PARENT_FEMALE && second == KinRelation.PARENT_MALE ->
            Resolution.Resolved(listOf("外祖父"), GenerationTier.ELDER, LineageSide.MATERNAL)
        first == KinRelation.PARENT_FEMALE && second == KinRelation.PARENT_FEMALE ->
            Resolution.Resolved(listOf("外祖母"), GenerationTier.ELDER, LineageSide.MATERNAL)
        // 父辈同辈：父之兄 / 弟为伯叔，父之姊妹为姑，母之兄弟为舅，母之姊妹为姨。
        first == KinRelation.PARENT_MALE && second == KinRelation.SIBLING_OLDER_MALE ->
            Resolution.Resolved(listOf("伯父"), GenerationTier.ELDER, LineageSide.PATERNAL)
        first == KinRelation.PARENT_MALE && second == KinRelation.SIBLING_YOUNGER_MALE ->
            Resolution.Resolved(listOf("叔父"), GenerationTier.ELDER, LineageSide.PATERNAL)
        first == KinRelation.PARENT_MALE && second.isSister() ->
            Resolution.Resolved(listOf("姑母"), GenerationTier.ELDER, LineageSide.PATERNAL)
        first == KinRelation.PARENT_FEMALE && second.isBrother() ->
            Resolution.Resolved(listOf("舅父"), GenerationTier.ELDER, LineageSide.MATERNAL)
        first == KinRelation.PARENT_FEMALE && second.isSister() ->
            Resolution.Resolved(listOf("姨母"), GenerationTier.ELDER, LineageSide.MATERNAL)
        // 兄弟姊妹之下衍：兄弟之子 / 女为侄，姊妹之子 / 女为甥。
        first.isBrother() && second == KinRelation.CHILD_MALE ->
            Resolution.Resolved(listOf("侄"), GenerationTier.JUNIOR, LineageSide.NONE)
        first.isBrother() && second == KinRelation.CHILD_FEMALE ->
            Resolution.Resolved(listOf("侄女"), GenerationTier.JUNIOR, LineageSide.NONE)
        first.isSister() && second == KinRelation.CHILD_MALE ->
            Resolution.Resolved(listOf("甥"), GenerationTier.JUNIOR, LineageSide.NONE)
        first.isSister() && second == KinRelation.CHILD_FEMALE ->
            Resolution.Resolved(listOf("甥女"), GenerationTier.JUNIOR, LineageSide.NONE)
        // 孙辈：子之子 / 女为孙，女之子 / 女为外孙，来系随母系标外家。
        first == KinRelation.CHILD_MALE && second == KinRelation.CHILD_MALE ->
            Resolution.Resolved(listOf("孙"), GenerationTier.JUNIOR, LineageSide.PATERNAL)
        first == KinRelation.CHILD_MALE && second == KinRelation.CHILD_FEMALE ->
            Resolution.Resolved(listOf("孙女"), GenerationTier.JUNIOR, LineageSide.PATERNAL)
        first == KinRelation.CHILD_FEMALE && second == KinRelation.CHILD_MALE ->
            Resolution.Resolved(listOf("外孙"), GenerationTier.JUNIOR, LineageSide.MATERNAL)
        first == KinRelation.CHILD_FEMALE && second == KinRelation.CHILD_FEMALE ->
            Resolution.Resolved(listOf("外孙女"), GenerationTier.JUNIOR, LineageSide.MATERNAL)
        // 配偶父母（姻亲）：妻视角称夫之父公公、夫之母婆母；夫视角称妻之父岳父、妻之母岳母。
        first == KinRelation.SPOUSE && second == KinRelation.PARENT_MALE -> when (a.gender) {
            KinGender.FEMALE -> Resolution.Resolved(listOf("公公"), GenerationTier.ELDER, LineageSide.AFFINE)
            KinGender.MALE -> Resolution.Resolved(listOf("岳父"), GenerationTier.ELDER, LineageSide.AFFINE)
            KinGender.UNKNOWN -> Resolution.Missing("配偶之父称谓需登记 A 方性别以区分夫方 / 妻方，当前性别信息缺失")
        }
        first == KinRelation.SPOUSE && second == KinRelation.PARENT_FEMALE -> when (a.gender) {
            KinGender.FEMALE -> Resolution.Resolved(listOf("婆母"), GenerationTier.ELDER, LineageSide.AFFINE)
            KinGender.MALE -> Resolution.Resolved(listOf("岳母"), GenerationTier.ELDER, LineageSide.AFFINE)
            KinGender.UNKNOWN -> Resolution.Missing("配偶之母称谓需登记 A 方性别以区分夫方 / 妻方，当前性别信息缺失")
        }

        else -> Resolution.NoMatch("两步路径「${first.wire} → ${second.wire}」未登记称谓模式")
    }

    /** 三步路径：堂表亲（三服以内）+ 曾祖辈 / 曾孙辈；堂表称谓按 B 方性别与末步排行立称。 */
    private fun resolveTriple(relations: List<KinRelation>, steps: List<KinStep>): Resolution {
        val (root, middle, leaf) = relations
        val leafOrder = steps.last().order
        return when {
            // 堂亲：父之兄弟之子 / 女；父系一线，来系标父系。
            root == KinRelation.PARENT_MALE && middle.isBrother() && leaf.isChild() ->
                cousinResolution("堂", leaf, leafOrder, LineageSide.PATERNAL)
            // 表亲：姑表（父之姊妹后）、舅表（母之兄弟后）、姨表（母之姊妹后），统称表。
            root == KinRelation.PARENT_MALE && middle.isSister() && leaf.isChild() ->
                cousinResolution("表", leaf, leafOrder, LineageSide.MATERNAL)
            root == KinRelation.PARENT_FEMALE && middle.isBrother() && leaf.isChild() ->
                cousinResolution("表", leaf, leafOrder, LineageSide.MATERNAL)
            root == KinRelation.PARENT_FEMALE && middle.isSister() && leaf.isChild() ->
                cousinResolution("表", leaf, leafOrder, LineageSide.MATERNAL)
            // 曾祖辈：父之父之父 / 母；母之父之父 / 母（外曾祖辈）。
            root == KinRelation.PARENT_MALE && middle == KinRelation.PARENT_MALE && leaf == KinRelation.PARENT_MALE ->
                Resolution.Resolved(listOf("曾祖父"), GenerationTier.ELDER, LineageSide.PATERNAL)
            root == KinRelation.PARENT_MALE && middle == KinRelation.PARENT_MALE && leaf == KinRelation.PARENT_FEMALE ->
                Resolution.Resolved(listOf("曾祖母"), GenerationTier.ELDER, LineageSide.PATERNAL)
            root == KinRelation.PARENT_FEMALE && middle == KinRelation.PARENT_MALE && leaf == KinRelation.PARENT_MALE ->
                Resolution.Resolved(listOf("外曾祖父"), GenerationTier.ELDER, LineageSide.MATERNAL)
            root == KinRelation.PARENT_FEMALE && middle == KinRelation.PARENT_MALE && leaf == KinRelation.PARENT_FEMALE ->
                Resolution.Resolved(listOf("外曾祖母"), GenerationTier.ELDER, LineageSide.MATERNAL)
            // 曾孙辈：子之子之子 / 女。
            root == KinRelation.CHILD_MALE && middle == KinRelation.CHILD_MALE && leaf == KinRelation.CHILD_MALE ->
                Resolution.Resolved(listOf("曾孙"), GenerationTier.JUNIOR, LineageSide.PATERNAL)
            root == KinRelation.CHILD_MALE && middle == KinRelation.CHILD_MALE && leaf == KinRelation.CHILD_FEMALE ->
                Resolution.Resolved(listOf("曾孙女"), GenerationTier.JUNIOR, LineageSide.PATERNAL)

            else -> Resolution.NoMatch("三步路径「${root.wire} → ${middle.wire} → ${leaf.wire}」未登记称谓模式")
        }
    }

    /** 堂 / 表称谓拼装：前缀（堂 / 表）+ 按 B 方性别与排行取兄 / 弟 / 姐 / 妹；排行未登记即拒入。 */
    private fun cousinResolution(
        prefix: String,
        leaf: KinRelation,
        order: AgeOrder,
        side: LineageSide,
    ): Resolution {
        val core = when (leaf) {
            KinRelation.CHILD_MALE -> when (order) {
                AgeOrder.ELDER -> "兄"
                AgeOrder.YOUNGER -> "弟"
                AgeOrder.UNKNOWN ->
                    return Resolution.Missing("堂表亲为男性，排行长幼信息缺失，无法区分堂（表）兄 / 弟")
            }
            KinRelation.CHILD_FEMALE -> when (order) {
                AgeOrder.ELDER -> "姐"
                AgeOrder.YOUNGER -> "妹"
                AgeOrder.UNKNOWN ->
                    return Resolution.Missing("堂表亲为女性，排行长幼信息缺失，无法区分堂（表）姐 / 妹")
            }
            else -> return Resolution.NoMatch("堂表亲末步「${leaf.wire}」既非子亦非女，模式不闭合")
        }
        return Resolution.Resolved(listOf(prefix + core), GenerationTier.PEER, side)
    }

    /**
     * 拟制称谓解析：结拜按长幼，义 / 干亲按 B 方性别；性别缺失走 InsufficientData。
     * [wholePath] 为注入整条路径原样回读，[step] 为命中拟制分支的那一步。
     */
    private fun resolveFictive(
        wholePath: List<KinStep>,
        step: KinStep,
        rel: KinRelation,
        b: KinPerson,
    ): KinshipAddressingResult {
        val term: String = when (rel) {
            KinRelation.SWORN_BROTHER -> when (step.order) {
                AgeOrder.ELDER -> "义兄"
                AgeOrder.YOUNGER -> "义弟"
                AgeOrder.UNKNOWN -> "结义兄弟"
            }
            KinRelation.SWORN_SISTER -> when (step.order) {
                AgeOrder.ELDER -> "义姐"
                AgeOrder.YOUNGER -> "义妹"
                AgeOrder.UNKNOWN -> "结义姊妹"
            }
            KinRelation.ADOPTIVE_PARENT -> when (b.gender) {
                KinGender.MALE -> "义父"
                KinGender.FEMALE -> "义母"
                KinGender.UNKNOWN ->
                    return KinshipAddressingResult.InsufficientData("义父母称谓需登记 B 方性别，当前性别信息缺失")
            }
            KinRelation.ADOPTIVE_CHILD -> when (b.gender) {
                KinGender.MALE -> "义子"
                KinGender.FEMALE -> "义女"
                KinGender.UNKNOWN ->
                    return KinshipAddressingResult.InsufficientData("义子女称谓需登记 B 方性别，当前性别信息缺失")
            }
            KinRelation.GOD_PARENT -> when (b.gender) {
                KinGender.MALE -> "干爹"
                KinGender.FEMALE -> "干娘"
                KinGender.UNKNOWN ->
                    return KinshipAddressingResult.InsufficientData("干亲长辈称谓需登记 B 方性别，当前性别信息缺失")
            }
            KinRelation.GOD_CHILD -> when (b.gender) {
                KinGender.MALE -> "干儿"
                KinGender.FEMALE -> "干女"
                KinGender.UNKNOWN ->
                    return KinshipAddressingResult.InsufficientData("干亲晚辈称谓需登记 B 方性别，当前性别信息缺失")
            }
            // 血亲 / 姻亲类型不可能走到这里（入口⑥只挑 FICTIVE 分支）；兜底显式拒入。
            else -> return KinshipAddressingResult.InsufficientData("拟制关系类型「${rel.wire}」未登记称谓")
        }
        return KinshipAddressingResult.Fictive(term, wholePath)
    }

    /** 取内置称谓簇；未挂簇的关系回退单称 [KinRelation.wire]，不伪造异称。 */
    private fun cluster(rel: KinRelation): List<String> =
        KIN_TERM_CLUSTERS[rel] ?: listOf(rel.wire)

    /** 男性平辈谓词：兄或弟。 */
    private fun KinRelation.isBrother(): Boolean =
        this == KinRelation.SIBLING_OLDER_MALE || this == KinRelation.SIBLING_YOUNGER_MALE

    /** 女性平辈谓词：姐或妹。 */
    private fun KinRelation.isSister(): Boolean =
        this == KinRelation.SIBLING_OLDER_FEMALE || this == KinRelation.SIBLING_YOUNGER_FEMALE

    /** 下衍晚辈谓词：子或女。 */
    private fun KinRelation.isChild(): Boolean =
        this == KinRelation.CHILD_MALE || this == KinRelation.CHILD_FEMALE

    /** 推算内部结论三态：已解析 / 缺数据 / 组合未登记；对外再映射到 sealed 五态。 */
    private sealed interface Resolution {

        /** 称谓已解析：称谓簇 + 辈分 + 来系。 */
        data class Resolved(val terms: List<String>, val tier: GenerationTier, val side: LineageSide) : Resolution

        /** 缺性别 / 排行等必要信息；对外出 InsufficientData。 */
        data class Missing(val reason: String) : Resolution

        /** 路径组合未登记称谓模式；对外出 Unrelated。 */
        data class NoMatch(val reason: String) : Resolution
    }
}
