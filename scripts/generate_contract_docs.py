"""Regenerate readable contract documents from checked-in JSON sources."""

from __future__ import annotations

import hashlib
import json
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
BASE = ROOT / "docs/contracts"


def digest(value) -> str:
    raw = json.dumps(value, ensure_ascii=False, sort_keys=True, separators=(",", ":"))
    return hashlib.sha256(raw.encode("utf-8")).hexdigest()


def type_text(schema) -> str:
    if "$ref" in schema:
        return schema["$ref"].rsplit("/", 1)[-1]
    if "anyOf" in schema:
        return " / ".join(type_text(s) for s in schema["anyOf"])
    if "oneOf" in schema:
        return " 或 ".join(type_text(s) for s in schema["oneOf"])
    if "const" in schema:
        return "固定值 " + json.dumps(schema["const"], ensure_ascii=False)
    if "enum" in schema:
        return " / ".join(str(s) for s in schema["enum"])
    if schema.get("type") == "array":
        return type_text(schema["items"]) + "[]"
    return schema.get("type", "组合约束")


def constraints(schema) -> str:
    keys = ("minimum", "maximum", "minLength", "maxLength", "minItems", "maxItems", "uniqueItems", "pattern", "format")
    return "；".join(f"{k}={schema[k]}" for k in keys if k in schema)


def dictionary_text(models) -> str:
    lines = ["# 共享字段字典", "", "版本：0.4。由 models.schema.json 自动生成，请修改源模型后运行 scripts/generate_contract_docs.py。",
             "", f"<!-- source-sha256: {digest(models)} -->", "",
             "必填且可空的字段仍要发送null；只有明确可选字段才可省略。跨字段规则由规则文档和语义校验补充。", ""]
    for name, schema in models.items():
        lines += ["## " + name, "", schema.get("description", "HTTP或WebSocket引用结构。"), ""]
        if "properties" in schema:
            lines += ["| 字段 | 必填 | 类型/可空 | 限制与含义 |", "| --- | --- | --- | --- |"]
            for key, prop in schema["properties"].items():
                desc = "；".join(x for x in [prop.get("description", ""), constraints(prop)] if x).replace("|", "\\|")
                required = "是" if key in schema.get("required", []) else "否"
                lines.append(f"| `{key}` | {required} | {type_text(prop)} | {desc} |")
        else:
            lines.append(f"类型：{type_text(schema)}。限制：{constraints(schema) or '见枚举或固定值'}。")
        lines.append("")
    return "\n".join(lines)


def matrix_text(catalog) -> str:
    lines = ["# 接口追踪矩阵", "", "版本：0.4，评审稿。由 traceability.json 自动生成。前后端入口及测试均为计划名称，尚无业务实现。",
             "", f"<!-- source-sha256: {digest(catalog)} -->", "",
             "来源：[追踪元数据](contracts/traceability.json)、[OpenAPI](contracts/openapi.json)、[WS Schema](contracts/websocket.schema.json)、[字段字典](contracts/字段字典.md)、[正反例](contracts/examples.json)。",
             "", "## 1. 需求到接口", "", "| 需求 | HTTP | 客户端命令 | 服务端事件 |", "| --- | --- | --- | --- |"]
    for requirement in catalog["requirements"]:
        groups = [",".join(r["id"] for r in catalog[g] if requirement in r["requirements"]) or "无独立入口" for g in ("http", "clientCommands", "serverEvents")]
        if requirement.startswith("M"):
            groups[1] = "沿用W01-W08，按MP01-MP09验收"
            groups[2] = "沿用" + ",".join(r["id"] for r in catalog["serverEvents"]) + "，按对应容量启用"
        lines.append("| " + requirement + " | " + " | ".join(groups) + " |")
    lines += ["", "## 2. HTTP操作逐项对应", "", "路径省略 /api/v1。请求/响应完整字段和可空性引用共享模型；HTTP状态和错误码按OpenAPI每个操作定义。"]
    for row in catalog["http"]:
        parameters = "；".join(p["in"] + " " + p["name"] + ("（必填）" if p["required"] else "（可选）") for p in row["parameters"]) or "无路径/查询参数"
        examples = [row["examples"].get("request"), row["examples"]["response"], *row["examples"]["errors"]]
        lines += ["", f"### {row['id']} {row['operationId']}", "",
                  f"- 需求：{'、'.join(row['requirements'])}；页面：{row['page']}。",
                  f"- 接口：{row['method'].upper()} `{row['path']}`；成功HTTP {row['successStatus']}；身份：{row['auth']}。",
                  f"- 前端：`{row['frontend']}`，计划文件 `{row['frontendFile']}`。",
                  f"- 后端：`{row['backendPackage']}.{row['backend']}`；请求模型 {row['requestModel'] or '无JSON请求体'}，data模型 {row['responseModel']}，外壳 {row['envelopeModel']}。",
                  f"- 参数：{parameters}。", f"- 错误：{'、'.join(row['errors'])}；HTTP错误结构统一ErrorResponse。",
                  f"- 示例ID：{'、'.join(x for x in examples if x)}。",
                  f"- 用例 {'、'.join(row['tests'])}：{row['testAssertions']}"]
    lines += ["", "## 3. 客户端命令逐项对应", "", "共用/ws/game，全部带protocolVersion=1.0。前六种修改命令成功/拒绝收E02；成员状态变化收E03；离房完成定向收E08，不再收成员快照。W07成功收E03，W08成功收E06，失败收E07。保存操作ACK只确认受理，提交结果看E03/E08。"]
    for row in catalog["clientCommands"]:
        lines += ["", f"### {row['id']} {row['type']}", "",
                  f"- 需求：{'、'.join(row['requirements'])}；页面：{row['page']}。",
                  f"- 前端：`{row['frontend']}`；后端：`{row['backend']}`。",
                  f"- 模型：{row['schema']}；示例：{row['example']}。",
                  f"- 用例 {'、'.join(row['tests'])}：{row['testAssertions']}"]
    lines += ["", "## 4. 服务端事件逐项对应", ""]
    for row in catalog["serverEvents"]:
        lines += [f"### {row['id']} {row['type']}", "",
                  f"- 后端：`{row['backend']}`；前端：`{row['frontend']}`。",
                  f"- 模型：{row['schema']}；示例：{row['example']}；需求：{'、'.join(row['requirements'])}。",
                  f"- 用例 {'、'.join(row['tests'])}：{row['testAssertions']}", ""]
    lines += ["## 5. 联调完成判定", "", "每个C_Hxx/C_Wxx/C_Exx覆盖对应断言；Schema验证字段结构，实际后端验证权限和金额语义，页面按操作验收。当前均为计划用例，文档正反例通过不等于业务已完成。多人阶段按MP01-MP09单独验收。", ""]
    return "\n".join(lines)


def delivery_text(mapping, catalog) -> str:
    lines = ["# 功能页面接口覆盖表", "", "版本：0.4，评审稿。由frontend-map.json与traceability.json生成，禁止手改。所有组件、方法和用例均为计划，不是实现/测试结果。",
             "", f"<!-- source-sha256: {digest([mapping, catalog])} -->", "",
             "范围：9个路由页面及P00全局模块、F01—F13、全部HTTP/客户端命令/服务端事件。完整流程见 [实现规格](12-完整功能与前后端实现规格.md)，字段/交互见 [页面规格](13-前端页面与交互详细规格.md)，原始接口见 [07](07-接口追踪矩阵.md)。",
             "", "## 1. 功能到页面与模块", "", "| 功能 | 页面 | 后端模块 | 前端模块 | 验收计划 | 完成条件 |", "| --- | --- | --- | --- | --- | --- |"]
    for row in mapping["features"]:
        lines.append("| " + " | ".join([row["id"], ",".join(row["pages"]), ",".join(row["backendModules"]), ",".join(row["frontendModules"]), ",".join(row["tests"]), row["completion"]]) + " |")
    indices = {section: {r["id"]: r for r in catalog[section]} for section in ("http", "clientCommands", "serverEvents")}
    lines += ["", "## 2. 页面到接口和两端入口", ""]
    for page in mapping["pages"]:
        lines += [f"### {page['id']} {page['component']}", "", f"路由：`{page['route'] or '全局，无独立路由'}`；计划文件：`{page['frontendFile']}`。",
                  "", f"需求：{','.join(page['requirements'])}；页面状态：{','.join(page['states'])}；计划验收：{','.join(page['tests'])}。",
                  "", "| ID/类型 | 前端入口 | Java入口 | 请求/响应或消息模型 | 契约测试 |", "| --- | --- | --- | --- | --- |"]
        for section in indices:
            for ref in page[section]:
                row = indices[section][ref]
                if section == "http":
                    label = f"{ref} {row['method'].upper()} {row['path']}"
                    models = f"{row['requestModel'] or '无body'} → {row['envelopeModel']}"
                    if row["parameters"]:
                        models += "；" + ",".join(p["in"] + ":" + p["name"] for p in row["parameters"])
                    backend = row["backendPackage"] + "." + row["backend"]
                else:
                    label = ref + " " + row["type"]
                    models, backend = row["schema"], row["backend"]
                lines.append(f"| {label} | `{row['frontend']}` | `{backend}` | {models} | {','.join(row['tests'])} |")
        lines.append("")
    lines += ["## 3. 覆盖的边界", "", "校验器保证本表引用的ID有效、每个既有接口/事件至少被一处页面或全局模块使用、F01—F13均有两端模块/页面/验收计划、路由不重复，并检查生成漂移。它不证明实现存在，也不验证用户能实际完成流程；真实UI/G/S/B/C用例在业务阶段执行。", ""]
    return "\n".join(lines)


def generated_documents() -> dict[Path, str]:
    models = json.loads((BASE / "models.schema.json").read_text(encoding="utf-8"))["$defs"]
    catalog = json.loads((BASE / "traceability.json").read_text(encoding="utf-8"))
    mapping = json.loads((BASE / "frontend-map.json").read_text(encoding="utf-8"))
    return {BASE / "字段字典.md": dictionary_text(models), ROOT / "docs/07-接口追踪矩阵.md": matrix_text(catalog),
            ROOT / "docs/14-功能页面接口覆盖表.md": delivery_text(mapping, catalog)}


if __name__ == "__main__":
    for path, text in generated_documents().items():
        path.write_text(text, encoding="utf-8")
        print(path.relative_to(ROOT))
