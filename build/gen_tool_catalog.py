#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""v939: 从 ~/workspace/aicy/TOOL-CATALOG.md 生成模块 asset tool_catalog.txt。
用途（NS 侧本地工具匹配器）：合法工具名集合、描述关键词打分、必填参数/枚举信息。
格式：
  @@@ <tool-name>
  desc <一整行描述（换行已压平，截断 800 字）>
  param <name>|<type>|<req 1/0>|<enum 或 ->|<描述（压平，截断 60 字）>
无参数的工具只有 desc 行。"""
import re
import sys

SRC = "/home/hatch/workspace/aicy/TOOL-CATALOG.md"
OUT = "/home/hatch/workspace/flymebobo-next/build/apktool/assets/tool_catalog.txt"


def flat(s, cap):
    s = re.sub(r"\s+", " ", s).strip()
    return s[:cap]


def main():
    text = open(SRC, encoding="utf-8").read()
    parts = re.split(r"(?m)^### ", text)
    out = []
    count = 0
    for part in parts[1:]:
        lines = part.splitlines()
        name = lines[0].strip()
        if not re.fullmatch(r"[a-z0-9_]+", name):
            continue
        desc = ""
        params = []
        in_params = False
        for ln in lines[1:]:
            s = ln.strip()
            if s.startswith("- 描述："):
                desc = s[len("- 描述："):].strip()
                in_params = False
                continue
            if s.startswith("- 参数"):
                in_params = True
                continue
            if in_params and s.startswith("|"):
                cells = [c.strip() for c in s.strip("|").split("|")]
                if len(cells) < 5 or cells[0] in ("参数",) or set(cells[0]) <= set("-: "):
                    continue
                pname, ptype, preq, penum = cells[0], cells[1], cells[2], cells[3]
                pdesc = "|".join(cells[4:])
                if not re.fullmatch(r"[A-Za-z0-9_]+", pname):
                    continue
                params.append("param %s|%s|%s|%s|%s" % (
                    pname, ptype, "1" if preq == "是" else "0",
                    penum if penum else "-", flat(pdesc, 60)))
        out.append("@@@ " + name)
        out.append("desc " + flat(desc, 800))
        out.extend(params)
        count += 1
    open(OUT, "w", encoding="utf-8").write("\n".join(out) + "\n")
    print("tools:", count, "->", OUT)


if __name__ == "__main__":
    sys.exit(main())
