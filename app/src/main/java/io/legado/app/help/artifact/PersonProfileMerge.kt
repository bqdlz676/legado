package io.legado.app.help.artifact

/**
 * 多源人物档案合并与冲突标注纯函数（A 段写码期纯新增；W43 [ArtifactRelationInference]
 * 的同名消歧口径、W25 [ArtifactCitationCheck] 的出处校验只读参考，不反向写回既有契约）。
 *
 * ## 职责边界
 *
 * 人物条目由调用方以注入只读快照 [PersonSource] 列表传入；本层不内置人物年谱库、不扫库表、
 * 不联网。合并只做字段级取信、冲突留痕与四态判定：不静默择一，冲突字段的全部候选与来源
 * 原样保留；边界（空来源 / 来源标识空白 / 字段全空 / 籍贯矛盾 / 生卒颠倒 / 字段残缺）一律
 * 落到 sealed 分支，禁 null 兜底、禁空白态。
 *
 * ## 取信口径
 *
 * 字段位次：原著（一手记载）> 注疏（后人考订）> 工具书（汇编三手）。同一字段出现多个
 * 相异值时，按位次采纳首条，其余值连同来源写进 [PersonFieldConflict]，不按出现顺序取首条。
 *
 * 纯 JVM：不 import Android / Compose / ui 包，普通 JVM 单测可直接构造快照断言。
 */

/** 人物档案七项字段；缺字段清单、冲突归桶、来源追溯均按本枚举逐项标注，禁止空串冒充齐全。 */
enum class PersonField(
    /** 中文展示名，缺字段清单与冲突注记以此为准。 */
    val wire: String,
) {
    /** 正名（姓名）；立档锚点，无正名不得建档。 */
    NAME("姓名"),

    /** 字；古人于名之外另取的表字，可缺。 */
    STYLE("字"),

    /** 号；别号 / 自号，可缺。 */
    COURTESY("号"),

    /** 生卒年；生年、卒年成对登记，可单侧缺失，颠倒记异常。 */
    LIFESPAN("生卒年"),

    /** 籍贯；与同名条目互斥：籍贯相左即判两人。 */
    NATIVE_PLACE("籍贯"),

    /** 职官；仕宦履历中的官职称谓，可缺。 */
    OFFICE("职官"),

    /** 关系；亲族 / 师友 / 从属等关联清单，跨源去重并集，不计入缺字段。 */
    RELATION("关系"),
    ;

    companion object {
        /** 七项固定顺序；缺字段遍历与冲突归桶按此序，避免各分支顺序漂移。 */
        val ORDERED: List<PersonField> = entries.toList()
    }
}

/** 人物档案来源类别；位次数字越小可信度越高，字段冲突时按此序采纳首条。 */
enum class PersonSourceKind(
    /** 中文展示名，候选留痕与冲突注记以此为准。 */
    val wire: String,
    /** 取信位次：0 原著 > 1 注疏 > 2 工具书；位次集中本枚举，改口径只改这里。 */
    val rank: Int,
) {
    /** 原著：一手原始记载，不经后人转述，字段取信优先级最高。 */
    ORIGINAL("原著", 0),

    /** 注疏：后人对原著的注解与考订，二手转述，位次次于原著。 */
    COMMENTARY("注疏", 1),

    /** 工具书：汇编整理而成的通书 / 辞典，三手汇总，位次最低。 */
    REFERENCE("工具书", 2),
    ;
}

/**
 * 单条来源的人物快照（注入只读；多出处 / 多异称全量保留，不取首条）。
 *
 * @param sourceId 来源标识（书名 + 篇卷两层，与 W25 出处口径一致）；空白即不可回源，整条拒绝。
 * @param kind 来源类别；决定字段冲突时的采纳位次。
 * @param name 正名；同指主名以此为准，异称不塞进本字段。
 * @param style 字；空串表达「未登记字」，不与 null 混用。
 * @param courtesy 号；空串表达「未登记号」。
 * @param birthYear 生年；null 表达生年未知，不用 0 或空串冒充。
 * @param deathYear 卒年；null 表达卒年未知；与生年同时非空时须卒 >= 生。
 * @param nativePlace 籍贯；与同名条目比对同一性的硬判据之一。
 * @param office 职官称谓；空串表达未登记。
 * @param relations 关系清单；跨源由合并层去重并集。
 */
data class PersonSource(
    val sourceId: String,
    val kind: PersonSourceKind,
    val name: String,
    val style: String = "",
    val courtesy: String = "",
    val birthYear: Int? = null,
    val deathYear: Int? = null,
    val nativePlace: String = "",
    val office: String = "",
    val relations: List<String> = emptyList(),
)

/** 单个字段的一条候选：原值 + 来源标识 + 来源类别；冲突时全部候选并列保留，不剥离来源。 */
data class PersonFieldCandidate(
    /** 来源标识，可回读到具体书篇。 */
    val sourceId: String,
    /** 来源类别，供展示层区分一手 / 二手 / 三手。 */
    val kind: PersonSourceKind,
    /** 归一后取值；年份候选渲染为可读串，便于冲突清单逐条回读。 */
    val value: String,
)

/**
 * 单字段冲突记录：采纳值 + 全部候选 + 一句依据。
 *
 * @param field 发生分歧的字段。
 * @param winning 按来源位次采纳的值；字段全空时为空串，不伪造取值。
 * @param candidates 全部候选（含未采纳者）与各自来源；禁止只留采纳值。
 * @param note 冲突依据一句中文，说明分歧项数与采纳口径。
 */
data class PersonFieldConflict(
    val field: PersonField,
    val winning: String,
    val candidates: List<PersonFieldCandidate>,
    val note: String,
)

/**
 * 合并后的人物档案；缺失字段为 null / 空清单，不补默认称谓、不猜生年。
 *
 * @param name 正名；立档锚点，非空。
 * @param style 字；无来源登记为 null。
 * @param courtesy 号；无来源登记为 null。
 * @param birthYear 生年；无登记或生卒颠倒被剔除时为 null。
 * @param deathYear 卒年；同生年口径。
 * @param nativePlace 籍贯；无登记为 null。
 * @param office 职官；无登记为 null。
 * @param relations 关系并集；去重后保留首见顺序。
 * @param provenance 字段 → 采纳值来源标识；追溯每条档案取值出自哪一源，RELATION 不入本图。
 */
data class MergedPersonProfile(
    val name: String,
    val style: String?,
    val courtesy: String?,
    val birthYear: Int?,
    val deathYear: Int?,
    val nativePlace: String?,
    val office: String?,
    val relations: List<String>,
    val provenance: Map<PersonField, String>,
)

/**
 * 人物合并结论；四类边界各占一个分支，不返回 null、不取首条近似、不用「基本一致」冒充合并。
 */
sealed interface PersonMergeResult {

    /** 档案成立：[profile] 为合并结果，[conflicts] 逐条字段分歧（无分歧时为空清单）。 */
    data class Merged(
        val profile: MergedPersonProfile,
        val conflicts: List<PersonFieldConflict>,
    ) : PersonMergeResult

    /**
     * 同一性不成立：[candidates] 保留全部快照（同名异实体 / 同名三义），[reasons] 记判定依据；
     * 不挑其中一条近似命中当成主档案。
     */
    data class Ambiguous(
        val candidates: List<PersonSource>,
        val reasons: List<String>,
    ) : PersonMergeResult

    /**
     * 档案可立名但字段残缺：[profile] 为已采纳部分，[missing] 列缺失字段（固定顺序），
     * [reason] 说明残缺口径；[conflicts] 为残缺部分上的分歧留痕，与 [Merged] 同口径，不丢候选。
     */
    data class PartialMerged(
        val profile: MergedPersonProfile,
        val missing: List<PersonField>,
        val reason: String,
        val conflicts: List<PersonFieldConflict> = emptyList(),
    ) : PersonMergeResult

    /** 数据不足：来源列表空 / 来源标识空白 / 字段全空 / 无正名；区别于「有数据但判不成同一人」。 */
    data class InsufficientData(val reason: String) : PersonMergeResult
}

/**
 * 人物档案合并纯函数入口；无状态、无 IO，全部判定基于注入快照。
 * 位次、归一规则集中在本对象与枚举常量区，改口径只改这里并回读 KDoc 依据。
 */
object PersonProfileMerge {

    /**
     * 合并入口：按 [PersonMergeResult] 四态返回结论。
     *
     * 分支顺序即拦截优先级：空来源 → 来源标识空白 → 字段全空 → 籍贯矛盾判两人 / 三义 →
     * 无正名 → 字段级取信与冲突留痕 → 缺字段降级 PartialMerged，否则 Merged。
     */
    fun merge(sources: List<PersonSource>): PersonMergeResult {
        // 1. 空来源：没有任何快照可合；区别于「有快照但查不到同名条目」。
        if (sources.isEmpty()) {
            return PersonMergeResult.InsufficientData("来源列表为空，无可合并的人物档案")
        }

        // 2. 来源标识空白：出处不可回源，整条拒绝；不用空串 / 书名号冒充来源。
        val blankIdIndexes = sources.mapIndexedNotNull { index, source ->
            index.takeIf { source.sourceId.isBlank() }
        }
        if (blankIdIndexes.isNotEmpty()) {
            return PersonMergeResult.InsufficientData(
                "第 ${blankIdIndexes.joinToString("、") { (it + 1).toString() }} 条来源标识空白，" +
                    "拒绝合并：人物字段须可回源到具体书篇",
            )
        }

        // 3. 字段全空：逐条七项皆空白，无可立档主体；不造空名档案。
        if (sources.all(::isEmptySource)) {
            return PersonMergeResult.InsufficientData("全部来源字段全空，无可立名的人物档案")
        }

        // 4. 籍贯矛盾：同名而籍贯相左，按 W43 同名异实体口径判为两人，不并入单一档案；
        //    籍贯达三个及以上即同名三义，候选全部保留交上层消歧。
        val places = sources.map { normalizeText(it.nativePlace) }.filterNotNull().distinct()
        if (places.size >= 2) {
            val reason = if (places.size >= 3) {
                "同名三义：籍贯「${places.joinToString("、")}」各异，${sources.size} 条快照分属不同人物，无法唯一合并"
            } else {
                "籍贯矛盾：「${places[0]}」与「${places[1]}」相左，按同名异实体判为两人，不并入单一档案"
            }
            return PersonMergeResult.Ambiguous(sources, listOf(reason))
        }

        // 5. 立名锚点：无任何正名则无法建档；不取字 / 号 / 籍贯冒充主名。
        val nameResolution = resolveText(sources, PersonField.NAME, PersonSource::name)
        if (nameResolution.adopted == null) {
            return PersonMergeResult.InsufficientData("无任何来源登记人物正名，无法立档")
        }

        // 6. 其余文本字段逐项取信；年份与关系单独走各自口径。
        val styleResolution = resolveText(sources, PersonField.STYLE, PersonSource::style)
        val courtesyResolution = resolveText(sources, PersonField.COURTESY, PersonSource::courtesy)
        val placeResolution = resolveText(sources, PersonField.NATIVE_PLACE, PersonSource::nativePlace)
        val officeResolution = resolveText(sources, PersonField.OFFICE, PersonSource::office)
        val lifespanResolution = resolveLifespan(sources)
        val relations = sources
            .flatMap { source -> source.relations.map(::normalizeText).filterNotNull() }
            .distinct()

        val profile = MergedPersonProfile(
            name = nameResolution.adopted!!,
            style = styleResolution.adopted,
            courtesy = courtesyResolution.adopted,
            birthYear = lifespanResolution.birth,
            deathYear = lifespanResolution.death,
            nativePlace = placeResolution.adopted,
            office = officeResolution.adopted,
            relations = relations,
            provenance = buildProvenance(
                nameResolution, styleResolution, courtesyResolution,
                placeResolution, officeResolution, lifespanResolution,
            ),
        )

        val conflicts = listOfNotNull(
            nameResolution.conflict,
            styleResolution.conflict,
            courtesyResolution.conflict,
            placeResolution.conflict,
            officeResolution.conflict,
            lifespanResolution.conflict,
        )

        // 7. 缺字段判定：关系为可选清单，空清单不记缺失；其余字段无采纳值即入缺项。
        val missing = PersonField.ORDERED.filter { field ->
            when (field) {
                PersonField.NAME -> false
                PersonField.STYLE -> styleResolution.adopted == null
                PersonField.COURTESY -> courtesyResolution.adopted == null
                PersonField.LIFESPAN -> lifespanResolution.birth == null && lifespanResolution.death == null
                PersonField.NATIVE_PLACE -> placeResolution.adopted == null
                PersonField.OFFICE -> officeResolution.adopted == null
                PersonField.RELATION -> false
            }
        }

        if (missing.isNotEmpty()) {
            val missingWire = missing.joinToString("、") { it.wire }
            return PersonMergeResult.PartialMerged(
                profile = profile,
                missing = missing,
                reason = "档案可立名，但缺：$missingWire；已采纳字段按原著 > 注疏 > 工具书位次取信，分歧字段见冲突留痕",
                conflicts = conflicts,
            )
        }
        return PersonMergeResult.Merged(profile, conflicts)
    }

    /** 单条快照是否七项皆空；年份双侧 null、关系空清单一并计入空白。 */
    internal fun isEmptySource(source: PersonSource): Boolean =
        source.name.isBlank() &&
            source.style.isBlank() &&
            source.courtesy.isBlank() &&
            source.birthYear == null &&
            source.deathYear == null &&
            source.nativePlace.isBlank() &&
            source.office.isBlank() &&
            source.relations.none { !it.isBlank() }

    /** 文本字段取信：候选按位次 + 原顺序排序；单值采纳，多值记冲突且全部候选留痕。 */
    private fun resolveText(
        sources: List<PersonSource>,
        field: PersonField,
        selector: (PersonSource) -> String,
    ): TextResolution {
        val ordered = orderedSources(sources)
        val candidates = ordered.mapNotNull { source ->
            normalizeText(selector(source))?.let { PersonFieldCandidate(source.sourceId, source.kind, it) }
        }
        if (candidates.isEmpty()) return TextResolution(null, null, null)

        val distinctValues = candidates.map { it.value }.distinct()
        if (distinctValues.size == 1) {
            val only = candidates.first()
            return TextResolution(only.value, only.sourceId, null)
        }
        val winning = candidates.first()
        val conflict = PersonFieldConflict(
            field = field,
            winning = winning.value,
            candidates = candidates,
            note = "「${field.wire}」存在 ${distinctValues.size} 个相异值：按原著 > 注疏 > 工具书位次" +
                "采纳「${winning.value}」，其余候选与来源一并留痕",
        )
        return TextResolution(winning.value, winning.sourceId, conflict)
    }

    /**
     * 年份取信：生年、卒年各自按位次取首条非空；逐条剔除生卒颠倒的无效记载。
     * 跨源年份串不全相同，或存在颠倒记载时记 [PersonFieldConflict]，候选年份并列保留。
     */
    private fun resolveLifespan(sources: List<PersonSource>): LifespanResolution {
        val ordered = orderedSources(sources)
        val birthSource = ordered.firstOrNull { it.birthYear != null }
        val deathSource = ordered.firstOrNull { it.deathYear != null }
        var birth = birthSource?.birthYear
        var death = deathSource?.deathYear

        val yearCandidates = ordered.mapNotNull { source ->
            if (source.birthYear == null && source.deathYear == null) null
            else PersonFieldCandidate(source.sourceId, source.kind, renderYears(source.birthYear, source.deathYear))
        }

        // 生卒颠倒：卒早于生不合史实，该对年份不予采纳；不把颠倒年份写进档案。
        val reversed = ordered.filter { source ->
            source.birthYear != null && source.deathYear != null && source.deathYear!! < source.birthYear!!
        }
        if (birth != null && death != null && death < birth) {
            birth = null
            death = null
        }

        val notes = mutableListOf<String>()
        if (reversed.isNotEmpty()) {
            notes += "存在生卒颠倒记载（卒年早于生年），该对年份不予采纳"
        }
        val distinctYearStrings = yearCandidates.map { it.value }.distinct()
        if (distinctYearStrings.size >= 2) {
            notes += "生卒年各源记载不一，按位次采纳首条，其余候选留痕"
        }

        val conflict = if (notes.isNotEmpty()) {
            PersonFieldConflict(
                field = PersonField.LIFESPAN,
                winning = renderYears(birth, death),
                candidates = yearCandidates,
                note = notes.joinToString("；"),
            )
        } else {
            null
        }
        return LifespanResolution(
            birth = birth,
            death = death,
            birthSourceId = birthSource?.sourceId,
            deathSourceId = deathSource?.sourceId,
            conflict = conflict,
        )
    }

    /** 采纳值来源追溯图：文本字段与生卒年逐项登记 sourceId；关系为并集，不记入本图。 */
    private fun buildProvenance(
        name: TextResolution,
        style: TextResolution,
        courtesy: TextResolution,
        place: TextResolution,
        office: TextResolution,
        lifespan: LifespanResolution,
    ): Map<PersonField, String> = buildMap {
        name.sourceId?.let { put(PersonField.NAME, it) }
        style.sourceId?.let { put(PersonField.STYLE, it) }
        courtesy.sourceId?.let { put(PersonField.COURTESY, it) }
        place.sourceId?.let { put(PersonField.NATIVE_PLACE, it) }
        office.sourceId?.let { put(PersonField.OFFICE, it) }
        // 生卒年被颠倒剔除后双侧皆空时，不把无效来源写进追溯图。
        if (lifespan.birth != null || lifespan.death != null) {
            (lifespan.birthSourceId ?: lifespan.deathSourceId)?.let { put(PersonField.LIFESPAN, it) }
        }
    }

    /** 来源排序：先按取信位次，同位次保持调用方传入顺序，保证合并结果确定可复现。 */
    private fun orderedSources(sources: List<PersonSource>): List<PersonSource> =
        sources.withIndex()
            .sortedWith(compareBy({ it.value.kind.rank }, { it.index }))
            .map { it.value }

    /** 文本归一：去首尾空白、剥书名号 / 角括号、删内部空白；归一后为空返回 null。 */
    internal fun normalizeText(raw: String?): String? {
        val stripped = (raw ?: "")
            .trim()
            .removeSurrounding("《", "》")
            .removeSurrounding("〈", "〉")
            .filterNot { it.isWhitespace() }
        return if (stripped.isEmpty()) null else stripped
    }

    /** 年份渲染：双侧齐全为「生–卒」，单侧为「约生于 / 约卒于」，双侧皆空为空串。 */
    internal fun renderYears(birth: Int?, death: Int?): String = when {
        birth != null && death != null -> "$birth–$death"
        birth != null -> "约生于 $birth"
        death != null -> "约卒于 $death"
        else -> ""
    }

    /** 文本字段取信中间结果：采纳值、采纳来源、分歧冲突（无分歧为 null）。 */
    private data class TextResolution(
        val adopted: String?,
        val sourceId: String?,
        val conflict: PersonFieldConflict?,
    )

    /** 年份取信中间结果：生年、卒年及各自采纳来源、分歧冲突（无分歧为 null）。 */
    private data class LifespanResolution(
        val birth: Int?,
        val death: Int?,
        val birthSourceId: String?,
        val deathSourceId: String?,
        val conflict: PersonFieldConflict?,
    )
}
