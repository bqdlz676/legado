package io.legado.app.core.host.strawbreakblank

/**
 * 六种兜底入口。
 * 为什么兜底单独成包：形制、分阶、排序三包都假设入参可算，坏输入需要一层统一收口；
 * 适用条件：任何脏输入都走本包返确定对象，禁止 null、禁止抛异常、禁止 NaN 逃逸。
 * 六类：空衣体、零肩宽、负衣长、参数全 NaN、极巨超限、极微低于下限。
 */
class StrawbreakblankHost {

    // 可行量程下限与上限：与形制包口径一致，兜底安全值夹在这组区间内
    private val minLength = 30.0
    private val maxLength = 180.0
    private val minShoulder = 20.0
    private val maxShoulder = 120.0
    private val minHem = 40.0
    private val maxHem = 240.0

    // 安全代表值：取量程中段，兜底试算不贴边，避免夹取后又落在临界档
    private val safeLength = 60.0
    private val safeShoulder = 40.0
    private val safeHem = 80.0

    // 安全面积折算系数：前后片合计约为单片梯形的 2.12 倍，与形制包后片系数对齐
    private val panelFactor = 2.12
    // 安全草量折算：面层束数加下摆边料，系数取自形制包口径
    private val grassPerArea = 0.012
    private val hemExtraFactor = 0.08
    // 安全覆盖面折减：兜底试算按七成投影估，留余量不高估
    private val coverRatio = 0.7

    /**
     * 兜底一：空衣体。
     * 触发条件：三件套全为 0，衣体尚未起样；安全值取中段代表值，提示先补量体。
     */
    fun emptyBody(): StrawbreakblankModel = build(
        kindCode = 1,
        kindLabel = "空衣体",
        sourceLength = 0.0,
        sourceShoulder = 0.0,
        sourceHem = 0.0,
        reason = "衣长、肩宽、下摆均为零，衣体尚未起样",
        recoveryHint = "先补量肩领到下摆的长度与两肩挂点宽度，再入形制测算"
    )

    /**
     * 兜底二：零肩宽。
     * 触发条件：肩宽为 0，蓑衣无挂点；其余两件套原样保留以便回放。
     */
    fun zeroShoulder(sourceLength: Double, sourceHem: Double): StrawbreakblankModel = build(
        kindCode = 2,
        kindLabel = "零肩宽",
        sourceLength = sourceLength,
        sourceShoulder = 0.0,
        sourceHem = sourceHem,
        reason = "肩宽为零，蓑衣缺少肩部挂点",
        recoveryHint = "复核两肩挂点间距，肩宽不成形时不得下摆围度"
    )

    /**
     * 兜底三：负衣长。
     * 触发条件：衣长为负，量体方向或录入符号出错；负长度不参与任何面积计算。
     */
    fun negativeLength(sourceLength: Double, sourceShoulder: Double, sourceHem: Double): StrawbreakblankModel = build(
        kindCode = 3,
        kindLabel = "负衣长",
        sourceLength = sourceLength,
        sourceShoulder = sourceShoulder,
        sourceHem = sourceHem,
        reason = "衣长为负，量体方向或录入符号有误",
        recoveryHint = "核对皮尺起测点，长度类参数只允许非负实数"
    )

    /**
     * 兜底四：参数全 NaN。
     * 触发条件：任一参数非有限值（NaN/无穷）；归一化与比较前先拦在这一档。
     */
    fun allNaN(): StrawbreakblankModel = build(
        kindCode = 4,
        kindLabel = "参数全 NaN",
        sourceLength = Double.NaN,
        sourceShoulder = Double.NaN,
        sourceHem = Double.NaN,
        reason = "入参含 NaN 或无穷大，无法参与量程判定",
        recoveryHint = "检查上游数据源是否缺测，缺测字段不得写入 NaN 占位"
    )

    /**
     * 兜底五：极巨超限。
     * 触发条件：任一参数超量程上限；安全值夹到上限内，防止后续试算爆面积。
     */
    fun oversized(sourceLength: Double, sourceShoulder: Double, sourceHem: Double): StrawbreakblankModel = build(
        kindCode = 5,
        kindLabel = "极巨超限",
        sourceLength = sourceLength,
        sourceShoulder = sourceShoulder,
        sourceHem = sourceHem,
        reason = "参数超出量程上限，体量超出手工蓑衣编缀范围",
        recoveryHint = "拆分分片或改按大袍形制，不要按单件蓑衣投料"
    )

    /**
     * 兜底六：极微低于下限。
     * 触发条件：任一参数低于量程下限；安全值夹到下限以上，避免零尺寸面积。
     */
    fun undersized(sourceLength: Double, sourceShoulder: Double, sourceHem: Double): StrawbreakblankModel = build(
        kindCode = 6,
        kindLabel = "极微低于下限",
        sourceLength = sourceLength,
        sourceShoulder = sourceShoulder,
        sourceHem = sourceHem,
        reason = "参数低于量程下限，衣体尺寸不成立",
        recoveryHint = "确认量体是否漏记，过小尺寸不得直接编片"
    )

    /**
     * 统一分发入口：按坏输入类型落到对应兜底；成形输入返 kindCode=0 的正常快照。
     * 判定顺序：先有限性，再空衣体，再零肩宽、负衣长，最后上下限；
     * 顺序写死是因为 NaN 先于大小比较，零肩宽先于负长度，避免一档坏输入被另一档截走。
     */
    fun resolve(length: Double, shoulder: Double, hem: Double): StrawbreakblankModel {
        if (!length.isFinite() || !shoulder.isFinite() || !hem.isFinite()) {
            return allNaN()
        }
        if (length == 0.0 && shoulder == 0.0 && hem == 0.0) {
            return emptyBody()
        }
        if (shoulder == 0.0) {
            return zeroShoulder(length, hem)
        }
        if (length < 0.0) {
            return negativeLength(length, shoulder, hem)
        }
        if (length > maxLength || shoulder > maxShoulder || hem > maxHem) {
            return oversized(length, shoulder, hem)
        }
        if (length < minLength || shoulder < minShoulder || hem < minHem) {
            return undersized(length, shoulder, hem)
        }
        // 成形输入：不走兜底，安全字段直接取实测值，便于上层无缝衔接形制测算
        return build(
            kindCode = 0,
            kindLabel = "成形",
            sourceLength = length,
            sourceShoulder = shoulder,
            sourceHem = hem,
            reason = "参数在可行量程内",
            recoveryHint = "可进入形制测算与编缀分阶"
        )
    }

    // 兜底对象统一装配：安全三件套夹到中段，派生面积/草量/覆盖面全部非负有限；
    // 原始坏值原样保留，安全值与原值分字段存放，避免回放时混淆。
    private fun build(
        kindCode: Int,
        kindLabel: String,
        sourceLength: Double,
        sourceShoulder: Double,
        sourceHem: Double,
        reason: String,
        recoveryHint: String
    ): StrawbreakblankModel {
        val safeArea = safeLength * (safeShoulder + safeHem) / 2.0 * panelFactor
        val safeGrass = safeArea * grassPerArea + safeHem * hemExtraFactor
        val safeCover = safeArea * coverRatio
        return StrawbreakblankModel(
            kindCode = kindCode,
            kindLabel = kindLabel,
            sourceLength = sourceLength,
            sourceShoulder = sourceShoulder,
            sourceHem = sourceHem,
            safeLength = safeLength,
            safeShoulder = safeShoulder,
            safeHem = safeHem,
            safeArea = safeArea,
            safeGrass = safeGrass,
            safeCover = safeCover,
            reason = reason,
            recoveryHint = recoveryHint
        )
    }

    // 六类兜底编号与中文名对照：报表遍历兜底类型时引用，不另写一份对照表
    fun allKinds(): List<Pair<Int, String>> = listOf(
        1 to "空衣体",
        2 to "零肩宽",
        3 to "负衣长",
        4 to "参数全 NaN",
        5 to "极巨超限",
        6 to "极微低于下限"
    )

    // 量程只读出口：Stats 做夹取区间审计时取用
    fun feasibleRange(): BlankRange = BlankRange(        minLength = minLength,
        maxLength = maxLength,
        minShoulder = minShoulder,
        maxShoulder = maxShoulder,
        minHem = minHem,
        maxHem = maxHem
    )

    // 量程快照：只读 Double 区间
    data class BlankRange(
        val minLength: Double,
        val maxLength: Double,
        val minShoulder: Double,
        val maxShoulder: Double,
        val minHem: Double,
        val maxHem: Double
    )
}
