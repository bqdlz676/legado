// W1071 戥子制秤工艺注记 · 戥杆形制包
// 口径：只做戥杆形制注记（支点、力臂比、分度间距），不依赖权衡、算筹、镜鉴诸包。
package io.legado.app.core.host.dengsteelyform

// 工艺量程常量：杆长按寸计 5–300，最大称量按两计 0–1000；
// 适用条件：传统木/骨戥杆手工制作为准，超出此量程即视为越界回注。
const val DENG_MIN_ROD = 5.0
const val DENG_MAX_ROD = 300.0
const val DENG_MAX_LOAD = 1000.0
// 全量程分度个数：工艺上取百等分，便于星档均匀排列；
// 为什么取百：十进制读数与估读一位都顺手，超出百等分则刻星密度过密易糊。
const val DENG_DIVISIONS = 100
// 盘臂占杆长下限：提纽不能贴到挂盘端，否则短臂力矩失真；
// 适用条件：木杆有握持与系纽余量，低于此比例判工艺建议扣分。
const val DENG_MIN_PAN_ARM_RATIO = 0.15
// 砣尾余量比例：砣走到满量程后杆尾还要留一段空杆，防止砣滑出；
// 为什么留 5%：手工刻星有误差余量，满载砣位不顶到杆尾。
const val DENG_TAIL_MARGIN = 0.05

// 错误码口径：0 为有效；正数逐一对应一种工艺越界。
// 落调用方按码分流展示，全程不抛异常、不产生除零。
object DengSteelyCode {
    const val OK = 0
    const val ROD_INVALID = 1      // 杆长非正、非有限（NaN/Inf）
    const val TARE_NEGATIVE = 2     // 皮重为负或非有限
    const val LOAD_INVALID = 3      // 最大称量非正或非有限
    const val ROD_OVER = 4         // 杆长超上限
    const val TARE_OVER_LOAD = 5    // 皮重已压过最大称量，秤无余量
    const val LOAD_OVER = 6        // 最大称量超上限
}

// 戥杆形制模型：输入原样保留便于回溯，派生量只在有效入参下计算。
// 适用条件：皮重与最大称量同单位（两），杆长单位（寸）；单位混用不在本包处理。
data class DengSteelyModel(
    val rodLength: Double,        // 输入杆长，寸；越界时原样回注
    val tare: Double,            // 输入皮重，两
    val maxLoad: Double,         // 输入最大称量，两
    val pivotFromPan: Double,     // 支点距挂盘端距离，寸
    val pivotFromTail: Double,    // 支点距杆尾（砣行程端）距离，寸
    val armRatio: Double,         // 力臂比 = 砣臂 / 盘臂，恒为正
    val divisionCount: Int,       // 全量程分度个数，工艺固定百等分
    val spacing: Double,          // 相邻星档间距，寸
    val divisionValue: Double,    // 单星分度值，两
    val errorCode: Int,          // 见 DengSteelyCode，0 为有效
    val note: String             // 工艺注记：为什么这样算、适用条件
)

// 单颗星档记录：序号从 1 起，位置沿砣臂从零点起量；
// 适用条件：只在有效形制模型上生成，越界模型不出星档表。
data class DengStar(
    val index: Int,          // 星档序号
    val position: Double,    // 距支点的砣向距离，寸
    val divisionValue: Double // 该星档累计分度值，两
)

// 力矩复核记录：空盘与满载两侧力矩是否在臂比内自洽；
// 为什么留复核位：形制注记要能回算，防止支点与臂比互相打架。
data class DengMomentCheck(
    val zeroBalanced: Boolean,    // 空盘力矩是否可由零点砣位压住
    val fullLoadBalanced: Boolean, // 满载力矩是否在砣臂行程内
    val note: String             // 复核结论与适用条件
)

// 工艺建议条目：级别分 提示/留意/改进，文案说清原因；
// 适用条件：建议只作注记，不回写模型派生量。
data class DengAdvice(
    val level: String,   // 提示 / 留意 / 改进
    val text: String     // 建议内容与理由
)

// 戥型分级：按单星分度值归大戥/中戥/小戥/毫戥；
// 与校星分阶包的档级口径呼应，但本处只按分度值落型，不涉工序。
object DengGrade {
    const val LARGE = "大戥"
    const val MID = "中戥"
    const val SMALL = "小戥"
    const val TINY = "毫戥"
}
