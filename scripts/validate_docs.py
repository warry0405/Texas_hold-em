"""Validate this project's documentation contracts with Python standard library.

This is a validator for the Schema subset used here, not a full OpenAPI validator.
It does not test any running application. Run from any directory with Python 3.10+.
"""

from __future__ import annotations

import json
import re
import sys
import uuid
from datetime import datetime
from pathlib import Path

from generate_contract_docs import generated_documents


ROOT = Path(__file__).resolve().parents[1]
CONTRACTS = ROOT / "docs" / "contracts"
CACHE: dict[Path, object] = {}
ISSUES: list[str] = []


def read_json(path: Path):
    path = path.resolve()
    if path not in CACHE:
        CACHE[path] = json.loads(path.read_text(encoding="utf-8"))
    return CACHE[path]


def resolve(ref: str, base: Path):
    name, _, fragment = ref.partition("#")
    if "://" in name:
        raise ValueError(f"network reference not allowed: {ref}")
    path = (base.parent / name).resolve() if name else base.resolve()
    if not path.is_relative_to(CONTRACTS):
        raise ValueError(f"reference outside contracts: {ref}")
    node = read_json(path)
    for part in fragment.lstrip("/").split("/") if fragment else []:
        part = part.replace("~1", "/").replace("~0", "~")
        node = node[int(part)] if isinstance(node, list) else node[part]
    return node, path


def check(instance, schema, base: Path, where="$") -> list[str]:
    if schema is True:
        return []
    if schema is False:
        return [f"{where}: false schema"]
    errors: list[str] = []
    if "$ref" in schema:
        target, target_base = resolve(schema["$ref"], base)
        errors.extend(check(instance, target, target_base, where))
    if "const" in schema and instance != schema["const"]:
        errors.append(f"{where}: const mismatch")
    if "enum" in schema and instance not in schema["enum"]:
        errors.append(f"{where}: enum mismatch")
    kinds = {
        "null": instance is None,
        "boolean": isinstance(instance, bool),
        "integer": isinstance(instance, int) and not isinstance(instance, bool),
        "number": isinstance(instance, (int, float)) and not isinstance(instance, bool),
        "string": isinstance(instance, str),
        "array": isinstance(instance, list),
        "object": isinstance(instance, dict),
    }
    expected = schema.get("type")
    if expected and not kinds.get(expected, False):
        return errors + [f"{where}: expected {expected}"]
    for key, minimum, maximum in [
        ("numeric", "minimum", "maximum"),
        ("string", "minLength", "maxLength"),
        ("array", "minItems", "maxItems"),
    ]:
        applies = (key == "numeric" and kinds["number"]) or kinds.get(key, False)
        if not applies:
            continue
        value = instance if key == "numeric" else len(instance)
        if minimum in schema and value < schema[minimum]:
            errors.append(f"{where}: below {minimum}")
        if maximum in schema and value > schema[maximum]:
            errors.append(f"{where}: above {maximum}")
    if isinstance(instance, str):
        if "pattern" in schema and not re.search(schema["pattern"], instance):
            errors.append(f"{where}: pattern mismatch")
        try:
            if schema.get("format") == "uuid":
                uuid.UUID(instance)
            if schema.get("format") == "date-time":
                parsed = datetime.fromisoformat(instance.replace("Z", "+00:00"))
                if parsed.tzinfo is None:
                    raise ValueError("timezone missing")
        except ValueError:
            errors.append(f"{where}: invalid format")
    if isinstance(instance, list):
        if schema.get("uniqueItems"):
            keys = [json.dumps(x, sort_keys=True, ensure_ascii=False) for x in instance]
            if len(keys) != len(set(keys)):
                errors.append(f"{where}: duplicate items")
        for i, value in enumerate(instance):
            if "items" in schema:
                errors.extend(check(value, schema["items"], base, f"{where}[{i}]"))
    if isinstance(instance, dict):
        properties = schema.get("properties", {})
        for key in schema.get("required", []):
            if key not in instance:
                errors.append(f"{where}: missing {key}")
        if schema.get("additionalProperties") is False:
            for key in set(instance) - set(properties):
                errors.append(f"{where}: unknown {key}")
        for key in set(instance) & set(properties):
            errors.extend(check(instance[key], properties[key], base, f"{where}.{key}"))
    if "anyOf" in schema and not any(not check(instance, x, base, where) for x in schema["anyOf"]):
        errors.append(f"{where}: no anyOf branch")
    if "oneOf" in schema:
        matches = sum(not check(instance, x, base, where) for x in schema["oneOf"])
        if matches != 1:
            errors.append(f"{where}: oneOf matched {matches} branches")
    for branch in schema.get("allOf", []):
        errors.extend(check(instance, branch, base, where))
    if "if" in schema:
        branch = "then" if not check(instance, schema["if"], base, where) else "else"
        if branch in schema:
            errors.extend(check(instance, schema[branch], base, where))
    return errors


def check_supported_schema(schema, where: str):
    if isinstance(schema, bool):
        return
    supported = {"$schema", "$defs", "$ref", "title", "description", "type", "const", "enum", "examples", "writeOnly",
                 "required", "additionalProperties", "minimum", "maximum", "minLength", "maxLength", "minItems",
                 "maxItems", "uniqueItems", "pattern", "format", "properties", "items", "oneOf", "anyOf", "allOf",
                 "if", "then", "else"}
    for key in set(schema) - supported:
        ISSUES.append(f"unsupported Schema keyword: {where}:{key}; use full validator or extend explicitly")
    if "type" in schema and not isinstance(schema["type"], str):
        ISSUES.append(f"unsupported union type spelling: {where}; use anyOf")
    if schema.get("format") not in (None, "uuid", "date-time"):
        ISSUES.append(f"unsupported format: {where}")
    if isinstance(schema.get("additionalProperties"), dict):
        ISSUES.append(f"unsupported additionalProperties schema: {where}")
    if "properties" in schema:
        if not set(schema.get("required", [])) <= set(schema["properties"]):
            ISSUES.append(f"required property undefined: {where}")
        for key, value in schema["properties"].items():
            check_supported_schema(value, where + "." + key)
    for key, value in schema.get("$defs", {}).items():
        check_supported_schema(value, where + "." + key)
    for key in ("items", "if", "then", "else"):
        if key in schema:
            check_supported_schema(schema[key], where + "." + key)
    for key in ("oneOf", "anyOf", "allOf"):
        for i, value in enumerate(schema.get(key, [])):
            check_supported_schema(value, where + f".{key}[{i}]")


def semantic(instance) -> list[str]:
    errors: list[str] = []
    if isinstance(instance, list):
        for value in instance:
            errors.extend(semantic(value))
        return errors
    if not isinstance(instance, dict):
        return errors
    if {"tableCapacity", "seats", "selfSeat", "phase"} <= instance.keys():
        seats, capacity = instance["seats"], instance["tableCapacity"]
        if len(seats) != capacity:
            errors.append("snapshot capacity/length mismatch")
        self_seat = instance["selfSeat"]
        if not 0 <= self_seat < len(seats) or seats[self_seat] is None:
            errors.append("self seat missing or out of range")
        for key in ("hostSeat", "buttonSeat", "smallBlindSeat", "bigBlindSeat", "actorSeat"):
            value = instance[key]
            if value is not None and (not 0 <= value < len(seats) or seats[value] is None):
                errors.append(f"invalid position seat: {key}")
        for key in ("surrenderSeats", "leaveAfterHandSeats", "botThinkingSeats"):
            if any(not 0 <= value < len(seats) or seats[value] is None for value in instance[key]):
                errors.append(f"invalid seat list: {key}")
        for i, seat in enumerate(seats):
            if seat and seat["seat"] != i:
                errors.append("snapshot seat/index mismatch")
            if seat and instance["phase"] == "IN_HAND" and i != instance["selfSeat"] and seat["holeCards"] is not None:
                errors.append("opponent hidden cards exposed")
        if instance["phase"] == "IN_HAND":
            total = sum(s["stack"] for s in seats if s) + instance["potTotal"] + instance["cashOutTotal"]
            if total != instance["matchInitialTotal"]:
                errors.append("snapshot chips not conserved")
            visible_cards = list(instance["board"])
            for seat in seats:
                if seat and seat["holeCards"]:
                    visible_cards.extend(seat["holeCards"])
            if len(visible_cards) != len(set(visible_cards)):
                errors.append("duplicate visible cards")
        if instance["actorSeat"] != instance["selfSeat"] and instance["legalActions"]["types"]:
            errors.append("non-actor has legal actions")
        actions = instance.get("actions", [])
        start = instance.get("actionLogStartSeq", 1)
        if [a["seq"] for a in actions] != list(range(start, start + len(actions))):
            errors.append("action log sequence mismatch")
        if len({a["turnId"] for a in actions}) != len(actions):
            errors.append("action log duplicate turn")
        if instance.get("actionLogTruncated", False) != (start > 1) or (not actions and start != 1):
            errors.append("action log truncation mismatch")
        if any(a["seat"] >= capacity or seats[a["seat"]] is None for a in actions):
            errors.append("action log seat invalid")
        if (instance["phase"] == "PERSISTENCE_PENDING") != (instance.get("pendingPersistence") is not None):
            errors.append("pending persistence phase mismatch")
        if instance["phase"] == "PERSISTENCE_PENDING":
            if any(instance[k] is not None for k in ("actorSeat", "turnId", "actionDeadlineAt", "nextHandAt", "reconnectDeadlineAt")) or instance["legalActions"]["types"]:
                errors.append("pending persistence still allows play")
    if {"operationId", "kind", "targetMatchId", "targetHandId"} <= instance.keys():
        kind, match_id, hand_id = instance["kind"], instance["targetMatchId"], instance["targetHandId"]
        if ((kind == "START_MATCH" and (match_id is not None or hand_id is not None)) or
            (kind in ("START_HAND", "END_MATCH") and (match_id is None or hand_id is not None)) or
            (kind == "SETTLE_HAND" and (match_id is None or hand_id is None))):
            errors.append("pending persistence target mismatch")
    if {"summary", "actions", "botDecisions"} <= instance.keys():
        decisions = instance["botDecisions"]
        keys = [(d["turnId"], d["seat"]) for d in decisions]
        if len(keys) != len(set(keys)):
            errors.append("duplicate bot decision")
        for decision in decisions:
            matched = [a for a in instance["actions"] if a["turnId"] == decision["turnId"] and a["seat"] == decision["seat"] and a["source"] == "BOT" and a["actionType"] == decision["chosenAction"]]
            if len(matched) != 1:
                errors.append("bot decision/action association mismatch")
    if {"seq", "source", "actionType", "chipsPaid", "turnId"} <= instance.keys():
        if instance["source"] in ("TIMEOUT", "SURRENDER_AUTO") and (instance["actionType"] not in ("CHECK", "FOLD") or instance["chipsPaid"] != 0 or instance["raiseTo"] is not None):
            errors.append("automatic action must check or fold without paying")
    if {"pots", "seatResults", "revealedHoles", "handId"} <= instance.keys():
        rewards: dict[int, int] = {}
        for pot in instance["pots"]:
            if sum(a["amount"] for a in pot["awards"]) != pot["amount"]:
                errors.append("pot awards not conserved")
            if not set(pot["winnerSeats"]) <= set(pot["eligibleSeats"]):
                errors.append("pot winner not eligible")
            if {a["seat"] for a in pot["awards"]} != set(pot["winnerSeats"]):
                errors.append("pot awards/winners mismatch")
            for award in pot["awards"]:
                rewards[award["seat"]] = rewards.get(award["seat"], 0) + award["amount"]
        rows = instance["seatResults"]
        if len({row["seat"] for row in rows}) != len(rows):
            errors.append("duplicate result seat")
        for row in rows:
            if row["endStack"] != row["startStack"] - row["grossContribution"] + row["returned"] + row["awarded"]:
                errors.append("seat ledger mismatch")
            if row["netChange"] != row["endStack"] - row["startStack"]:
                errors.append("seat netChange mismatch")
            if row["awarded"] != rewards.get(row["seat"], 0):
                errors.append("seat awards mismatch")
        if sum(r["grossContribution"] - r["returned"] for r in rows) != sum(p["amount"] for p in instance["pots"]):
            errors.append("result contribution/pot mismatch")
        if sum(r["startStack"] for r in rows) != sum(r["endStack"] for r in rows):
            errors.append("result total not conserved")
    if instance.get("type") == "ROOM_SNAPSHOT" and "data" in instance:
        for key in ("roomId", "stateVersion"):
            if instance[key] != instance["data"][key]:
                errors.append("event/snapshot envelope mismatch")
    for value in instance.values():
        errors.extend(semantic(value))
    return errors


def walk_refs(node, base: Path):
    if isinstance(node, dict):
        if "$ref" in node:
            resolve(node["$ref"], base)
        for value in node.values():
            walk_refs(value, base)
    elif isinstance(node, list):
        for value in node:
            walk_refs(value, base)


def operation_metadata_errors(operation) -> list[str]:
    """Project OAS metadata/input policy; this is not full OAS validation."""
    errors = []
    tags = operation.get("tags", [])
    if not isinstance(tags, list) or any(not isinstance(tag, str) or not tag.strip() for tag in tags):
        errors.append("tags must be an array of nonempty strings")
    parameters = operation.get("parameters", [])
    if ("requestBody" in operation or any("schema" in p for p in parameters)) and "400" not in operation.get("responses", {}):
        errors.append("schema-constrained input missing 400 response")
    if operation.get("operationId") == "cancelMatchmaking" and not any(
        p.get("in") == "header" and p.get("name") == "X-Request-ID" and p.get("required") is True
        and p.get("schema", {}).get("$ref", "").endswith("/$defs/Uuid") for p in parameters
    ):
        errors.append("cancelMatchmaking missing required X-Request-ID UUID header")
    return errors


def delivery_map_errors(mapping, catalog) -> list[str]:
    """Ensure every planned UI/feature is tied to the actual contract catalog."""
    errors = []
    pages = mapping["pages"]
    page_ids = [p["id"] for p in pages]
    if len(set(page_ids)) != len(page_ids):
        errors.append("duplicate frontend page id")
    routes = [p["route"] for p in pages if p["route"] is not None]
    for route in set(routes):
        if routes.count(route) > 1:
            errors.append("duplicate frontend route: " + route)
    for section in ("http", "clientCommands", "serverEvents"):
        known = {row["id"] for row in catalog[section]}
        covered = set()
        for page in pages:
            covered.update(page[section])
            errors.extend(f"frontend page references unknown interface: {page['id']}:{ref}" for ref in page[section] if ref not in known)
        errors.extend("frontend interface coverage missing: " + ref for ref in sorted(known - covered))
    requirements = set(catalog["requirements"])
    feature_ids = [f["id"] for f in mapping["features"]]
    expected = {ref for ref in requirements if ref.startswith("F")}
    if set(feature_ids) != expected or len(set(feature_ids)) != len(feature_ids):
        errors.append("frontend feature coverage mismatch")
    for page in pages:
        if not set(page["requirements"]) <= requirements or not page["tests"] or not page["states"]:
            errors.append("frontend page trace incomplete: " + page["id"])
    for feature in mapping["features"]:
        if not feature.get("completion", "").strip():
            errors.append("feature completion criteria missing: " + feature["id"])
        if not feature["tests"] or not feature["backendModules"] or not feature["frontendModules"] or not feature["pages"] or not set(feature["pages"]) <= set(page_ids):
            errors.append("feature trace incomplete: " + feature["id"])
        for page_id in feature["pages"]:
            page = next((p for p in pages if p["id"] == page_id), None)
            if page and feature["id"] not in page["requirements"]:
                errors.append(f"feature/page mapping mismatch: {feature['id']}:{page_id}")
    return errors


def validate() -> dict:
    CACHE.clear()
    ISSUES.clear()
    catalog = read_json(CONTRACTS / "traceability.json")
    api = read_json(CONTRACTS / "openapi.json")
    ws = read_json(CONTRACTS / "websocket.schema.json")
    models = read_json(CONTRACTS / "models.schema.json")["$defs"]
    examples = read_json(CONTRACTS / "examples.json")["fixtures"]
    delivery = read_json(CONTRACTS / "frontend-map.json")
    ISSUES.extend(delivery_map_errors(delivery, catalog))
    check_supported_schema(read_json(CONTRACTS / "models.schema.json"), "models")
    check_supported_schema(ws, "websocket")
    matrix = (ROOT / "docs/07-接口追踪矩阵.md").read_text(encoding="utf-8")
    for generated_path, expected in generated_documents().items():
        if generated_path.read_text(encoding="utf-8") != expected:
            ISSUES.append(f"generated document drift: {generated_path.name}")
    for path in CONTRACTS.glob("*.json"):
        walk_refs(read_json(path), path)
    operations = {(p, m): o for p, methods in api["paths"].items() for m, o in methods.items()}
    planned = {(o["path"], o["method"]): o for o in catalog["http"]}
    if operations.keys() != planned.keys():
        ISSUES.append("OpenAPI/catalog operations differ")
    operation_ids = [o["operationId"] for o in operations.values()]
    if len(operation_ids) != len(set(operation_ids)):
        ISSUES.append("operationId duplicated")
    fixture_ids = [f["id"] for f in examples]
    if len(fixture_ids) != len(set(fixture_ids)):
        ISSUES.append("fixture id duplicated")
    fixture_map = {f["id"]: f for f in examples}
    for key, row in planned.items():
        operation = operations[key]
        ISSUES.extend(f"OpenAPI metadata {row['id']}: {error}" for error in operation_metadata_errors(operation))
        if operation.get("tags") != [row["group"]]:
            ISSUES.append(f"OpenAPI/catalog tag mismatch: {row['id']}")
        if operation["operationId"] != row["operationId"] or operation["x-trace-id"] != row["id"]:
            ISSUES.append(f"operation mapping mismatch: {row['id']}")
        success = operation["responses"][str(row["successStatus"])]["content"]["application/json"]
        if not success["schema"]["$ref"].endswith("/" + row["envelopeModel"]):
            ISSUES.append(f"response model mismatch: {row['id']}")
        if row["requestModel"]:
            request = operation["requestBody"]["content"]["application/json"]
            if not request["schema"]["$ref"].endswith("/" + row["requestModel"]):
                ISSUES.append(f"request model mismatch: {row['id']}")
        for match in re.finditer(r"\{([^}]+)\}", row["path"]):
            if not any(p["in"] == "path" and p["name"] == match[1] and p["required"] for p in operation["parameters"]):
                ISSUES.append(f"missing required path parameter: {row['id']}")
        for status, response in operation["responses"].items():
            content = response["content"]["application/json"]
            schema, base = resolve(content["schema"]["$ref"], CONTRACTS / "openapi.json")
            if check(content["example"], schema, base):
                ISSUES.append(f"OpenAPI example invalid: {row['id']}:{status}")
            if int(status) != row["successStatus"] and content["example"]["code"] not in row["errors"]:
                ISSUES.append(f"undocumented error example: {row['id']}:{status}")
        referenced = [row["examples"].get("request"), row["examples"]["response"], *row["examples"]["errors"]]
        if any(e not in fixture_map for e in referenced if e):
            ISSUES.append(f"missing HTTP fixture: {row['id']}")
    for section in ("http", "clientCommands", "serverEvents"):
        for row in catalog[section]:
            if f"### {row['id']} " not in matrix:
                ISSUES.append(f"matrix row missing: {row['id']}")
            if not row.get("testAssertions") or not row.get("tests"):
                ISSUES.append(f"test mapping missing: {row['id']}")
            if section != "http":
                if row["schema"] not in ws["$defs"] or row["example"] not in fixture_map:
                    ISSUES.append(f"WS mapping missing: {row['id']}")
    seen_requirements = {r for section in ("http", "clientCommands", "serverEvents") for row in catalog[section] for r in row["requirements"]}
    if seen_requirements != set(catalog["requirements"]):
        ISSUES.append("requirement coverage mismatch")
    for fixture in examples:
        schema, base = resolve(fixture["schemaRef"], CONTRACTS / "examples.json")
        errors = check(fixture["instance"], schema, base)
        if not errors:
            errors.extend(semantic(fixture["instance"]))
        if (not errors) != fixture["valid"]:
            ISSUES.append(f"fixture expectation mismatch: {fixture['id']}: {errors[:3]}")
    dictionary = (CONTRACTS / "字段字典.md").read_text(encoding="utf-8")
    if set(re.findall(r"^## (\w+)$", dictionary, re.M)) != set(models):
        ISSUES.append("field dictionary model set mismatch")
    for path in [ROOT / "README.md", ROOT / "AGENTS.md", *ROOT.glob("docs/**/*.md")]:
        text = path.read_text(encoding="utf-8")
        if text.count("```") % 2:
            ISSUES.append(f"unclosed fence: {path.name}")
        if "\ufffd" in text:
            ISSUES.append(f"replacement character: {path.name}")
        for target in re.findall(r"\[[^\]]*\]\(([^)]+)\)", text):
            if target.startswith(("http://", "https://", "#")):
                continue
            if not (path.parent / target.split("#")[0]).resolve().exists():
                ISSUES.append(f"broken link: {path.name}: {target}")
    return {"http_operations": len(planned), "client_commands": len(catalog["clientCommands"]),
            "server_events": len(catalog["serverEvents"]), "shared_models": len(models),
            "frontend_pages": sum(p["route"] is not None for p in delivery["pages"]),
            "frontend_features": len(delivery["features"]),
            "fixtures": len(examples), "negative_fixtures": sum(not f["valid"] for f in examples),
            "issues": list(ISSUES), "scope": "documentation subset validation; no running application tested"}


if __name__ == "__main__":
    try:
        report = validate()
        print(json.dumps(report, ensure_ascii=False, indent=2))
        sys.exit(1 if ISSUES else 0)
    except (ValueError, KeyError, OSError, TypeError) as exc:
        print(f"document validation failed: {exc}", file=sys.stderr)
        sys.exit(1)
