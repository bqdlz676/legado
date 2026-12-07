package io.legado.app.core.host.moldcrackblank

/**
 * 六种兜底 Host：对空墨锭、零锭宽、负锭长、全 NaN、极巨、极微
 * 各返回一个确定的 [BlankOutcome]，全程不抛异常、不返回 null。
 *
 * 落档优先级（先命中先归属，注释写死，便于回溯）：
 * 1. 三个尺寸均非有限数 → [BlankStatus.ALL_NAN]；
 * 2. 三个尺寸全为零 → [BlankStatus.EMPTY]；
 * 3. 锭长为负 → [BlankStatus.NEGATIVE_LENGTH]；
 * 4. 锭宽为零 → [BlankStatus.ZERO_WIDTH]；
 * 5. 任一单边超上限 → [BlankStatus.OVERSIZE]；
 * 6. 任一单边低下限、单值 NaN 或负宽负厚 → [BlankStatus.UNDERSIZE]；
 * 7. 其余 → [BlankStatus.VALID]。
 *
 * 为什么优先级这样排：全 NaN 无法做任何比较，必须最先截获；
 * 全零与零宽都是“零”，但全零是空锭、零宽是有长有厚却压不成形，分开留档；
 * 负值先按锭长归类，残余非法量统一收入极微档，不留无主状态。
 */
class MoldCrackBlankHost {

    /**
     * 只落档不出结果：供只需要状态枚举的调用方使用。
     * 判定优先级与 [resolve] 完全一致，不另立一套规则。
     */
    fun classifyStatus(input: BlankStickInput): BlankStatus = classify(input)

    /**
     * 一笔录入的完整描述：落档注记加处置建议，合并为一行留档文案。
     * 适用条件：任意非法入参均可调用，不抛异常。
     */
    fun describe(input: BlankStickInput): String {
        val outcome = resolve(input)
        return "${outcome.note}；${suggestion(outcome.status)}"
    }

    /**
     * 兜底入口：接收录入对象，返回确定结果。
     * 适用条件：字段可为任意 Double，含 NaN、无穷大、零、负值；
     * 本函数不做任何平台调用，纯函数落档。
     */
    fun resolve(input: BlankStickInput): BlankOutcome {
        val status = classify(input)
        val volume = if (status == BlankStatus.VALID) {
            input.length * input.width * input.thickness
        } else {
            0.0
        }
        return BlankOutcome(status = status, volumeCm3 = volume, note = noteFor(status))
    }

    /**
     * 便捷重载：直接传三个尺寸。
     * 为什么保留数值重载：表单直填场景省去组装对象的样板。
     */
    fun resolve(length: Double, width: Double, thickness: Double): BlankOutcome =
        resolve(BlankStickInput(length, width, thickness))

    /**
     * 批量兜底：逐笔落档，返回与输入等长的结果列表。
     * 适用条件：列表可为空；每笔都不抛异常，坏数据各自落档留痕。
     */
    fun resolveAll(inputs: List<BlankStickInput>): List<BlankOutcome> =
        inputs.map { resolve(it) }

    /** 逐档判定，顺序见类注释；每个分支只归属一类状态 */
    private fun classify(input: BlankStickInput): BlankStatus {
        if (input.isAllNonFinite()) {
            return BlankStatus.ALL_NAN
        }
        if (input.isAllZero()) {
            return BlankStatus.EMPTY
        }
        if (input.isNegativeLength()) {
            return BlankStatus.NEGATIVE_LENGTH
        }
        if (input.isZeroWidth()) {
            return BlankStatus.ZERO_WIDTH
        }
        val oversize = input.length > MAX_DIM ||
            input.width > MAX_DIM ||
            input.thickness > MAX_DIM
        if (oversize) {
            return BlankStatus.OVERSIZE
        }
        val undersize = input.hasNonFinite() ||
            input.length < MIN_DIM ||
            input.width < MIN_DIM ||
            input.thickness < MIN_DIM
        if (undersize) {
            return BlankStatus.UNDERSIZE
        }
        return BlankStatus.VALID
    }

    /** 每档对应一句固定中文注记，保证留档文案一致 */
    private fun noteFor(status: BlankStatus): String = when (status) {
        BlankStatus.VALID -> "尺寸有限且落在工艺区间内，按整锭折算"
        BlankStatus.EMPTY -> "长宽厚全为零，按空墨锭兜底"
        BlankStatus.ZERO_WIDTH -> "锭宽为零，锭体无法压制成形"
        BlankStatus.NEGATIVE_LENGTH -> "锭长为负，属录入笔误退回校核"
        BlankStatus.ALL_NAN -> "三个尺寸均非有限数，无法折算形制"
        BlankStatus.OVERSIZE -> "单边尺寸超过上限，疑似录入串档"
        BlankStatus.UNDERSIZE -> "单边尺寸低于下限或含残余非法量，按碎料兜底"
    }

    /**
     * 每档对应的处置建议：异常档给出回退方向，合法档提示进入核算。
     * 为什么把建议与注记分开：注记描述事实，建议描述下一步，台账可分别取用。
     */
    fun suggestion(status: BlankStatus): String = when (status) {
        BlankStatus.VALID -> "进入形制核算链路"
        BlankStatus.EMPTY -> "补录锭体尺寸后重新提交"
        BlankStatus.ZERO_WIDTH -> "核对锭宽是否漏填"
        BlankStatus.NEGATIVE_LENGTH -> "退回录入人校核长度正负号"
        BlankStatus.ALL_NAN -> "检查数据源是否传入空值或非法字符"
        BlankStatus.OVERSIZE -> "核对是否把料块尺寸误填为锭体"
        BlankStatus.UNDERSIZE -> "按碎料归集或补录完整尺寸"
    }

    /** 判定是否空墨锭，供上层单点查询 */
    fun isEmpty(input: BlankStickInput): Boolean = input.isAllZero()

    /** 判定是否零锭宽，供上层单点查询 */
    fun isZeroWidth(input: BlankStickInput): Boolean = input.isZeroWidth()

    /** 判定是否负锭长，供上层单点查询 */
    fun isNegativeLength(input: BlankStickInput): Boolean = input.isNegativeLength()

    /** 超过上限的边数：0 表示无超上限边，供定位是哪一边录入串档 */
    fun oversizeSideCount(input: BlankStickInput): Int =
        input.sideValues().count { it > MAX_DIM }

    /** 低于下限或非有限的边数：供极微档定位残余非法量落在哪一边 */
    fun undersizeSideCount(input: BlankStickInput): Int =
        input.sideValues().count { !it.isFinite() || it < MIN_DIM }

    /** 从一批录入中筛出合法锭；结果顺序与输入一致 */
    fun legalInputs(inputs: List<BlankStickInput>): List<BlankStickInput> =
        inputs.filter { resolve(it).isValid() }

    /** 从一批录入中筛出异常兜底锭；与 [legalInputs] 互补 */
    fun illegalInputs(inputs: List<BlankStickInput>): List<BlankStickInput> =
        inputs.filter { resolve(it).isIllegal() }

    /** 状态中文名直取，避免上层自行拼枚举文案 */
    fun statusLabel(status: BlankStatus): String = status.label

    /** 是否全 NaN/无穷大：全批非有限数才成立，单值脏值归极微 */
    fun isAllNan(input: BlankStickInput): Boolean = input.isAllNonFinite()

    /** 是否含超上限边：任一边超上限即成立 */
    fun isOversize(input: BlankStickInput): Boolean = oversizeSideCount(input) > 0

    /** 是否含低下限或非有限边：任一边命中即成立 */
    fun isUndersize(input: BlankStickInput): Boolean = undersizeSideCount(input) > 0

    /** 落档状态中文名直取，等价于 resolve(input).label() */
    fun resolveLabel(input: BlankStickInput): String = resolve(input).label()

    /** 零边数直取模型口径，供区分空锭与单边缺失残锭 */
    fun zeroSideCount(input: BlankStickInput): Int = input.zeroSideCount()

    companion object {
        /** 最小单边尺寸（cm），与形制包口径一致 */
        const val MIN_DIM = 0.1

        /** 最大单边尺寸（cm），与形制包口径一致 */
        const val MAX_DIM = 30.0
    }
}
