package io.legado.app.core.host.moatstep

/**
 * 防御五阶，由低到高：夯土、版筑、砖包、瓮城、多重。
 * 为什么枚举顺序即等级序：升阶路径与阶间比较直接复用 ordinal，
 * 不再另维护一张名次表，避免两处口径不一致。
 *
 * @param label 城郭形制注记用的汉文阶名
 * @param minScore 阶下界（含）
 * @param maxScore 阶上界（含）
 */
enum class DefenseStage(val label: String, val minScore: Int, val maxScore: Int) {
    HANGTU("夯土", 0, 19),
    BANZHU("版筑", 20, 39),
    ZHUBAO("砖包", 40, 59),
    WENGCHENG("瓮城", 60, 79),
    DUOCHONG("多重", 80, 100)
}

/**
 * 阶边界：下界含、上界含。
 * 等值归属写死在枚举分值里，Host 层只做落阶查询，不临时改边界。
 */
data class StageBoundary(val stage: DefenseStage, val lower: Int, val upper: Int)

/**
 * 落阶结果。
 * @param stage 落定阶；分值越界时兜底最低阶夯土，errorCode 标明非法
 * @param score 原始分值，原样带回供 Stats 复核
 * @param boundary 命中阶的边界区间
 * @param errorCode 0 成功；1 分值越界
 */
data class StageAssigned(
    val stage: DefenseStage,
    val score: Int,
    val boundary: StageBoundary,
    val errorCode: Int
)

/** 合法分值下界：防御强度评分从 0 起算。 */
const val SCORE_MIN = 0

/** 合法分值上界：百分制封顶 100，超出按越界处理。 */
const val SCORE_MAX = 100

/** 阶数固定为五：Stats 列序与测试断言以此为准，增减阶需同步改枚举。 */
const val STAGE_COUNT = 5
