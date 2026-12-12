package io.legado.app.assembly

/**
 * 目录表中的一条 host 状态机记录。
 *
 * 形状事实（T14 抽样核对 core/host 2236 包得出）：
 * - Host 绝大多数是无参普通类，少量是 Kotlin `object` 单例，极少数构造器必填参数；
 * - Stats 既有可变计数器普通类，也有全参 data class 快照，还有部分 Stats 类型落在 Model.kt；
 * - Model.kt 一般是一组 data class / enum / object 的集合，没有统一的可实例化主类，
 *   因此 [modelFqcn] 只作描述与回链，运行时不反射构造 Model。
 *
 * 三个 FQCN 都允许为 null：历史目录里存在空目录、纯契约包等没有可反射类的情况，
 * 运行时必须把 null 当作「缺类」兜底，不允许崩。
 *
 * @param pkg 完整包名，形如 ``io.legado.app.core.host.abacusweight``
 * @param domain 域标签（weight / form / blank / step ...），由脚本按 slug 后缀归并
 * @param displayName 人读名，取 Host 类名去后缀后的驼峰拆分
 * @param modelFqcn Model 主类型 FQCN，仅描述用，不实例化
 * @param hostFqcn Host 类或对象 FQCN；null 表示目录未解析到 Host 声明
 * @param statsFqcn Stats 类或对象 FQCN；null 表示目录未解析到 Stats 声明
 * @param dependsOnAndroid 源码是否 import android. / androidx.（由生成脚本扫描 import 行判定）
 */
data class HostEntry(
    val pkg: String,
    val domain: String,
    val displayName: String,
    val modelFqcn: String?,
    val hostFqcn: String?,
    val statsFqcn: String?,
    val dependsOnAndroid: Boolean
)
