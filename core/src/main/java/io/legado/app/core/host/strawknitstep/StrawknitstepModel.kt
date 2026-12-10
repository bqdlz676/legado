package io.legado.app.core.host.strawknitstep

/**
 * 编缀分阶结果模型。
 * 为什么模型同时存密度与档位：落阶判定要可回放——验收时拿密度原值对边界，
 * 只存档位会丢失"恰在边界"的归属证据；适用条件：密度单位统一为束/掌，不与面积密度混用。
 */
data class StrawknitstepModel(
    // 编片密度：每掌宽度上编入的草束数，越大越密实
    val density: Double,
    // 落阶编号：1 理草 / 2 打结 / 3 编片 / 4 缀合成衣 / 5 扎领带
    val stageCode: Int,
    // 落阶中文名：与 stageCode 一一对应，供工艺注记直接展示
    val stageName: String,
    // 是否命中边界值：恰等于四道边界之一时置真，便于测试断言归属口径
    val onBoundary: Boolean,
    // 本阶下界（束/掌）：含边界归属在内的闭区间下界，回放判定时可直接复算
    val lowerBound: Double,
    // 本阶上界（束/掌）：高阶起步前的开区间上界，最高阶上界记为量程顶
    val upperBound: Double,
    // 距下一阶起编还差多少束/掌；已到最高阶时为 0
    val gapToNext: Double,
    // 本阶工艺注记：一句话说明该阶手上做什么、验收看什么，随档位带出
    val craftNote: String,
    // 密度观感档位：疏 / 较疏 / 适中 / 密实，供注记侧写编片质感
    val densityBand: String,
    // 交接检查项：升入本阶前要确认的上一阶收尾事项
    val handoverCheck: String,
    // 错误码：0 成功；非 0 为非法密度档位
    val errorCode: Int,
    // 错误说明：非法密度时给出中文原因，成功时为完成提示；不抛异常、不返回 null
    val message: String
) {
    // 成功判定集中在模型上：Stats 与测试只看 errorCode == 0
    val isValid: Boolean get() = errorCode == 0
}
