package io.legado.app.core.host.ringcaststep

/**
 * 铸环分阶（ringcaststep）数据模型。
 * 口径：把铸环工艺切为制范 / 化铜 / 浇铸 / 錾纹 / 上环五阶，
 * 按炉温（摄氏度）落阶；四档温度边界与边界归属在本模型写死，测试与 Host 共用。
 */

// 五阶编码：按工艺先后排列，便于顺序校验时直接比较码值大小。
const val STAGE_MOLD = 0    // 制范：冷料备范，炉温尚低
const val STAGE_MELT = 1    // 化铜：料温越过铜熔点区间，铜料软化熔融
const val STAGE_POUR = 2    // 浇铸：铜液达浇注温度，可入范
const val STAGE_CHASE = 3   // 錾纹：热态錾刻纹饰，温度略高于浇铸段
const val STAGE_FIT = 4      // 上环：红热状态下装配衔环，温度最高一档

// 四档温度边界（摄氏度）：B1 起熔、B2 铜熔点、B3 浇注上限、B4 热锻装配上限。
const val BOUNDARY_B1 = 650.0
const val BOUNDARY_B2 = 1083.0
const val BOUNDARY_B3 = 1160.0
const val BOUNDARY_B4 = 1250.0

// 测温绝对量程：低于 -50 或高于 1600 视为仪表异常，不参与落阶。
const val TEMP_MIN = -50.0
const val TEMP_MAX = 1600.0

// 边界邻域容差（摄氏度）：测温 ±5 以内视为贴边，供统计层提示换阶准备。
const val BOUNDARY_TOLERANCE = 5.0

// 错误码：落阶失败时以码值返回，Host 不抛异常。
const val STEP_OK = 0
const val STEP_ERR_NAN = 1      // 炉温为 NaN，仪表读数缺失
const val STEP_ERR_RANGE = 2    // 炉温超出绝对量程，判为仪表异常

/** 铸环分阶输入：炉温摄氏度，批次号留档溯源。 */
data class RingcastStepInput(
    val tempC: Double,
    val batchId: String
)

/**
 * 落阶结果。status 非 OK 时 stageCode 记为 -1，窗口与温差回 0；
 * 合法结果给出所属阶、该阶温度窗口、距下一阶边界的温差与备注。
 */
data class RingcastStepResult(
    val status: Int,
    val stageCode: Int,
    val stageName: String,
    val tempC: Double,
    val windowLow: Double,
    val windowHigh: Double,
    val deltaToNext: Double,
    val batchId: String,
    val note: String
)
