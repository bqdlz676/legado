package io.legado.app.core.host.lastfitstep

/**
 * 纳底分阶模块（lastfitstep）：按鞋底布层数归入四档厚薄，并落到对应工序阶段。
 * 为什么分阶只看层数：纳底工序的排产节奏由袼褙厚薄决定，层数越厚越靠后段工序吃工。
 * 适用条件：层数为正整数；非法层数由 Host 返回错误对象，Model 层不抛异常。
 */

/**
 * 五道工序阶段，按生产先后排序。
 * 为什么用枚举带 order：阶段顺序是工艺纪律，禁止用裸字符串比较先后。
 * 适用条件：order 从 1 起连续编号，新增阶段只能追加在末尾。
 */
enum class LastfitstepStage(val code: String, val order: Int, val label: String) {
    /** 第一阶：打袼褙，把碎布裱叠成底坯。 */
    PREP_BOARD("S1", 1, "打袼褙"),

    /** 第二阶：裁鞋面，按鞋样剪出帮面布片。 */
    CUT_UPPER("S2", 2, "裁鞋面"),

    /** 第三阶：纳鞋底，沿十字网格扎线成底。 */
    STITCH_SOLE("S3", 3, "纳鞋底"),

    /** 第四阶：绱鞋帮，把帮面与鞋底缝合成型。 */
    LASH_UPPER("S4", 4, "绱鞋帮"),

    /** 第五阶：楦型定形，上楦撑出鞋腔轮廓后晾干定型。 */
    LAST_SHAPE("S5", 5, "楦型定形")
}

/**
 * 鞋底厚薄四档，区间为左闭右闭。
 * 为什么边界值归低档：手工排料先按薄料备工，层数刚到边界即按低档准备，可避免虚加厚料造成的备料返工；
 * 因此判定时上界用 <= 归入当前档，边界 3、5、7 均不跨入高一档。
 * 适用条件：层数 1–20 为成鞋范围；档内再由 Host 映射到工序阶段。
 */
enum class LastfitstepGrade(
    val code: String,
    val minLayers: Int,
    val maxLayers: Int,
    val label: String,
    val anchorStage: LastfitstepStage,
    val workloadHours: Double
) {
    /** 薄底档：1–3 层，轻纳即可，落纳鞋底阶，单条约 1.5 工时。 */
    THIN("G1", 1, 3, "薄底", LastfitstepStage.STITCH_SOLE, 1.5),

    /** 中薄档：4–5 层，常纳，落纳鞋底阶，单条约 2.0 工时。 */
    MEDIUM_THIN("G2", 4, 5, "中薄", LastfitstepStage.STITCH_SOLE, 2.0),

    /** 厚底档：6–7 层，纳底后重点绱帮，落绱鞋帮阶，单条约 3.0 工时。 */
    THICK("G3", 6, 7, "厚底", LastfitstepStage.LASH_UPPER, 3.0),

    /** 特厚档：8–20 层，成型吃工在楦型定形，落楦型定形阶，单条约 4.5 工时。 */
    EXTRA_THICK("G4", 8, 20, "特厚", LastfitstepStage.LAST_SHAPE, 4.5)
}

/** 分阶判定结果：非法层数时档位与阶段取兜底值，不返回 null。 */
data class LastfitstepStepResult(
    val ok: Boolean,
    val errorCode: Int,
    val errorMessage: String,
    val layers: Int,
    val grade: LastfitstepGrade?,
    val stage: LastfitstepStage?,
    val reason: String
)

/**
 * 排产计划记录：把档位、落阶、工时与工序段打包，供排产单直接取用。
 * 为什么单列计划记录：分阶判定回答落在哪阶，计划记录回答还要走几阶、吃多少工。
 */
data class LastfitstepSchedule(
    val layers: Int,
    val grade: LastfitstepGrade,
    val stage: LastfitstepStage,
    val workloadHours: Double,
    val chain: List<LastfitstepStage>
)

/** 错误码常量表：与形制包错开号段，便于批次复盘时按码定位模块。 */
object LastfitstepError {
    /** 判定成功。 */
    const val OK = 2001

    /** 层数为 NaN 或无穷大，无法比较区间。 */
    const val ERR_NAN = 2002

    /** 层数小于 1：没有布层不成底。 */
    const val ERR_NEG = 2003

    /** 层数超过 20：超出成鞋厚底上限。 */
    const val ERR_OVER = 2004
}

/** 层数合法区间常量。 */
object LastfitstepBounds {
    /** 层数下限：至少一层布才谈得上纳底。 */
    const val LAYERS_MIN = 1

    /** 层数上限：二十层已近硬底靴，再多针针扎不透。 */
    const val LAYERS_MAX = 20

    /** 档间边界值：3、5、7，按 Model 注释的口径归低档。 */
    val BOUNDARIES = listOf(3, 5, 7)
}
