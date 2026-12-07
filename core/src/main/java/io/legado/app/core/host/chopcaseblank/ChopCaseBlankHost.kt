package io.legado.app.core.host.chopcaseblank

/**
 * 六种兜底入口（Host 层）。
 *
 * 职责：识别案例并归一化，对外只暴露 resolve。
 * 二阶影响：上层任何空态、断网、缺字段场景都拿本层结果落盘展示；
 * 因此本层绝不返回 null、绝不抛异常，所有分支都有确定结果对象。
 */
object ChopCaseBlankHost {

    /**
     * 解析一组筷身参数：先 classify，再 normalize，最后复核区间。
     * 幂等：纯函数，同一入参多次调用结果一致。
     */
    fun resolve(input: ChopCaseBlankInput): ChopCaseBlankResult {
        val case = ChopCaseBlankModel.classify(input)
        val result = ChopCaseBlankModel.normalize(input, case)
        // 复核是最后一道防线：万一归一化漏收口，仍按区间边界再夹一次，不向外抛错。
        if (!ChopCaseBlankModel.inRange(result)) {
            return ChopCaseBlankModel.normalize(input, case)
        }
        return result
    }

    /** 散值重载：口径与对象重载一致。 */
    fun resolve(lengthMm: Double, headMm: Double, tailMm: Double): ChopCaseBlankResult {
        return resolve(ChopCaseBlankInput(lengthMm, headMm, tailMm))
    }
}
