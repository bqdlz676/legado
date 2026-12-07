FORMAT: v1.1
RECEIPT: W690 | 新建 16 | 测试 44 | 判废 1 | 对照组 0
① core/src/main/java/io/legado/app/core/host/shelfperibolos/ShelfperibolosHost.kt::packColumns（列数 n=floor((W+g)/(s+g))，W<s 时 n=0）
② core/src/main/java/io/legado/app/core/host/shelfstylobate2/ShelfstylobateHost.kt::totalOf（层书脊总宽=Σ 各书脊宽，超差判 overflow）
③ core/src/main/java/io/legado/app/core/host/shelfstylobate2/ShelfstylobateHost.kt::ratioOf（压缩比=min(1,capacity/total)，总宽 0 取 1）
④ core/src/main/java/io/legado/app/core/host/shelftympanum/ShelftympanumHost.kt::rowCountAt（第 i 行=max(0,base-(rows-1-i)×step)，顶端非空才 safe）
⑤ core/src/main/java/io/legado/app/core/host/shelfmetoche/ShelfmetocheHost.kt::onAlign（首末列错位与修正量=(首错位+末错位)/2，容差内判 aligned）
⑥ core/src/main/java/io/legado/app/core/host/shelfmetoche/ShelfmetocheModel.kt::MetocheStage（四态 Ready/Degraded/Empty/Failed）
未验证: 编译+单测，待云端 CI
交接：shelfstylobate 目录与他单先到草稿并存，本单基座配重包落 shelfstylobate2，对方文件不删不改；四包包间互不 import；时间经 nowMs 入参口径未在本单事件中出现，Host 未接系统钟。
