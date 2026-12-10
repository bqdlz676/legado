package io.legado.app.core.host.raincloakform

/**
 * 蓑衣形制测算结果模型。
 * 为什么用不可变数据类：形制参数一旦由 Host 算定，后续 Stats 只做汇总不回写，
 * 不可变可避免汇总过程读到半更新状态；适用条件：本包内不涉及并发写，仅作稳妥约束。
 * 单位口径：长度类一律厘米，面积类一律平方厘米，草量一律束；模型内不做单位换算。
 */
data class RaincloakformModel(
    // 衣长（厘米）：自肩领到下摆尖的垂直长度，越界时仍存原始入参便于溯源回放
    val bodyLength: Double,
    // 肩宽（厘米）：两肩挂点之间的横向宽度
    val shoulderWidth: Double,
    // 下摆展开度（厘米）：下摆一周铺展开的横向跨度，决定裙摆大小
    val hemSpread: Double,
    // 前片披覆面积（平方厘米）：蓑衣前后分片，前片先单列，避免整片梯形高估贴身处
    val frontPanelArea: Double,
    // 后片披覆面积（平方厘米）：后片通常略长于前片，由 Host 按衣长系数展开
    val backPanelArea: Double,
    // 披覆面积合计（平方厘米）：前后片相加，侧边不并缝，故不再另算侧面
    val coverageArea: Double,
    // 蓑草用量（束）：面层用草加下摆加厚边料，边料只跟裙摆挂钩
    val grassBundles: Double,
    // 估算成衣重量（斤）：按每束干草约 0.12 斤折算，供选型时掂量披挂负担
    val estimatedWeightJin: Double,
    // 有效遮雨覆盖面（平方厘米）：水平投影后真正挡雨的面积，过长下垂会折减
    val effectiveCover: Double,
    // 侧边缝隙宽度（厘米）：前后片不并缝留下的侧隙，缝隙越宽侧面漏雨越多
    val sideGap: Double,
    // 侧缝斜长（厘米）：衣长与下摆差幅合成的侧边斜缝长度，供缀合工序估线
    val seamLength: Double,
    // 领口贴合度：肩宽相对下摆跨度的适配比，越接近 1 领口越跟颈
    val neckFit: Double,
    // 建议草种：按雨量档推荐，供备料环节直接取用
    val grassKind: String,
    // 适用雨量档：1 小雨 / 2 中雨 / 3 大雨，由有效覆盖面利用率反推
    val rainGrade: Int,
    // 错误码：0 表示测算成功；非 0 对应 Host 内定义的越界或非法入参档位
    val errorCode: Int,
    // 错误说明：非法入参时给出中文原因，成功时为完成提示；不抛异常、不返回 null
    val message: String
) {
    // 成功判定集中在模型上：Stats 与测试只看 errorCode == 0，避免各处重复写条件
    val isValid: Boolean get() = errorCode == 0

    // 料子利用率：有效遮雨面占披覆面积的比例，单独派生便于上层直接取用
    val coverRatio: Double
        get() = if (coverageArea > 0.0) effectiveCover / coverageArea else 0.0
}
