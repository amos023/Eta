#!/usr/bin/env python3
"""按提交类型生成发版说明草稿。

用法：TAG=v3.6.5 python3 .github/scripts/release-notes.py
上一个标签到当前标签之间的提交会被归类；没有上一个标签时取全部历史。
"""

from __future__ import annotations

import os
import re
import subprocess
import sys


GROUPS = [
    ("feat", "### 新增"),
    ("perf", "### 优化"),
    ("fix", "### 修复"),
    ("refactor", "### 重构"),
    ("style", "### 样式"),
    ("docs", "### 文档"),
    ("test", "### 测试"),
    ("chore", "### 杂项"),
]
OTHER_HEADING = "### 其他"
# 这些前缀属于发布流程本身，不进用户可见的说明。
SKIP_PREFIXES = ("chore(release)", "Merge", "合并：", "合并")


def git(*args: str) -> str:
    return subprocess.run(
        ["git", *args], capture_output=True, text=True, check=False
    ).stdout.strip()


def previous_tag(tag: str) -> str:
    return git("describe", "--tags", "--abbrev=0", f"{tag}^")


def main() -> int:
    tag = os.environ.get("TAG") or git("describe", "--tags", "--exact-match")
    if not tag:
        print("缺少 TAG 环境变量，也没有正好打在当前提交上的标签", file=sys.stderr)
        return 1

    prev = previous_tag(tag)
    span = f"{prev}..{tag}" if prev else tag
    subjects = [line for line in git("log", "--no-merges", "--pretty=%s", span).splitlines() if line.strip()]

    buckets: dict[str, list[str]] = {}
    for subject in subjects:
        if subject.startswith(SKIP_PREFIXES):
            continue
        match = re.match(r"^(\w+)(?:\(([^)]+)\))?[:：]\s*(.+)$", subject)
        if match:
            kind, scope, text = match.group(1), match.group(2), match.group(3)
            heading = dict(GROUPS).get(kind, OTHER_HEADING)
            line = f"- **{scope}**：{text}" if scope else f"- {text}"
        else:
            heading, line = OTHER_HEADING, f"- {subject}"
        buckets.setdefault(heading, []).append(line)

    out: list[str] = []
    for _, heading in GROUPS:
        items = buckets.get(heading)
        if items:
            out.append(heading)
            out.extend(items)
            out.append("")
    if buckets.get(OTHER_HEADING):
        out.append(OTHER_HEADING)
        out.extend(buckets[OTHER_HEADING])
        out.append("")

    if prev:
        out.append("> 本说明由提交标题自动归类生成，发布前请按实际改动增删。")
        out.append(f"> 对比范围：`{prev}` → `{tag}`（共 {len(subjects)} 个提交，已略过合并与发版提交）。")
    else:
        out.append("> 仓库首个标签，说明覆盖全部提交，发布前请按实际改动增删。")

    print("\n".join(out).strip())
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
