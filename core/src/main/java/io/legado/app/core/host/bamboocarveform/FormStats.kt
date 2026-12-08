package io.legado.app.core.host.bamboocarveform

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

// 形制派生计算：纯函数集合，不持有状态，便于对同一批竹段重复测算做幂等核对。

/** 形制指标计算器；每个方法对应一条可独立回算的工艺口径。
 *  命名与数据类 FormStats 区分：本对象只承载纯函数与工厂，不持有字段，
 *  避免与 Model 中的派生结果数据类在同包内重名造成重声明冲突。 */
object FormStatsCalculator {

    /** 可刻面周长：外壁展开长度。
     *  为什么用外径而不是内径：可刻面在竹皮外壁，内壁不参与雕刻，
     *  内径只用于壁厚合法性校验，不进入周长口径。 */
    fun perimeter(diameter: Double): Double = PI * diameter

    /** 壁厚比：壁厚占外径的比例。
     *  适用条件：调用前 Host 已保证外径为正有限值，此处不再做除零保护；
     *  若绕过 Host 直接调用，传入非正值会得到无穷大或 NaN，属调用方违约。 */
    fun wallRatio(diameter: Double, wall: Double): Double = wall / diameter

    /** 可刻面利用率：以理想壁厚比为中轴，偏离越远可刻面越打折。
     *  为什么设下限而不是线性清零：极薄料与极厚料仍有部分竹青可用，
     *  直接清零会把可排料误判为废料；下限之上保留 60% 可用面供人工复核。 */
    fun yield(ratio: Double): Double {
        val distance = abs(ratio - FormBound.IDEAL_WALL_RATIO)
        val raw = 1.0 - distance * FormBound.YIELD_SLOPE
        return min(1.0, max(FormBound.YIELD_FLOOR, raw))
    }

    /** 有效刻面面积：周长乘总长再乘利用率。
     *  口径说明：圆柱面沿母线展开为矩形，曲率误差在小直径竹料上可忽略，
     *  因此不再追加曲率修正项；利用率已在壁厚比中计入，这里不重复打折。 */
    fun usableArea(perimeter: Double, length: Double, yield: Double): Double =
        perimeter * length * yield

    /** 估算节数：总长按标准节距均分。
     *  为什么至少记 1 节：零节意味着整段被判为废料，与"可刻段"语义不符；
     *  不足一节的短料仍按一节计，交人工复核是否取直料。 */
    fun nodeCount(length: Double): Int = max(1, floor(length / FormBound.NODE_PITCH).toInt())

    /** 内直径：外径减去两倍壁厚，供 Host 判断壁厚是否吃掉内孔。
     *  仅用于合法性校验，不参与可刻面面积。 */
    fun innerDiameter(diameter: Double, wall: Double): Double = diameter - 2.0 * wall

    /** 零值指标：非法入参的回落对象。
     *  字段全 0，调用方可凭 stats 全零配合 code 识别无效结果，无需判空。 */
    fun zero(): FormStats = FormStats(
        perimeter = 0.0,
        usableArea = 0.0,
        nodeCount = 0,
        wallRatio = 0.0,
        yield = 0.0
    )

    /** 由原始入参一次性组装指标；假设入参已通过 Host 校验。
     *  为什么保留这个聚合入口：Host 校验通过后只做一次组装，
     *  避免周长、面积、节数在多处重复计算导致口径漂移。 */
    fun assemble(diameter: Double, wall: Double, length: Double): FormStats {
        val perimeter = perimeter(diameter)
        val ratio = wallRatio(diameter, wall)
        val rate = yield(ratio)
        val area = usableArea(perimeter, length, rate)
        val nodes = nodeCount(length)
        return FormStats(
            perimeter = perimeter,
            usableArea = area,
            nodeCount = nodes,
            wallRatio = ratio,
            yield = rate
        )
    }

    /** 内孔截面积：按内直径折算圆面积，供判断壁板用料厚薄。
     *  仅作复盘参考，不参与外壁可刻面面积；内孔为负时由 Host 先行拦截。 */
    fun innerArea(diameter: Double, wall: Double): Double {
        val inner = innerDiameter(diameter, wall)
        val radius = inner / 2.0
        return PI * radius * radius
    }

    /** 直径分档：细段/中段/粗段。
     *  分档只服务题材选配，不改变合法性；阈值取自 FormBound，避免两处口径漂移。 */
    fun diameterBand(diameter: Double): FormBand = when {
        diameter <= FormBound.SLIM_MAX -> FormBand.SLIM
        diameter >= FormBound.FAT_MIN -> FormBand.FAT
        else -> FormBand.MIDDLE
    }

    /** 壁厚比是否落在合理区间：过薄易透裂，过厚则竹黄层占比过大不利留青。
     *  返回布尔值供 Host 打标，不直接改利用率，利用率仍由壁厚比偏离度决定。 */
    fun wallSound(ratio: Double): Boolean =
        ratio >= FormBound.RATIO_SOUND_MIN && ratio <= FormBound.RATIO_SOUND_MAX

    /** 利用率分级文案：优/良/可用。
     *  分级阈值与 FormBound 一致；低于良仍记可用，不判废，交人工复核。 */
    fun yieldGrade(rate: Double): String = when {
        rate >= FormBound.YIELD_GOOD -> "优"
        rate >= FormBound.YIELD_FAIR -> "良"
        else -> "可用"
    }

    /** 节距余量：总长扣除整数节距后剩余的不足一节长度。
     *  余量为排料时判断短头能否再取一节的依据；负余量在合法入参下不会出现。 */
    fun leftoverPitch(length: Double): Double {
        val used = floor(length / FormBound.NODE_PITCH) * FormBound.NODE_PITCH
        return length - used
    }

    /** 侧壁体积近似：展开周长乘总长乘壁厚。
     *  用于用料估算，圆柱曲率带来的体积误差在竹刻料量级上忽略；
     *  该值不参与可刻面面积，避免把壁厚重复计入幅面。 */
    fun sideWallVolume(perimeter: Double, length: Double, wall: Double): Double =
        perimeter * length * wall

    /** 指标描述串：把关键口径拼成一行中文，供复盘日志与界面展示。
     *  只读 stats 字段，不重新计算，保证描述与数值同源。 */
    fun describe(stats: FormStats): String =
        "周长 ${"%.1f".format(stats.perimeter)} 毫米，" +
            "面积 ${"%.1f".format(stats.usableArea)} 平方毫米，" +
            "节数 ${stats.nodeCount}，利用率 ${(stats.yield * 100).toInt()}%"
}
