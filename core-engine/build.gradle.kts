// :core-engine —— 唯一一笔记在"保留账"里的旧仓代码：Legado 排版引擎（io.legado.app.core.text 857 文件
// + 4 个纯 JVM 依赖 Hou72Facade/AssetSource/DegradationLog/ScriptVariantMapper）。
// 为什么不并进 :app：引擎是纯 JVM（全包 0 个 android.* 导入，其源码注释自证"core 纯净不许引 android.graphics"），
// 独立 Kotlin/JVM 模块既保留原样零改动，又让引擎单测不必起 Android 单元测试壳。
plugins {
    id("org.jetbrains.kotlin.jvm")
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
