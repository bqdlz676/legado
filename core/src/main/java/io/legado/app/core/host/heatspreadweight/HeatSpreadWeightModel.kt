package io.legado.app.core.host.heatspreadweight

/**
 * 釜品待排序条目：一件釜的受热面积与耗铁量是双权重评分的两个原始量。
 *
 * 为什么把原始量与评分结果分两个模型：原始料单可能反复换权重复算，
 * 分离后同一条目可在两套权重方案下各出一份评分，互不污染。
 * 适用条件：面积与耗铁均为非负有限值；非法条目在 Host 侧剔除计数。
 */
data class HeatSpreadWeightItem(
    val name: String,          // 釜品名号
    val heatedArea: Double,   // 受热面积（平方毫米）
    val ironConsumption: Double // 单件耗铁（立方毫米）
)

/**
 * 双权重评分结果：含排序分、两段贡献分解与名次。
 *
 * 贡献分解口径：受热段占比 = 受热加权分 /（受热加权分 + 耗铁加权分），
 * 耗铁段占比与之互补；两段都为零时各记 0.5，避免除零得到 NaN。
 * 适用条件：score 越大越优；rank 从 1 起按降序落位。
 */
data class HeatSpreadWeightScore(
    val name: String,
    val heatedArea: Double,
    val ironConsumption: Double,
    val heatNorm: Double,      // 受热面积批次归一化值 0–1
    val ironSaving: Double,    // 省铁度归一化值 0–1（耗铁越低越接近 1）
    val heatPart: Double,      // 受热段加权得分
    val ironPart: Double,      // 省铁段加权得分
    val heatShare: Double,   // 受热段贡献占比 0–1
    val ironShare: Double,   // 耗铁段贡献占比 0–1，与 heatShare 互补
    val score: Double,       // 双权重合成分
    val rank: Int,           // 名次（1 起），未上榜为 0
    val scheme: String      // 权重方案名：均衡 / 省铁优先
) {
    /** 受热段是否为主导：贡献占比过半即偏受热釜品。 */
    val isHeatDominant: Boolean
        get() = heatShare > 0.5

    /** 耗铁段是否为主导：与受热主导互补，占比过半即偏省铁釜品。 */
    val isIronDominant: Boolean
        get() = ironShare > 0.5

    /** 评分分解文本：两段占比百分比直读，供榜单明细行落字。 */
    fun breakdownText(): String =
        "受热 ${fmt(heatShare * 100)}% / 省铁 ${fmt(ironShare * 100)}%"

    private fun fmt(v: Double): String = "%.1f".format(v)
}
