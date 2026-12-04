#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""集藏·文总集 七十五部落库（2026-12-02 单）。

职责（对应 docs/数据-文总集入库-20261202.md）：
- 从殆知阁 sparse 克隆的 git 对象树逐字取 blob（``git cat-file blob HEAD:<路径>``），
  落盘 ``app/src/main/assets/books/``；落盘前后用 ``git hash-object`` 复算对象 sha1 比对。
- 体检：UTF-8 严格解码、非空行数、字节/字/行、sha256；作者按书内题署与传统署名，
  题署不明记「旧题/佚名」，现代辑本在名字后括注整理层。
- 登记：幂等重建 ``_catalog.tsv``（剔除本单上一轮写入的行后重追），续 SOURCES.md 第十三节，
  并把 ``build-books.py`` 的 ``EXPECTED_TOTAL`` 改为磁盘实测总数。

幂等：连跑两次，catalog / SOURCES / 批次 manifest 字节不变（时间戳写死，不取当前时刻）。
只读约束：不跑 ``data-manifest.py --update``；不改既有 241 部、不改 .kt、不碰 lexicon 目录。
"""
import hashlib
import json
import os
import re
import subprocess
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CACHE = os.path.join(REPO_ROOT, "data_scripts", "_cache", "dz-sparse")
BOOKS = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "books")
CATALOG = os.path.join(BOOKS, "_catalog.tsv")
SOURCES = os.path.join(BOOKS, "SOURCES.md")
BUILD_PY = os.path.join(REPO_ROOT, "data_scripts", "build-books.py")
MANIFEST = os.path.join(REPO_ROOT, "data_scripts", "_cache",
                        "wenzongji-import-20261202.json")

SOURCE_URL = "https://github.com/garychowcmu/daizhigev20"
EDITION = "殆知阁古代文献库快照 20261202·公版古籍整理本"
LICENSE = "公版（汉文古籍/古典小说，作者与注家卒年超期）"
FETCH_TS = "2026-12-03 CST"  # 写死取件时刻，保证两次跑产物字节一致
DIR = "集藏/文总集"
BATCH_MARKER = DIR + "/"
COLUMNS = ["file", "bytes", "chars", "lines", "sha256", "title",
           "author", "底本(版本)", "许可", "来源", "status"]

# 作者按书内题署（文首书名页 / 序跋 / 四库提要“某编/某辑/某撰”句）与传统署名抽定；
# 题署不明者前缀「旧题」，现代辑本/汇编本在名字后括注整理层。key = 仓内路径。
AUTHOR_MAP = {
    "集藏/文总集/三国志文类.txt": ("佚名（不着撰人名氏）", "待核"),
    "集藏/文总集/东汉文纪.txt": ("明梅鼎祚编", "已核"),
    "集藏/文总集/中州名贤文表.txt": ("明刘昌编", "已核"),
    "集藏/文总集/二程文集.txt": ("宋程颢、程颐（合集）", "已核"),
    "集藏/文总集/五百家播芳大全文粹.txt": ("宋魏齐贤、叶棻同编", "已核"),
    "集藏/文总集/元文类.txt": ("元苏天爵编", "已核"),
    "集藏/文总集/元艺圃集.txt": ("明李蓘编", "已核"),
    "集藏/文总集/全上古三代秦汉三国六朝文.txt": ("清严可均辑", "已核"),
    "集藏/文总集/全唐文.txt": ("清敕撰（董诰等奉敕编）", "已核"),
    "集藏/文总集/全蜀艺文志.txt": ("明周复俊撰", "已核"),
    "集藏/文总集/全辽文.txt": ("陈述（辑校）", "待核"),
    "集藏/文总集/六朝文絜.txt": ("清许梿选", "已核"),
    "集藏/文总集/六臣注文选.txt": ("梁萧统编（唐李善等六臣注）", "已核"),
    "集藏/文总集/北齐文纪.txt": ("明梅鼎祚编", "已核"),
    "集藏/文总集/南齐文纪.txt": ("明梅鼎祚编", "已核"),
    "集藏/文总集/古文关键.txt": ("宋吕祖谦编", "已核"),
    "集藏/文总集/古文苑.txt": ("旧题佚名（宋章樵注）", "待核"),
    "集藏/文总集/古文观止.txt": ("清吴楚材、吴调侯编", "已核"),
    "集藏/文总集/古文辞类纂.txt": ("清姚鼐纂", "已核"),
    "集藏/文总集/古文雅正.txt": ("清蔡世远编", "已核"),
    "集藏/文总集/古文集成.txt": ("旧题王霆震编（宋）", "待核"),
    "集藏/文总集/后周文纪.txt": ("明梅鼎祚编", "已核"),
    "集藏/文总集/吴都文粹.txt": ("宋郑虎臣编", "已核"),
    "集藏/文总集/吴都文粹续集.txt": ("明钱谷撰", "已核"),
    "集藏/文总集/唐代墓志汇编续集.txt": ("佚名（现代墓志汇编整理本）", "待核"),
    "集藏/文总集/唐宋元名表.txt": ("明胡松编", "已核"),
    "集藏/文总集/唐宋八大家文钞.txt": ("明茅坤编", "已核"),
    "集藏/文总集/唐宋文醇.txt": ("清敕撰（官修）", "已核"),
    "集藏/文总集/唐文拾遗续拾.txt": ("清陆心源辑", "已核"),
    "集藏/文总集/唐文粹.txt": ("宋姚铉编", "已核"),
    "集藏/文总集/唐文续拾.txt": ("清陆心源辑", "已核"),
    "集藏/文总集/囘文类聚.txt": ("宋桑世昌编", "已核"),
    "集藏/文总集/宋文纪.txt": ("明梅鼎祚编", "已核"),
    "集藏/文总集/宋文选.txt": ("旧题佚名（宋人选宋文）", "待核"),
    "集藏/文总集/宋文鉴.txt": ("宋吕祖谦编", "已核"),
    "集藏/文总集/崇古文诀.txt": ("宋楼昉编", "已核"),
    "集藏/文总集/序跋集萃.txt": ("佚名（现代辑本）", "待核"),
    "集藏/文总集/御选古文渊鉴.txt": ("清敕撰（官修）", "已核"),
    "集藏/文总集/御选唐宋文醇.txt": ("清敕撰（官修）", "已核"),
    "集藏/文总集/成都文类.txt": ("宋袁说友等编", "已核"),
    "集藏/文总集/文章正宗.txt": ("宋真德秀编", "已核"),
    "集藏/文总集/文章轨范.txt": ("宋谢枋得编", "已核"),
    "集藏/文总集/文章辨体汇选.txt": ("明贺复征编", "已核"),
    "集藏/文总集/文编.txt": ("明唐顺之编", "已核"),
    "集藏/文总集/文苑英华.txt": ("宋李昉等奉敕编", "已核"),
    "集藏/文总集/文苑英华辨证.txt": ("宋彭叔夏撰", "已核"),
    "集藏/文总集/文选.txt": ("梁萧统编（唐李善注）", "已核"),
    "集藏/文总集/文选昭明文选.txt": ("梁萧统编（唐李善注）", "已核"),
    "集藏/文总集/文选注.txt": ("唐李善注", "已核"),
    "集藏/文总集/文选补遗.txt": ("宋陈仁子撰", "已核"),
    "集藏/文总集/文选详注.txt": ("梁萧统编（唐李善注，宋尤袤刻本）", "已核"),
    "集藏/文总集/文选颜鲍谢诗评.txt": ("元方回撰", "已核"),
    "集藏/文总集/新安文献志.txt": ("明程敏政撰", "已核"),
    "集藏/文总集/明文海.txt": ("清黄宗羲编", "已核"),
    "集藏/文总集/明文衡.txt": ("明程敏政编", "已核"),
    "集藏/文总集/明文霱.txt": ("明刘士鏻评选", "已核"),
    "集藏/文总集/晚明二十家小品.txt": ("施蛰存（编选）", "待核"),
    "集藏/文总集/晚清文选.txt": ("佚名（现代选本）", "待核"),
    "集藏/文总集/梁文纪.txt": ("明梅鼎祚编", "已核"),
    "集藏/文总集/汉魏南北朝墓志汇编.txt": ("佚名（现代墓志汇编整理本）", "待核"),
    "集藏/文总集/清文精选.txt": ("刘文武编", "待核"),
    "集藏/文总集/皇明文征.txt": ("明何乔远选", "已核"),
    "集藏/文总集/皇清文颖.txt": ("清敕撰（官修）", "已核"),
    "集藏/文总集/皇霸文纪.txt": ("明梅鼎祚编", "已核"),
    "集藏/文总集/经义模范.txt": ("佚名（不着撰人名氏）", "待核"),
    "集藏/文总集/续碑传选集.txt": ("佚名（碑传集续辑本）", "待核"),
    "集藏/文总集/西汉文纪.txt": ("明梅鼎祚编", "已核"),
    "集藏/文总集/论学绳尺.txt": ("宋魏天应编（林子长注）", "已核"),
    "集藏/文总集/辽文萃.txt": ("清王仁俊辑", "已核"),
    "集藏/文总集/释文纪.txt": ("明梅鼎祚编", "已核"),
    "集藏/文总集/钦定四书文.txt": ("清敕撰（方苞等选）", "已核"),
    "集藏/文总集/陈文纪.txt": ("明梅鼎祚编", "已核"),
    "集藏/文总集/隋文纪.txt": ("明梅鼎祚编", "已核"),
    "集藏/文总集/香艳丛书.txt": ("清张廷华辑", "已核"),
    "集藏/文总集/骈体文钞.txt": ("清李兆洛编", "已核"),
}

# 阙卷/残卷实况（据四库提要与卷端卷尾题识；不假定全文）。
NOTES = {
    "集藏/文总集/全上古三代秦汉三国六朝文.txt":
        "卷端题七百四十六卷，卷尾方功惠跋作七百四十七卷；分十五集起上古迄隋，全书存形，非残卷。",
    "集藏/文总集/五百家播芳大全文粹.txt":
        "存一百十卷（四库抄本）；朱彝尊所见宋刻二百卷本已佚，四库提要称此本寻检首尾似无阙佚。",
    "集藏/文总集/吴都文粹续集.txt":
        "五十六卷补遗二卷；提要称第五十三、五十四卷俱佚，第五十卷亦残，今本沿其阙。",
    "集藏/文总集/古文集成.txt":
        "七十八卷；提要称以十干为纪，有后集而后集佚之，今存甲至癸前集。",
    "集藏/文总集/唐代墓志汇编续集.txt":
        "现代墓志汇编整理本，按年号编次，阙志以 □ 存形；非古本足帙。",
    "集藏/文总集/汉魏南北朝墓志汇编.txt":
        "现代墓志汇编整理本，末附伪志/疑伪目录；阙字以 □ 存形。",
    "集藏/文总集/续碑传选集.txt":
        "碑传集续辑选本，篇末注所出卷次；非完帙，为辑录节选。",
}

JUAN_RE = re.compile(r"卷[一二三四五六七八九十百千零〇\d]+|巻[一二三四五六七八九十百千零〇\d]+")


def git(*args, input_bytes=None):
    p = subprocess.run(["git", "-C", CACHE, *args], input=input_bytes,
                       capture_output=True, check=True)
    return p.stdout


def tree_entries(prefix):
    out = git("ls-tree", "HEAD", prefix.rstrip("/") + "/").decode("utf-8")
    rows = []
    for ln in out.splitlines():
        meta, path = ln.split("\t", 1)
        _, _, sha = meta.split()
        rows.append((sha, path))
    return rows


def sha256_bytes(raw: bytes) -> str:
    return hashlib.sha256(raw).hexdigest()


def tsv_escape(v) -> str:
    return str(v).replace("\t", " ").replace("\n", " ").strip()


def load_catalog():
    with open(CATALOG, encoding="utf-8") as f:
        raw = [ln.rstrip("\n") for ln in f if ln.strip()]
    header = raw[0].split("\t")
    assert header == COLUMNS, "catalog 表头漂移：%s" % header
    rows = [ln.split("\t") for ln in raw[1:]]
    return header, rows


def is_batch_row(cols) -> bool:
    return BATCH_MARKER in cols[9]


def main():
    existing_on_disk = {n for n in os.listdir(BOOKS) if n.endswith(".txt")}
    header, old_rows = load_catalog()
    old_batch_files = {r[0] for r in old_rows if is_batch_row(r)}

    entries, skipped, pending = [], [], []

    for tree_sha, path in tree_entries(DIR):
        name = os.path.basename(path)
        try:
            raw = git("cat-file", "blob", "HEAD:" + path)
        except subprocess.CalledProcessError as e:
            pending.append({"path": path, "reason": "cat-file 取件失败: %s"
                            % e.stderr.decode("utf-8", "replace").strip()})
            continue
        # git 对象 id = sha1("blob <size>\0<content>")，hash-object 复算比对树记录。
        obj_id = git("hash-object", "-t", "blob", "--stdin",
                     input_bytes=raw).decode().strip()
        if obj_id != tree_sha:
            pending.append({"path": path, "reason": "sha1 不符 树=%s 实=%s"
                            % (tree_sha, obj_id)})
            continue
        try:
            text = raw.decode("utf-8")
        except UnicodeDecodeError as e:
            pending.append({"path": path, "reason": "UTF-8 解码失败: %s" % e})
            continue

        if name in existing_on_disk and name not in old_batch_files:
            skipped.append({"path": path, "file": name,
                             "reason": "既有书目已在库，保留原文件不覆盖"})
            continue

        stem = os.path.splitext(name)[0]
        lines = text.splitlines()
        nonempty = [ln.strip() for ln in lines if ln.strip()]
        if not nonempty:
            pending.append({"path": path, "reason": "空文本"})
            continue
        chars = sum(1 for c in text if not c.isspace())
        author, status = AUTHOR_MAP.get(path, ("旧题佚名", "待核"))

        juans = [ln.strip() for ln in nonempty if JUAN_RE.search(ln)]
        full = os.path.join(BOOKS, name)
        if not os.path.exists(full) or open(full, "rb").read() != raw:
            with open(full, "wb") as f:
                f.write(raw)

        source = "殆知阁 sparse 克隆 · %s · %s" % (path, SOURCE_URL)
        entries.append({
            "file": name, "bytes": len(raw), "chars": chars,
            "lines": len(nonempty), "sha256": sha256_bytes(raw),
            "title": stem, "author": author, "底本(版本)": EDITION,
            "许可": LICENSE, "来源": source, "status": status,
            "git_path": path,
            "head": nonempty[0][:60], "tail": nonempty[-1][:60],
            "juan_first": juans[0][:60] if juans else "",
            "juan_last": juans[-1][:60] if juans else "",
            "note": NOTES.get(path, ""),
        })

    entries.sort(key=lambda e: e["file"])

    # 清理上一轮本单落盘、本轮已不再纳入的孤儿 txt（只删批次标记名下文件）。
    new_files = {e["file"] for e in entries}
    for orphan in old_batch_files - new_files:
        op = os.path.join(BOOKS, orphan)
        if os.path.isfile(op):
            os.remove(op)

    # 幂等重建 catalog：保留非本单旧行，追入本单新行。
    kept = [r for r in old_rows if not is_batch_row(r)]
    new_rows = [[e[c] for c in COLUMNS] for e in entries]
    all_rows = sorted(kept + new_rows, key=lambda r: r[0])
    with open(CATALOG, "w", encoding="utf-8") as f:
        f.write("\t".join(COLUMNS) + "\n")
        for r in all_rows:
            f.write("\t".join(tsv_escape(x) for x in r) + "\n")

    # 续 SOURCES.md 第十三节：先剥掉上一轮本单写出的同节，再重写（幂等）。
    with open(SOURCES, encoding="utf-8") as f:
        md = f.read()
    sec_start = md.find("## 十三、文总集")
    if sec_start >= 0:
        md = md[:sec_start].rstrip() + "\n"
    md += "\n## 十三、文总集\n\n"
    md += ("底本均出自殆知阁 sparse 克隆 git 对象树（`git cat-file blob HEAD:<路径>` 直取），"
           "源仓 %s ，公版古籍整理本，整理层无现代版权声明。本部为诗文总集，备典故、名物、"
           "诗文用典与人物出场语料。\n\n" % SOURCE_URL)
    for e in entries:
        md += "- %s — %s — %s — PD（古籍原文，整理本无版权声明） — %s ｜ 取件 %s ｜ sha256 %s\n" % (
            e["title"], e["author"], EDITION, e["git_path"], FETCH_TS,
            e["sha256"][:12])
    md += "\n"
    notes = ["《%s》%s" % (e["title"], e["note"].rstrip("。；"))
             for e in entries if e["note"]]
    md += ("残阙实况（不假定全文）：" + "；".join(notes) + "。\n")
    with open(SOURCES, "w", encoding="utf-8") as f:
        f.write(md)

    # 更新 EXPECTED_TOTAL 为磁盘实测总数（只改常量与其注释，不动其余逻辑）。
    total_on_disk = len([n for n in os.listdir(BOOKS) if n.endswith(".txt")])
    with open(BUILD_PY, encoding="utf-8") as f:
        bp = f.read()
    bp = re.sub(r"^# 2026-12-03：集藏文总集.*\n", "", bp, flags=re.M)
    bp = re.sub(
        r"EXPECTED_TOTAL = \d+",
        "# 2026-12-03：集藏文总集七十五部落库（与既有 241 部按文件名差集，无重名覆盖），"
        "241 → %d。\nEXPECTED_TOTAL = %d" % (total_on_disk, total_on_disk),
        bp, count=1)
    with open(BUILD_PY, "w", encoding="utf-8") as f:
        f.write(bp)

    manifest = {
        "total_on_disk": total_on_disk,
        "new_count": len(entries),
        "skipped": skipped,
        "pending": pending,
        "sum_bytes": sum(e["bytes"] for e in entries),
        "sum_chars": sum(e["chars"] for e in entries),
        "sum_lines": sum(e["lines"] for e in entries),
        "entries": [{k: e[k] for k in
                     ("file", "title", "author", "status", "git_path",
                      "bytes", "chars", "lines", "sha256", "head", "tail",
                      "juan_first", "juan_last", "note")} for e in entries],
    }
    with open(MANIFEST, "w", encoding="utf-8") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=2, sort_keys=True)

    print("IMPORT: 新增 %d / 跳过已在库 %d / pending %d / 磁盘总数 %d" % (
        len(entries), len(skipped), len(pending), total_on_disk))
    return 0


if __name__ == "__main__":
    sys.exit(main())
