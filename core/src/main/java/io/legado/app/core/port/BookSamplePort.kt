package io.legado.app.core.port

/**
 * 书籍样本装载端口（FU-401：首启无网走内置样本，禁空白书架）。
 *
 * 为什么需要它：首启 / 离线 / 远端书架为空时，阅读壳需要一份可直接上架的内置样本书；
 * 功能器官若直调平台 `assets` 句柄或私有目录，纯 JVM 单测就要起 Android 环境才能喂样本
 * 断言。本端口把「取内置样本书列表」抽象出去：生产实现桥到随包打包的古籍样本，测试实现
 * 落内存登记表。
 *
 * 边界口径：本端口只出样本引用（标识 / 标题 / 正文原始字节），不负责导入书架、不负责
 * 落盘；样本正文损坏 / 缺字节时由实现收敛为失败态，不向调用方抛异常。
 *
 * 禁空白书架：远端无书 / 离线兜底场景下，实现返回的内置样本条目必须带 [SampleRef.fallback]
 * 标记；端口契约不允许返回伪装成「在线书目」的兜底条目。列表为空时的兜底编排由消费方
 * 负责，本端口不伪造样本内容。
 *
 * 零平台包依赖（不引用 android / androidx / ui 包，不接触 assets / filesDir 标识）。
 */
interface BookSamplePort {

    /**
     * 返回当前可上架的样本书列表；首启无网 / 远端为空时给出随包内置样本。
     *
     * @return 样本引用列表；内置兜底条目 [SampleRef.fallback] 为 `true`。实现不得抛异常。
     */
    fun samples(): List<SampleRef>
}

/**
 * 样本书籍引用纯数据 DTO。
 *
 * @property id 稳定标识；内置样本用书名键 / 相对路径，禁止携带平台 URI 句柄。
 * @property title 书架展示标题。
 * @property bytes 样本正文原始字节（TXT 等原始内容，不携带平台文件句柄）。
 * @property fallback 是否为离线兜底样本：`true` 表示该条目来自随包内置样本，用于首启无网 /
 *   远端书架为空时顶上，避免空白书架。
 */
data class SampleRef(
    val id: String,
    val title: String,
    val bytes: ByteArray,
    val fallback: Boolean = false,
)
