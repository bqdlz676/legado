// 对照版独立工程：不复用 10.9GB 的旧仓构建图，setup 秒级、CI checkout 只拉一个源码树。
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "luowen-contrast"
include(":app")
include(":core-engine")
