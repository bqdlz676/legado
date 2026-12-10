package io.legado.app.core.host.raincloakform

/**
 * 蓑衣形制测算入口。
 * 为什么把校验、计算、兜底都收在 Host：形制口径只此一处，Stats 不重复判界；
 * 适用条件：入参为厘米制实数，超出量程按错误码返回确定对象，全程不抛异常。
 * 绕开草编、斗笠、渔具、蒲团四组既有注记，本包只做蓑衣编作工艺的形制测算。
 */
class RaincloakformHost {

    // 量程下限：衣长再短也遮不住肩背，30 厘米以下视为衣体不成形
    private val minBodyLength = 30.0
    // 量程上限：长过 180 厘米拖地绊脚，蓑衣按短身披挂设计，超限不收
    private val maxBodyLength = 180.0
    // 肩宽下限：小于 20 厘米挂不上双肩
    private val minShoulderWidth = 20.0
    // 肩宽上限：超过 120 厘米已超出成人披挂体量
    private val maxShoulderWidth = 120.0
    // 下摆展开度下限：40 厘米以下围不住腰
    private val minHemSpread = 40.0
    // 下摆展开度上限：240 厘米裙摆过大，编缀受力不成立
    private val maxHemSpread = 240.0

    // 每平方厘米面层用草束数：取 0.012 束/平方厘米，系数偏小是因为草束分层叠加，面积只算面层
    private val grassPerArea = 0.012
    // 下摆加厚边料系数：裙摆最易磨损，另按下摆展开度折算一圈边草，不再乘衣长避免重复计费
    private val hemExtraFactor = 0.08
    // 每束干草折算斤两：0.12 斤/束，供估算成衣重量，仅作选型参考不作交易计量
    private val jinPerBundle = 0.12
    // 后片加长系数：后片遮臀，比前片长 12%，系数取 1.12
    private val backPanelFactor = 1.12
    // 投影折减基准衣长：衣长不超过该值时下摆自然垂顺，全额投影
    private val drapeLengthBase = 90.0
    // 超长下垂折减斜率：基准长以上每厘米折减 0.8%，折减率最终夹在 0.55–1.0 之间
    private val drapeSlope = 0.008
    // 折减率下限：防止超长蓑衣被算成零覆盖；上限 1.0 防止折减率超过全额
    private val drapeRatioFloor = 0.55
    // 侧隙基准系数：前后片侧隙随下摆展开度增大而拉开，取下摆跨度的 6%
    private val sideGapFactor = 0.06

    /**
     * 主测算入口。
     * 为什么越界返回错误码对象而不抛异常：外层注记汇总可能批量喂入脏数据，
     * 一次坏数据不应中断整批；适用条件：任何 Double 入参（含 NaN/无穷）都走同一出口。
     */
    fun compute(bodyLength: Double, shoulderWidth: Double, hemSpread: Double): RaincloakformModel {
        // 先判非法数值：NaN 与无穷不参与大小比较，混进量程判断会得到错误结论，故单列一档 104
        if (!bodyLength.isFinite() || !shoulderWidth.isFinite() || !hemSpread.isFinite()) {
            return fallback(104, "入参含 NaN 或无穷大", bodyLength, shoulderWidth, hemSpread)
        }
        // 衣长越界单独成档 101：错误码按部位分段，便于上层定位是哪一道量取出了问题
        if (bodyLength < minBodyLength || bodyLength > maxBodyLength) {
            return fallback(101, "衣长超出 30–180 厘米", bodyLength, shoulderWidth, hemSpread)
        }
        // 肩宽越界成档 102：肩宽挂点决定受力，与衣长分开判
        if (shoulderWidth < minShoulderWidth || shoulderWidth > maxShoulderWidth) {
            return fallback(102, "肩宽超出 20–120 厘米", bodyLength, shoulderWidth, hemSpread)
        }
        // 下摆越界成档 103：裙摆围度独立成档，避免与衣长混报
        if (hemSpread < minHemSpread || hemSpread > maxHemSpread) {
            return fallback(103, "下摆展开度超出 40–240 厘米", bodyLength, shoulderWidth, hemSpread)
        }

        // 前片面积：梯形面积 = 高 ×（上底 + 下底）/ 2；两底已在上文判过正数，无除零风险
        val frontPanelArea = bodyLength * (shoulderWidth + hemSpread) / 2.0
        // 后片面积：按后片加长系数展开，系数只乘面积不乘长度，避免后片衣长重复参与折减
        val backPanelArea = frontPanelArea * backPanelFactor
        // 披覆面积合计：前后片相加，侧边缝隙另由 sideGap 描述，不并入面积
        val coverageArea = frontPanelArea + backPanelArea
        // 面层用草随合计面积；下摆边料只跟裙摆长度挂钩，两道口径分开记账
        val grassBundles = coverageArea * grassPerArea + hemSpread * hemExtraFactor
        // 成衣重量：束数乘单束斤两，草束压实度差异另由人工复核，模型只给粗估
        val estimatedWeightJin = grassBundles * jinPerBundle
        // 遮雨折减：不超基准长全额投影；超出部分每厘米折减一档，折减率夹在可行区间内
        val drapeRatio = if (bodyLength <= drapeLengthBase) {
            1.0
        } else {
            1.0 - (bodyLength - drapeLengthBase) * drapeSlope
        }.coerceIn(drapeRatioFloor, 1.0)
        // 水平跨度比：蓑衣前后片不并缝，侧面有缝，水平方向按肩宽与下摆跨度的几何中值收口，
        // 取几何中值而非算术平均，是因为窄肩宽对覆盖的拖累是乘法关系而非加法关系
        val spanRatio = Math.sqrt((shoulderWidth / hemSpread).coerceIn(0.0, 1.0))
        val effectiveCover = coverageArea * drapeRatio * spanRatio.coerceIn(0.4, 1.0)
        // 侧边缝隙：裙摆越宽侧隙越大，肩宽处挂点收窄，缝隙不再乘衣长
        val sideGap = hemSpread * sideGapFactor
        // 侧缝斜长：衣长为直角边、下摆与肩宽差幅的半值为另一直角边，斜长勾股合成；
        // 差幅先取非负，避免裙摆小于肩宽时平方后符号失真
        val seamSpan = Math.abs(hemSpread - shoulderWidth) / 2.0
        val seamLength = Math.sqrt(bodyLength * bodyLength + seamSpan * seamSpan)
        // 领口贴合度：肩宽占下摆跨度的比例，夹在 0.3–1.0，比例过低说明领口敞口
        val neckFit = (shoulderWidth / hemSpread).coerceIn(0.3, 1.0)
        // 雨量档按利用率反推：≥0.72 可挡大雨，≥0.5 可挡中雨，其余只宜小雨；阈值写死便于验收复核
        val rainGrade = when {
            effectiveCover / coverageArea >= 0.72 -> 3
            effectiveCover / coverageArea >= 0.50 -> 2
            else -> 1
        }
        // 建议草种按雨量档映射：小雨档用轻软龙须草，中雨混编，大雨夹棕丝增强耐淋
        val grassKind = when (rainGrade) {
            3 -> "棕丝夹草"
            2 -> "箬叶草混编"
            else -> "龙须草"
        }

        return RaincloakformModel(
            bodyLength = bodyLength,
            shoulderWidth = shoulderWidth,
            hemSpread = hemSpread,
            frontPanelArea = frontPanelArea,
            backPanelArea = backPanelArea,
            coverageArea = coverageArea,
            grassBundles = grassBundles,
            estimatedWeightJin = estimatedWeightJin,
            effectiveCover = effectiveCover,
            sideGap = sideGap,
            seamLength = seamLength,
            neckFit = neckFit,
            grassKind = grassKind,
            rainGrade = rainGrade,
            errorCode = 0,
            message = "形制测算完成"
        )
    }

    // 兜底对象：非法入参时计算字段夹到 0，原始入参与错误码保留，保证上层可逐条回放；
    // 安全字段一律有限值，不出现 NaN 逃逸到汇总层
    private fun fallback(
        code: Int,
        msg: String,
        len: Double,
        shoulder: Double,
        hem: Double
    ): RaincloakformModel {
        return RaincloakformModel(
            bodyLength = len,
            shoulderWidth = shoulder,
            hemSpread = hem,
            frontPanelArea = 0.0,
            backPanelArea = 0.0,
            coverageArea = 0.0,
            grassBundles = 0.0,
            estimatedWeightJin = 0.0,
            effectiveCover = 0.0,
            sideGap = 0.0,
            seamLength = 0.0,
            neckFit = 0.0,
            grassKind = "未定草种",
            rainGrade = 0,
            errorCode = code,
            message = msg
        )
    }

    // 量程常量只读出口：Stats 与测试复核边界时取用，避免各处硬编码同一组数
    fun bounds(): FormBounds = FormBounds(
        minBodyLength = minBodyLength,
        maxBodyLength = maxBodyLength,
        minShoulderWidth = minShoulderWidth,
        maxShoulderWidth = maxShoulderWidth,
        minHemSpread = minHemSpread,
        maxHemSpread = maxHemSpread
    )

    // 量程快照数据类：字段全为 Double，只读，供上层做边界断言
    data class FormBounds(
        val minBodyLength: Double,
        val maxBodyLength: Double,
        val minShoulderWidth: Double,
        val maxShoulderWidth: Double,
        val minHemSpread: Double,
        val maxHemSpread: Double
    )
}
