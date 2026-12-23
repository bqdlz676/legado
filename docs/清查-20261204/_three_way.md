# 剩余代码三分单（2026-12-04，数据源 origin/wip/q549-q553-20261129 @ 5958efb4b）

「剩下的代码」按标准表 G 段与 H 段取：18 个零测试包（11175 行主码 / 121 个 .kt）+ 19 处待办标记。按包边界切成三份，任一文件只归一份。

## 第一份（K1）：core 三包 + ui/dict + 12 处收口

- 补测主码：2600 行 / 24 个 .kt（core/bootstrap 560/5、core/receiver 315/4、core/exception 48/8、ui/dict 1677/7）
- 收口待办：H-008、H-010、H-012、H-013、H-014、H-015、H-016、H-019（D23 七处 Token 副本）、H-009 ReaderSheetHost、H-011 RelationActivity、H-017、H-018（Sky 两处），共 12 处
- 选它的理由：core 侧纯函数多、测试好写；D23 七处是同一真值源收敛，必须一个人一口气做完，不能拆。

## 第二份（K2）：lib 五包

- 补测主码：4150 行 / 57 个 .kt（lib/mobi 1633/25、lib/prefs 1343/18、lib/dialogs 598/3、lib/webdav 567/9、lib/aliyun 9/2）
- 收口待办：H-007（lib/cronet 的 TODO("Not yet implemented")）
- 选它的理由：五包都是外部文件/偏好/网盘适配，测试要造临时文件与假响应，性质一致，合成一份最省上下文。

## 第三份（K3）：help 七包 + ui/browser + ui/qrcode

- 补测主码：4425 行 / 40 个 .kt（help/gsyVideo 1745/11、help/glide 712/4、help/coroutine 362/2、help/sensor 256/2、help/exoplayer 251/2、help/crypto 159/2、help/rhino 47/1、ui/browser 774/6、ui/qrcode 119/2）
- 收口待办：H-001（ContentHelp 未实现）、H-002（BubbleResolver 未实现）、H-003、H-004（BiliDanmukuParser 两处）、H-005、H-006（DanmakuAdapter 两处），共 6 处
- 选它的理由：help 下七包互为同类适配层，且唯一有真未实现的就集中在这份里，收口与补测同一个人做，不用来回交接。

## 红线（三份共用）

1. 只改自己那份的目录；跨份改文件立即撤回。
2. build.gradle、settings.gradle、.github/workflows、app/schemas 三份都不准动，要动先报。
3. 本地禁编译，不跑 gradlew/gradle/javac/kotlinc，验证只走云端 CI。
4. 一账号一分支，禁止互相 merge；合流用单提交 cherry-pick。
5. 提交时按文件路径 git add，禁 git add -A，免得把别人的活带进自己分支。

## 文件清单（编号 F-001 起，121 个文件逐个指名）

{FILELIST}
