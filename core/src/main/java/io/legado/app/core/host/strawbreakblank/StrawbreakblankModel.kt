package io.legado.app.core.host.strawbreakblank

/**
 * 兜底结果模型。
 * 为什么兜底也用完整数据类：六种坏输入各返确定对象，字段类型全非空、数值全有限，
 * 上层拿到后可直接进汇总，不必再判 null；适用条件：本模型不抛异常、不存 NaN。
 */
data class StrawbreakblankModel(
    // 兜底类别编号：1 空衣体 / 2 零肩宽 / 3 负衣长 / 4 全 NaN / 5 极巨超限 / 6 极微低于下限
    val kindCode: Int,
    // 兜底类别中文名：与 kindCode 一一对应，供注记展示
    val kindLabel: String,
    // 原始衣长：坏输入原值保留，便于回放是哪一道量取坏了
    val sourceLength: Double,
    // 原始肩宽：原值保留
    val sourceShoulder: Double,
    // 原始下摆展开度：原值保留
    val sourceHem: Double,
    // 兜底安全衣长：夹到可行区间内的代表值，供后续试算沿用
    val safeLength: Double,
    // 兜底安全肩宽：夹到可行区间内的代表值
    val safeShoulder: Double,
    // 兜底安全下摆：夹到可行区间内的代表值
    val safeHem: Double,
    // 兜底安全披覆面积：按安全三件套粗算的非负面积
    val safeArea: Double,
    // 兜底安全草量：按安全面积折算的非负束数
    val safeGrass: Double,
    // 兜底安全覆盖面：非负投影面积
    val safeCover: Double,
    // 兜底原因：一句话说明触发的是哪类坏输入
    val reason: String,
    // 恢复提示：人工复核时先查哪一道，避免直接重编整件
    val recoveryHint: String
) {
    // 兜底类别固定为 1–6；Host 出厂时保证，Stats 只据此分桶
    val isFallback: Boolean get() = kindCode in 1..6
}
