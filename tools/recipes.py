"""Rebuild the Chinese crafting reference with Python 3.9+."""
from pathlib import Path
from collections import Counter
import json

root = Path(__file__).resolve().parents[1]
res = root / "src/main/resources"
def read(p):
    return json.loads(p.read_text(encoding="utf-8-sig"))

lang = read(res / "assets/awr/lang/zh_cn.json")
def name(id):
    key = id.replace(":", ".")
    return lang.get("item." + key, lang.get("block." + key, id))

def ingredient(value):
    if "tag" in value:
        return "`#" + value["tag"] + "`"
    return "`" + value["item"] + "`"

shaped, loose = [], []
for file in sorted((res / "data/awr/recipe").glob("*.json")):
    r = read(file)
    out = r["result"]["id"]
    title = f'{name(out)} × {r["result"].get("count",1)}'
    link = f'[`{out}`](../{file.relative_to(root).as_posix()})'
    if r["type"] == "minecraft:crafting_shaped":
        grid = "<br>".join("`" + row.replace(" ", "·") + "`" for row in r["pattern"])
        keys = "<br>".join(f'{k} = {ingredient(v)}' for k,v in r["key"].items())
        shaped.append(f"| {title} | {link} | {grid} | {keys} |")
    elif r["type"] == "minecraft:crafting_shapeless":
        costs = "、".join(f"{k} × {n}" for k,n in Counter(map(ingredient,r["ingredients"])).items())
        loose.append(f"| {title} | {link} | {costs} |")
    else:
        raise ValueError(file)
lines = ["# 古代战争2：阿斯特拉 · 工作台配方索引", "",
    "[项目首页](../README.md) · [玩家手册](guide.md) · [生成脚本](../tools/recipes.py)", "",
    f"共 {len(shaped)+len(loose)} 份工作台配方。用页面搜索查中文名或 ID，点击产物 ID 查看配方源文件。带 # 的条目代表可接受该标签下的任一材料。铸造车间、建筑施工、招募和机场补给另行结算，不在本表内。", "",
    f"## 有序合成（{len(shaped)}）", "", "按行从上往下摆放，· 代表空格。字母只在当前行所示的配方内有效。", "",
    "| 产物 | ID | 布局 | 材料 |", "| --- | --- | --- | --- |", *shaped, "",
    f"## 无序合成（{len(loose)}）", "", "材料可放任意位置。数量代表所占合成格数，每格消耗一件。", "",
    "| 产物 | ID | 材料 |", "| --- | --- | --- |", *loose, ""]
(root / "docs").mkdir(exist_ok=True)
(root / "docs/recipes.md").write_text("\n".join(lines),encoding="utf-8")
