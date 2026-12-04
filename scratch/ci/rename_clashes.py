#!/usr/bin/env python3
# 修复 Redeclaration 成片根因：同文件 object/同名数据类冲突 + 同包跨文件通用枚举名冲突。
import re, os

BASE = "core/src/main/java/io/legado/app/core/"
TEST = "core/src/test/java/io/legado/app/core/"

def tok(old):
    return re.compile(r"(?<![A-Za-z0-9_])" + re.escape(old) + r"(?![A-Za-z0-9_])")

def read(p): return open(p, encoding="utf-8").read()
def write(p, t): open(p, "w", encoding="utf-8").write(t)

def patch_tokens(path, repls, keep_lines=None):
    if not os.path.exists(path):
        print("!! missing", path); return
    lines = read(path).splitlines(keepends=True)
    out = []
    for line in lines:
        if keep_lines and keep_lines(line):
            out.append(line); continue
        for old, new in repls:
            line = tok(old).sub(new, line)
        out.append(line)
    write(path, "".join(out))

def patch_str(path, repls):
    if not os.path.exists(path):
        print("!! missing", path); return
    text = read(path)
    for old, new in repls:
        text = text.replace(old, new)
    write(path, text)

# ---------- A. 快照数据类改名（保留 object 门面） ----------
# main：保护 object 声明行与含 `Old.` 限定符的 KDoc 行；其余同名 token 视为快照类型。
snapshots = [
    ("compute/ColophonLayout.kt", "compute/ColophonLayoutTest.kt", "ColophonLayout", "ColophonLayoutSnapshot"),
    ("compute/SealStampLayout.kt", "compute/SealStampLayoutTest.kt", "SealStampLayout", "SealStampLayoutSnapshot"),
    ("compute/ExcerptCardLayout.kt", "compute/ExcerptCardLayoutTest.kt", "ExcerptCardLayout", "ExcerptCardLayoutSnapshot"),
    ("render/InkBleedProfile.kt", "render/InkBleedProfileTest.kt", "InkBleedProfile", "InkBleedProfileSnapshot"),
    ("render/InkStrokeProfile.kt", "render/InkStrokeProfileTest.kt", "InkStrokeProfile", "InkStrokeProfileSnapshot"),
]
for main, test, old, new in snapshots:
    print("==", main)
    patch_tokens(BASE + main, [(old, new)],
                 keep_lines=lambda l, o=old: l.lstrip().startswith("object " + o + " ") or (o + ".") in l)
    tpath = TEST + test
    if os.path.exists(tpath):
        text = read(tpath)
        for a, b in [(": " + old, ": " + new),
                     ("<" + old + ",", "<" + new + ","),
                     ("," + old + ">", "," + new + ">"),
                     ("<" + old + ">", "<" + new + ">"),
                     ("(" + old + ")", "(" + new + ")")]:
            text = text.replace(a, b)
        write(tpath, text)

# ---------- B. 门面对象改名（只动声明行 + 外部调用点；数据类/枚举引用保留） ----------
print("== CharDictStats")
patch_str(BASE + "dict/char/CharDictStats.kt",
          [("object CharDictStats {", "object CharDictStatsResolver {")])
patch_str(TEST + "dict/char/CharDictKernelTest.kt",
          [("CharDictStats.from", "CharDictStatsResolver.from")])

print("== AmbiguityPolicy")
patch_str(BASE + "person/disambiguate/AmbiguityPolicy.kt",
          [("object AmbiguityPolicy {", "object AmbiguityPolicyResolver {")])
patch_str(TEST + "person/disambiguate/DisambiguateTest.kt",
          [("AmbiguityPolicy.decide", "AmbiguityPolicyResolver.decide")])

print("== TopicManifest")
patch_str(BASE + "topics/catalog/TopicManifest.kt",
          [("object TopicManifest {", "object TopicManifestResolver {")])
patch_str(TEST + "topics/catalog/TopicCatalogKernelTest.kt",
          [("TopicManifest.from", "TopicManifestResolver.from")])

print("== TopicStats")
patch_str(BASE + "topics/catalog/TopicStats.kt",
          [("object TopicStats {", "object TopicStatsResolver {")])
patch_str(TEST + "topics/catalog/TopicCatalogKernelTest.kt",
          [("TopicStats.compute", "TopicStatsResolver.compute")])

print("== SentenceStats")
patch_str(BASE + "text/sentence/SentenceStats.kt",
          [("class SentenceStats(private val", "class SentenceStatsAnalyzer(private val")])
patch_str(TEST + "text/sentence/SentenceStatsTest.kt",
          [("SentenceStats().analyze", "SentenceStatsAnalyzer().analyze")])

# ---------- C. 同包跨文件通用枚举前缀化 ----------
enums = [
    ("compute/BookPlateLayout.kt", "compute/BookPlateLayoutTest.kt",
        [("ClampReason", "BookPlateClampReason"), ("InsufficientReason", "BookPlateInsufficientReason")]),
    ("compute/BookshelfStack.kt", "compute/BookshelfStackTest.kt",
        [("InsufficientReason", "BookshelfInsufficientReason")]),
    ("compute/ColophonLayout.kt", "compute/ColophonLayoutTest.kt",
        [("ClampReason", "ColophonClampReason"), ("InsufficientReason", "ColophonInsufficientReason"),
         ("ColophonInput", "ColophonLayoutInput")]),
    ("compute/SealStampLayout.kt", "compute/SealStampLayoutTest.kt",
        [("ClampReason", "SealStampClampReason"), ("InsufficientReason", "SealStampInsufficientReason")]),
    ("render/InkBleedProfile.kt", "render/InkBleedProfileTest.kt",
        [("RejectionReason", "InkBleedRejectionReason"), ("InsufficientReason", "InkBleedInsufficientReason")]),
    ("render/InkBurstParticleSystem.kt", "render/InkBurstParticleSystemTest.kt",
        [("RejectionReason", "InkBurstSystemRejectionReason")]),
    ("render/InkBurstParticles.kt", "render/InkBurstParticlesTest.kt",
        [("InsufficientReason", "InkBurstParticlesInsufficientReason")]),
    ("render/InkStrokeProfile.kt", "render/InkStrokeProfileTest.kt",
        [("RejectionReason", "InkStrokeRejectionReason"), ("InsufficientReason", "InkStrokeInsufficientReason")]),
    ("render/InkStrokeSmoothing.kt", "render/InkStrokeSmoothingTest.kt",
        [("RejectionReason", "InkSmoothingRejectionReason"), ("InsufficientReason", "InkSmoothingInsufficientReason")]),
    ("render/ProsodyRenderSegment.kt", "render/ProsodyRenderSegmentTest.kt",
        [("InsufficientReason", "ProsodyInsufficientReason")]),
]
for main, test, repls in enums:
    print("==", main)
    patch_tokens(BASE + main, repls)
    tpath = TEST + test
    if os.path.exists(tpath):
        patch_tokens(tpath, repls)

print("done")
