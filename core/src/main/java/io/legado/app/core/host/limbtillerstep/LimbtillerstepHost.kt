package io.legado.app.core.host.limbtillerstep

/**
 * 制弩分阶入口：输入张弦力，输出四档归属与五阶工序建议。
 * 设计取向：纯函数、不抛异常、非法力值只回状态码；同一入参重复调用结果一致（幂等）。
 */
class LimbtillerstepHost {

    // 主落阶方法：先拦脏值与越界，再按左闭右开口径判定档位，最后配起步工序。
    fun classify(force: Double): LimbtillerstepModel {
        val check = forceCode(force)
        if (check != STEP_OK) {
            return fail(force, check)
        }
        val grade = gradeOf(force)
        val stageIndex = stageForGrade(grade)
        return LimbtillerstepModel(
            force = force,
            grade = grade,
            gradeName = GRADE_NAMES[grade],
            stageIndex = stageIndex,
            stageName = STAGE_NAMES[stageIndex],
            code = STEP_OK,
            message = stepMessageOf(STEP_OK)
        )
    }

    // 档位判定：边界左闭右开，达到下限归高阶；比较顺序从轻到重，先落轻档再逐级上推。
    // 适用条件：力值已通过量程校验，非 NaN 非负。
    fun gradeOf(force: Double): Int {
        if (force < BOUND_MID) return 1
        if (force < BOUND_HEAVY) return 2
        if (force < BOUND_STRONG) return 3
        return 4
    }

    // 档位对应起步工序：轻弩从选柘起，中弩从削臂起，重弩从装牙起，强弩从张弦起。
    // 为什么按档前移：力越大胎具越重，前置备料工序可合并，起步工序相应后移一档。
    fun stageForGrade(grade: Int): Int {
        return when (grade) {
            1 -> 0
            2 -> 1
            3 -> 2
            4 -> 3
            else -> 0
        }
    }

    // 下一工序：序号加一，末阶校准后停在末阶，不越界取空工序名。
    fun nextStage(index: Int): Int {
        val last = STAGE_NAMES.size - 1
        if (index >= last) return last
        if (index < 0) return 0
        return index + 1
    }

    // 工序推进：在原模型上把工序推进一步；非法模型不推进，原样回落。
    // 二阶影响：推进只改工序序号与工序名，档位与力值不动，避免返工后档位漂移。
    fun advance(model: LimbtillerstepModel): LimbtillerstepModel {
        if (!model.isValid()) return model
        val next = nextStage(model.stageIndex)
        return model.copy(
            stageIndex = next,
            stageName = STAGE_NAMES[next]
        )
    }

    // 批量落阶：逐条分类；批量方法本身不抛异常，单条非法不影响其余条目。
    fun classifyBatch(forces: List<Double>): List<LimbtillerstepModel> {
        val out = ArrayList<LimbtillerstepModel>()
        for (force in forces) {
            out.add(classify(force))
        }
        return out
    }

    // 非法条目回包：档位落 0、工序落首阶，保留原始力值与错误码，便于台账复核。
    private fun fail(force: Double, code: Int): LimbtillerstepModel {
        return LimbtillerstepModel(
            force = force,
            grade = 0,
            gradeName = GRADE_NAMES[0],
            stageIndex = 0,
            stageName = STAGE_NAMES[0],
            code = code,
            message = stepMessageOf(code)
        )
    }

    // 三段校验合一：脏值优先于越界，全过回 OK；不抛异常。
    fun validate(force: Double): Int {
        return forceCode(force)
    }

    // 量程自检：力值是否为非负有限数且落在量程内，供外部预检复用。
    fun inRange(force: Double): Boolean {
        return usableNumber(force) && force >= FORCE_MIN && force <= FORCE_MAX
    }

    // 批量挑有效条目：统计与排产只取合法落阶，非法条目留在原批备查。
    fun validOnly(items: List<LimbtillerstepModel>): List<LimbtillerstepModel> {
        val out = ArrayList<LimbtillerstepModel>()
        for (item in items) {
            if (item.isValid()) {
                out.add(item)
            }
        }
        return out
    }

    // 工序总数：对外暴露固定五阶，避免调用方写死下标。
    fun stageCount(): Int {
        return STAGE_NAMES.size
    }

    // 工序名按序号取：越界序号回落首阶名，避免外部按下标取空工序名。
    fun stageNameAt(index: Int): String {
        if (index < 0 || index >= STAGE_NAMES.size) return STAGE_NAMES[0]
        return STAGE_NAMES[index]
    }

    // 档位名按档号取：越界档号回落空档名，供台账兜底展示而不抛异常。
    fun gradeNameOf(grade: Int): String {
        if (grade < 1 || grade >= GRADE_NAMES.size) return GRADE_NAMES[0]
        return GRADE_NAMES[grade]
    }

    // 重械条目判定：直接转模型自身档位判定；非法条目不计入重械。
    fun isHeavy(model: LimbtillerstepModel): Boolean {
        return model.isHeavyGrade()
    }

    // 批量取档号：有效条目回档号，非法条目回零，供分布统计直接落数。
    fun gradeList(items: List<LimbtillerstepModel>): List<Int> {
        val out = ArrayList<Int>()
        for (item in items) {
            out.add(if (item.isValid()) item.grade else 0)
        }
        return out
    }
}
