package io.legado.app.core.host.fanbladestep

// 扬谷分阶模块：按出口风速把扇车作业切成五阶（装谷 / 开风 / 落谷 / 分流 / 收净），
// 只做工艺阶段注记；四档边界与边界归属在本包写死，不引用其余农事模块。

// 五个作业阶段：code 为阶序；label 为旧式扇车工序名；lowerBound / upperBound 为该阶风速区间（米/秒）；
// guide 为该阶手上动作要点，供注记随阶段一并带出。区间口径写死为左闭右开：下限归本阶，上限归下一阶
enum class StepStage(
    val code: Int,
    val label: String,
    val guide: String,
    val lowerBound: Double,
    val upperBound: Double,
) {
    LOAD(1, "装谷", "谷斗盛谷，闸门合拢，待风起", Double.NEGATIVE_INFINITY, 1.5),
    OPEN(2, "开风", "缓缓启风门，扇车空转试风", 1.5, 3.0),
    FALL(3, "落谷", "提闸门让谷粒匀速下落，借风扬散", 3.0, 4.5),
    SPLIT(4, "分流", "轻谷秕壳随风远去，沉谷落槽分流", 4.5, 6.0),
    CLEAN(5, "收净", "风势收尾，扫集净谷入仓", 6.0, Double.POSITIVE_INFINITY),
}

// 阶段错误码：OK 为风速可判阶；NON_FINITE 为 NaN / 无穷；OUT_OF_RANGE 为负风速或超机械上限
enum class StepError(val label: String) {
    OK("可判阶"),
    NON_FINITE("非有限风速"),
    OUT_OF_RANGE("风速越界"),
}

// 分阶输入：windSpeed 为风道出口风速（米/秒），由形制模块传入，本模块不反推风速
data class StepSpec(val windSpeed: Double)

// 分阶报告：stage 为落定阶段；boundaryHit 记是否恰好落在某档边界上；
// throughputKgS 为该阶落谷速率估算（千克/秒，工艺注记口径）；error 记校验码。
// 越界时 stage 回退为装谷阶占位，报告恒有值，不出 null
data class StepReport(
    val windSpeed: Double,
    val stage: StepStage,
    val boundaryHit: Boolean,
    val throughputKgS: Double,
    val error: StepError,
) {
    val valid: Boolean get() = error == StepError.OK
}

// 阶段窗口注记：把某一阶的阶序、名称、动作要点与风速区间打包，供上层逐阶陈列，不另抄边界
data class StepSummary(
    val stageCode: Int,
    val label: String,
    val guide: String,
    val lowerBound: Double,
    val upperBound: Double,
)

// 边界注记：把相邻两阶的分界名称与风速值配对，供上层刻度陈列，数值取自宿主常量
data class BoundaryNote(
    val label: String,
    val value: Double,
)

// 宿主动作：Classify 提交一次风速判阶；Reset 清空累计计数
sealed class FanbladestepAction {
    data class Classify(val spec: StepSpec) : FanbladestepAction()
    data object Reset : FanbladestepAction()
}
