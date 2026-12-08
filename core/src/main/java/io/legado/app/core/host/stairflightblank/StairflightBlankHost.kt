package io.legado.app.core.host.stairflightblank

import kotlin.math.isNaN

/**
 * 空态兜底宿主：六类边界输入逐条走清洗链路，输出确定对象。
 * 适用条件：任何入参都不抛出异常，不返回 null；清洗后的值必然落在合法区间内。
 */
class StairflightBlankHost {

    /** 全部场景列表：供覆盖统计与批量遍历使用，顺序与枚举声明一致 */
    fun allCases(): List<BlankCase> = BlankCase.values().toList()

    /**
     * 按场景取兜底对象：每个场景先造出代表性原始值，再统一走清洗链路，保证口径一致。
     */
    fun resolve(case: BlankCase): BlankFallback {
        val raw = rawForCase(case)
        return resolveRaw(raw.first, raw.second, raw.third)
    }

    /** 场景原始样本：返回该场景代表性的柱距、开间、高度三元组 */
    fun rawForCase(case: BlankCase): Triple<Double, Int, Double> = when (case) {
        // 空柱距：柱距为零，开间与高度取常规值
        BlankCase.EMPTY_SPACING -> Triple(0.0, DEFAULT_BAYS, DEFAULT_HEIGHT)
        // 零开间：跨间数为零，柱距与高度取常规值
        BlankCase.ZERO_BAYS -> Triple(DEFAULT_SPACING, 0, DEFAULT_HEIGHT)
        // 负台基高：高度为负，柱距与开间取常规值
        BlankCase.NEGATIVE_HEIGHT -> Triple(DEFAULT_SPACING, DEFAULT_BAYS, -1.2)
        // 参数全 NaN：两个浮点值全部非数，开间取常规值
        BlankCase.ALL_NAN -> Triple(Double.NaN, DEFAULT_BAYS, Double.NaN)
        // 极巨：三个方向越界，分别逼近合法上限之外
        BlankCase.HUGE -> Triple(HUGE_SPACING, HUGE_BAYS, HUGE_HEIGHT)
        // 极微：柱距与高度低于有效尺度，开间取常规值
        BlankCase.TINY -> Triple(TINY_SPACING, DEFAULT_BAYS, TINY_HEIGHT)
    }

    /**
     * 原始值清洗链路：柱距、开间、高度逐段排查，任一非法值按兜底或夹持处理。
     * 结论码优先级：夹持优先于回退，回退优先于正常；混合场景取更保守的码。
     */
    fun resolveRaw(spacing: Double, bays: Int, height: Double): BlankFallback {
        var code = BlankCode.RESOLVED
        // 柱距清洗：分段结果带回清洗码，逐段提升到保守结论
        val (cleanSpacing, spacingCode) = guardSpacing(spacing)
        code = promote(code, spacingCode)
        // 开间清洗：零与负值回退默认；超上限夹持到上限；Int 类型本身排除小数
        val (cleanBays, baysCode) = guardBays(bays)
        code = promote(code, baysCode)
        // 高度清洗：NaN 回退默认；负高夹持零；超高夹持上限；极微高度按零高兜底
        val (cleanHeight, heightCode) = guardHeight(height)
        code = promote(code, heightCode)
        // 复原判读：清洗后三段均落在合法区间即视为可参与后续折算
        val resolved = isValidClean(cleanSpacing, cleanBays, cleanHeight)
        val note = describe(tagOf(code), cleanSpacing, cleanBays, cleanHeight)
        return BlankFallback(cleanSpacing, cleanBays, cleanHeight, resolved, code, note)
    }

    /** 柱距分段清洗：返回清洗值与该段结论码 */
    internal fun guardSpacing(spacing: Double): Pair<Double, BlankCode> = when {
        spacing.isNaN() -> DEFAULT_SPACING to BlankCode.FALLBACK
        spacing <= 0.0 -> DEFAULT_SPACING to BlankCode.FALLBACK
        spacing < MIN_SPACING -> MIN_SPACING to BlankCode.GUARD_CLAMP
        spacing > MAX_SPACING -> MAX_SPACING to BlankCode.GUARD_CLAMP
        else -> spacing to BlankCode.RESOLVED
    }

    /** 开间分段清洗：返回清洗值与该段结论码 */
    internal fun guardBays(bays: Int): Pair<Int, BlankCode> = when {
        bays <= 0 -> DEFAULT_BAYS to BlankCode.FALLBACK
        bays > MAX_BAYS -> MAX_BAYS to BlankCode.GUARD_CLAMP
        else -> bays to BlankCode.RESOLVED
    }

    /** 高度分段清洗：返回清洗值与该段结论码 */
    internal fun guardHeight(height: Double): Pair<Double, BlankCode> = when {
        height.isNaN() -> DEFAULT_HEIGHT to BlankCode.FALLBACK
        height < 0.0 -> MIN_HEIGHT to BlankCode.GUARD_CLAMP
        height > MAX_HEIGHT -> MAX_HEIGHT to BlankCode.GUARD_CLAMP
        height <= TINY_HEIGHT -> MIN_HEIGHT to BlankCode.GUARD_CLAMP
        else -> height to BlankCode.RESOLVED
    }

    /** 兜底报告：保留原始样本与清洗结果，供排查链路逐条回溯 */
    fun report(case: BlankCase): GuardReport {
        val raw = rawForCase(case)
        val fallback = resolveRaw(raw.first, raw.second, raw.third)
        return GuardReport(case, raw.first, raw.second, raw.third, fallback)
    }

    /** 清洗合法性判读：三段均在闭区间内才算复原成功 */
    fun isValidClean(spacing: Double, bays: Int, height: Double): Boolean =
        spacing in MIN_SPACING..MAX_SPACING &&
            bays in MIN_BAYS..MAX_BAYS &&
            height in MIN_HEIGHT..MAX_HEIGHT

    /** 默认对象：三参数全部取常规兜底值，供空态界面直接使用 */
    fun defaults(): BlankFallback = BlankFallback(
        spacing = DEFAULT_SPACING,
        bays = DEFAULT_BAYS,
        height = DEFAULT_HEIGHT,
        resolved = true,
        code = BlankCode.RESOLVED,
        note = "默认形制参数，未命中任何异常场景"
    )

    /** 全场景兜底：六类场景逐一解析，返回场景与兜底对象的配对列表 */
    fun resolveAll(): List<Pair<BlankCase, BlankFallback>> =
        allCases().map { it to resolve(it) }

    /** 全场景报告：保留原始样本与清洗结果，供排查链路批量回溯 */
    fun reportAll(): List<GuardReport> = allCases().map { report(it) }

    /** 结论码标签：把结论码翻成人读名称，供统计列表展示 */
    fun codeLabel(code: BlankCode): String = when (code) {
        BlankCode.RESOLVED -> "正常复原"
        BlankCode.FALLBACK -> "默认回退"
        BlankCode.GUARD_CLAMP -> "边界夹持"
    }

    /** 极巨判定：任一方向超过合法上限即视为越界巨值 */
    fun isHugeInput(spacing: Double, bays: Int, height: Double): Boolean =
        spacing > MAX_SPACING || bays > MAX_BAYS || height > MAX_HEIGHT

    /** 极微判定：柱距或高度低于有效尺度下限即视为微值；NaN 不判为微值 */
    fun isTinyInput(spacing: Double, height: Double): Boolean =
        (!spacing.isNaN() && spacing < MIN_SPACING) ||
            (!height.isNaN() && height < MIN_HEIGHT)

    /** 清洗后柱距清单：从一批兜底对象中提取柱距，供批次极值统计使用 */
    fun cleanSpacingOf(fallbacks: List<BlankFallback>): List<Double> =
        fallbacks.map { it.spacing }

    /** 复原判读：直接复用清洗合法性口径，判断兜底对象是否可参与后续折算 */
    fun isResolved(fallback: BlankFallback): Boolean = fallback.resolved

    /** 默认原始样本：返回常规三元组，供空态初始化与对照使用 */
    fun defaultRaw(): Triple<Double, Int, Double> =
        Triple(DEFAULT_SPACING, DEFAULT_BAYS, DEFAULT_HEIGHT)

    /** 柱距合法区间描述：供校验提示与文档复用 */
    fun spacingRange(): Pair<Double, Double> = MIN_SPACING to MAX_SPACING

    /** 开间合法区间描述：供校验提示与文档复用 */
    fun baysRange(): Pair<Int, Int> = MIN_BAYS to MAX_BAYS

    /** 高度合法区间描述：供校验提示与文档复用 */
    fun heightRange(): Pair<Double, Double> = MIN_HEIGHT to MAX_HEIGHT

    /** 按结论码计数：统计一批兜底对象中各结论码的条目数 */
    fun countByCode(fallbacks: List<BlankFallback>): Map<BlankCode, Int> =
        BlankCode.values().associateWith { code -> fallbacks.count { it.code == code } }

    /** 兜底对象人读描述：拼出清洗后参数与结论码标签 */
    fun describeFallback(fallback: BlankFallback): String =
        "${codeLabel(fallback.code)}：柱距 ${fallback.spacing}，开间 ${fallback.bays}，台基高 ${fallback.height}"

    /** 是否默认对象：三参数与默认值完全一致且结论码为正常复原 */
    fun isDefault(fallback: BlankFallback): Boolean =
        fallback.spacing == DEFAULT_SPACING &&
            fallback.bays == DEFAULT_BAYS &&
            fallback.height == DEFAULT_HEIGHT &&
            fallback.code == BlankCode.RESOLVED

    /** 场景高度样本：只取某场景原始三元组中的高度，供高度链路核对 */
    fun rawHeightOf(case: BlankCase): Double = rawForCase(case).third

    /** 场景柱距样本：只取某场景原始三元组中的柱距 */
    fun rawSpacingOf(case: BlankCase): Double = rawForCase(case).first

    /** 结论码顺序：由宽松到保守排列，供统计列表排序使用 */
    fun codeOrder(): List<BlankCode> =
        listOf(BlankCode.RESOLVED, BlankCode.FALLBACK, BlankCode.GUARD_CLAMP)

    /** 全场景兜底清单：与 resolveAll 同义，返回配对列表供批次遍历 */
    fun fallbackList(): List<Pair<BlankCase, BlankFallback>> = resolveAll()

    /** 场景开间样本：只取某场景原始三元组中的开间数 */
    fun rawBaysOf(case: BlankCase): Int = rawForCase(case).second

    /** 默认柱距：供空态初始化直接取用 */
    fun defaultSpacing(): Double = DEFAULT_SPACING

    /** 默认开间：供空态初始化直接取用 */
    fun defaultBays(): Int = DEFAULT_BAYS

    /** 默认台基高：供空态初始化直接取用 */
    fun defaultHeight(): Double = DEFAULT_HEIGHT

    /** 场景标签：返回场景中文名，供注记与统计列表展示 */
    fun caseLabel(case: BlankCase): String = case.label

    /** 清洗后开间清单：从一批兜底对象中提取开间数，供批次极值统计 */
    fun cleanBaysOf(fallbacks: List<BlankFallback>): List<Int> =
        fallbacks.map { it.bays }

    /** 清洗后高度清单：从一批兜底对象中提取台基高，供批次极值统计 */
    fun cleanHeightOf(fallbacks: List<BlankFallback>): List<Double> =
        fallbacks.map { it.height }

    /** 按场景标签解析：标签不匹配时回退空柱距场景，保证调用方拿到确定对象 */
    fun resolveByLabel(label: String): BlankFallback {
        val matched = BlankCase.values().firstOrNull { it.label == label }
        return resolve(matched ?: BlankCase.EMPTY_SPACING)
    }

    /** 已复原条目清单：筛出可参与后续折算的兜底对象 */
    fun resolvedList(fallbacks: List<BlankFallback>): List<BlankFallback> =
        fallbacks.filter { it.resolved }

    /** 指定结论码计数：统计一批兜底对象中某结论码的条目数 */
    fun countCode(fallbacks: List<BlankFallback>, code: BlankCode): Int =
        fallbacks.count { it.code == code }

    /** 场景诊断：返回该场景命中的清洗口径说明，供注记展示 */
    fun diagnose(case: BlankCase): String = when (case) {
        BlankCase.EMPTY_SPACING -> "柱距缺失或为零，回退默认跨距"
        BlankCase.ZERO_BAYS -> "开间为零，回退默认跨间数"
        BlankCase.NEGATIVE_HEIGHT -> "负台基高，夹持到高度下限零"
        BlankCase.ALL_NAN -> "浮点参数全非数，回退默认参数"
        BlankCase.HUGE -> "数值越出上限，夹持到合法边界"
        BlankCase.TINY -> "数值低于有效尺度，夹持到合法下限"
    }

    /** 结论码提升：夹持最保守，回退次之，正常最宽松；只向保守方向提升 */
    private fun promote(current: BlankCode, next: BlankCode): BlankCode {
        val rank = mapOf(BlankCode.RESOLVED to 0, BlankCode.FALLBACK to 1, BlankCode.GUARD_CLAMP to 2)
        return if ((rank[next] ?: 0) > (rank[current] ?: 0)) next else current
    }

    /** 由结论码反推场景标签，用于人读说明 */
    private fun tagOf(code: BlankCode): String = when (code) {
        BlankCode.RESOLVED -> "正常参数"
        BlankCode.FALLBACK -> "非法值回退默认"
        BlankCode.GUARD_CLAMP -> "越界值夹持边界"
    }

    /** 拼人读说明：标注清洗口径与最终参数 */
    private fun describe(tag: String, spacing: Double, bays: Int, height: Double): String =
        "$tag：柱距 $spacing 米，开间 $bays，台基高 $height 米"
}
