package io.legado.app.core.host.foldlayerstep

/**
 * foldlayerstep 叠剪分阶：按折叠次数把剪纸工序落到五档之一。
 * 五阶为起稿、折叠、粗剪、细镂、揭离；四档边界把整数折叠次数切进五个区间。
 * 本文件只承载工序口径与数据契约，判定流程在 Host，批次汇总在 Stats。
 */

/** 分阶口径常量：四条边界把折叠次数轴切成五段；边界值归属在 Host 注释中写死理由。 */
object StepSpec {
    // 第一条边界：达到 1 次对折离开起稿，进入折叠阶。
    const val BOUNDARY_ONE: Int = 1
    // 第二条边界：达到 3 次对折离开折叠，进入粗剪阶。
    const val BOUNDARY_TWO: Int = 3
    // 第三条边界：达到 5 次对折离开粗剪，进入细镂阶。
    const val BOUNDARY_THREE: Int = 5
    // 第四条边界：达到 7 次对折离开细镂，进入揭离阶。
    const val BOUNDARY_FOUR: Int = 7
    // 折叠次数硬上限：与形制包同口径，超过即视为录入越界。
    const val MAX_FOLD: Int = 12
}

/** 判定错误码：0 为落阶成功，其余按入参类别编号，不抛异常、不靠异常分流。 */
object StepCode {
    // 落阶成功，阶段字段有效。
    const val OK: Int = 0
    // 折叠次数非法：负整数或超硬上限。
    const val BAD_FOLD: Int = 1
    // 参考厚度为 NaN：浮点辅助入参缺失，按非法入参兜底。
    const val BAD_NAN: Int = 2
}

/** 工序阶段：code 为阶序，zh 为工艺注记用中文名。 */
enum class CutStage(val code: Int, val zh: String) {
    // 第一阶：起稿，折次为零，只在纸上描样定位。
    DRAFT(1, "起稿"),
    // 第二阶：折叠，完成基础对折，尚未下剪。
    FOLD(2, "折叠"),
    // 第三阶：粗剪，沿轮廓剪去大块余纸。
    ROUGH(3, "粗剪"),
    // 第四阶：细镂，在叠层上凿刻细纹与镂空。
    FINE(4, "细镂"),
    // 第五阶：揭离，剪毕掀开叠层、整理成品。
    RELEASE(5, "揭离");

    companion object {
        // 按阶序取阶段；越序编号回退起稿，保证查表永不落空。
        // 预留，尚未接线：当前 Host 经 stage.code 正向取值，未反查本查表。
        fun ofCode(code: Int): CutStage {
            // 遍历枚举逐项匹配；匹配不到时回退首阶，避免返回 null。
            return values().firstOrNull { it.code == code } ?: DRAFT
        }
    }
}

/** 分阶入参：折叠次数为主判据，参考厚度仅作 NaN 兜底校验，不参与落阶。 */
data class FoldLayerStepInput(
    // 折叠次数，整数；落阶的唯一主依据。
    val foldCount: Int,
    // 参考单层厚度，毫米；仅用于捕获浮点缺失，合法入参传正数即可。
    val referenceThicknessMm: Double
)

/** 阶段区间：记录某一阶对应的折次下界与上界，供台账与测试核对左闭右开口径。 */
data class StageInterval(
    // 区间下界（含）；起稿阶下界记 0。
    val lower: Int,
    // 区间上界（不含）；揭离阶上界记一个大于 MAX_FOLD 的哨兵值。
    val upper: Int,
    // 该区间对应的工序阶段。
    val stage: CutStage
)

/** 分阶出参：合法时落定阶段，非法时带回错误码与说明，对象永远非 null。 */
data class FoldLayerStepResult(
    // 是否落阶成功；false 时阶段字段为兜底起稿，不可当作真实工序。
    val ok: Boolean,
    // 错误码，取值见 StepCode；OK 表示落阶有效。
    val code: Int,
    // 落定阶段；失败时回退 DRAFT，备注里注明兜底原因。
    val stage: CutStage,
    // 阶段中文名留档，便于台账直接展示而不必再查枚举。
    val stageZh: String,
    // 紧邻的上一条边界值；用于核对区间归属，未触边界时记 0。
    val nearestBoundary: Int,
    // 人可读的判定说明，写明区间口径与边界归属理由。
    val message: String
)
