package io.legado.app.core.people.dossier.profile

/**
 * 档案校验归一入口（纯函数：不联网、不读存储、不起线程、不取随机、不读系统时钟；
 * 时间戳只从入参 [nowMs] 来）。
 *
 * 校验闸顺序（任一闸命中即返回，不继续归一）：主键空 → 年份越界 → 生卒互斥 → 组装。
 * 软字段缺失不进 Invalid，落 [ProfileVerdict.Incomplete] 并把缺项写进清单。
 */
object ProfileProcessor {

    /**
     * 归一主入口。
     *
     * 为什么收口在本入口：原始档案记录只由上层注入，本入口不就地改写；校验与归一
     * 只随本入口推进，同输入重复归一结论一致。
     *
     * @param record 原始档案记录。
     * @param nowMs 接线层传入的登记时间戳（毫秒）；本件不自行取钟。
     */
    fun normalize(record: ProfileRawRecord, nowMs: Long): ProfileVerdict {
        val recordId = ProfileRule.normalizeText(record.recordId)
        if (recordId.isEmpty()) {
            return ProfileVerdict.Invalid("档案标识空白：无法回源定位记录")
        }
        val name = ProfileRule.normalizeText(record.name)
        if (name.isEmpty()) {
            return ProfileVerdict.Invalid("姓名空白：姓名是档案主键，不允许兜底成「不详」")
        }

        val courtesy = ProfileRule.splitCourtesy(record.courtesyText)
        val dynastyRaw = ProfileRule.normalizeText(record.dynasty)
        val dynasty = dynastyRaw.ifEmpty { ProfileRule.UNKNOWN_LABEL }
        val birthYear = ProfileRule.parseYear(record.birthText)
        val deathYear = ProfileRule.parseYear(record.deathText)
        val sources = ProfileRule.normalizeSources(record.sourceRefs)

        birthYear?.let {
            if (it < ProfileRule.YEAR_MIN || it > ProfileRule.YEAR_MAX) {
                return ProfileVerdict.Invalid("生年 $it 越界（合法 ${ProfileRule.YEAR_MIN}..${ProfileRule.YEAR_MAX}）")
            }
        }
        deathYear?.let {
            if (it < ProfileRule.YEAR_MIN || it > ProfileRule.YEAR_MAX) {
                return ProfileVerdict.Invalid("卒年 $it 越界（合法 ${ProfileRule.YEAR_MIN}..${ProfileRule.YEAR_MAX}）")
            }
        }
        if (birthYear != null && deathYear != null && birthYear > deathYear) {
            return ProfileVerdict.Invalid("生年 $birthYear 晚于卒年 $deathYear：生卒互斥，请先修数据")
        }

        // 软字段缺失登记：不阻断归一，只进缺项清单交上层补录。
        val missing = mutableListOf<String>()
        if (courtesy.isEmpty()) missing.add(ProfileRule.FIELD_COURTESY)
        if (dynastyRaw.isEmpty()) missing.add(ProfileRule.FIELD_DYNASTY)
        if (birthYear == null) missing.add(ProfileRule.FIELD_BIRTH)
        if (deathYear == null) missing.add(ProfileRule.FIELD_DEATH)
        if (sources.isEmpty()) missing.add(ProfileRule.FIELD_SOURCE)

        val profile = DossierProfile(
            recordId = recordId,
            name = name,
            courtesyNames = courtesy,
            dynasty = dynasty,
            birthYear = birthYear,
            deathYear = deathYear,
            birthLabel = birthYear?.let { "${it}年" } ?: ProfileRule.UNKNOWN_LABEL,
            deathLabel = deathYear?.let { "${it}年" } ?: ProfileRule.UNKNOWN_LABEL,
            missingFields = missing.toList(),
            sourceRefs = sources,
            recordedAt = nowMs,
        )
        return if (missing.isEmpty()) {
            ProfileVerdict.Valid(profile)
        } else {
            ProfileVerdict.Incomplete(profile, missing.toList())
        }
    }
}
