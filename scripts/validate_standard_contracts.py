"""Optional standards check with jsonschema>=4.18 (documentation tooling only).

Uses a vendored official OpenAPI structure schema, and Draft 2020-12 for
the shared/WS schemas and all fixtures. Does not exercise a running service.
"""
import copy
import hashlib
import importlib.metadata
import json
import sys
from pathlib import Path

import validate_docs as project


def validate():
    from jsonschema import Draft202012Validator, FormatChecker
    from referencing import Registry, Resource
    from referencing.jsonschema import DRAFT202012

    base = project.CONTRACTS
    schema_path = Path(__file__).parent / "vendor/openapi-3.1-2025-09-15.schema.json"
    schema = json.loads(schema_path.read_text(encoding="utf-8"))
    api = json.loads((base / "openapi.json").read_text(encoding="utf-8"))
    registry = Registry().with_resources([
        (path.as_uri(), Resource.from_contents(json.loads(path.read_text(encoding="utf-8"))))
        for path in (base / "models.schema.json", base / "websocket.schema.json")
    ] + [((base / "openapi.json").as_uri(), Resource.from_contents(api, default_specification=DRAFT202012))])
    issues = []
    for path in (base / "models.schema.json", base / "websocket.schema.json"):
        Draft202012Validator.check_schema(json.loads(path.read_text(encoding="utf-8")))
    # The official OAS schema intentionally leaves Schema Objects open;
    # validate all inline and component Schema Objects separately as 2020-12.
    def schema_objects(node):
        if isinstance(node, dict):
            for key, value in node.items():
                if key == "schema" and isinstance(value, (dict, bool)):
                    Draft202012Validator.check_schema(value)
                schema_objects(value)
        elif isinstance(node, list):
            for value in node:
                schema_objects(value)
    schema_objects(api)
    for value in api["components"]["schemas"].values():
        Draft202012Validator.check_schema(value)
    checker = FormatChecker()
    official = Draft202012Validator(schema, format_checker=checker)
    for error in official.iter_errors(api):
        issues.append(f"OpenAPI {list(error.absolute_path)}: {error.message}")
    demo_api = json.loads((base / "demo.openapi.json").read_text(encoding="utf-8"))
    demo_schema = json.loads((base / "demo.schema.json").read_text(encoding="utf-8"))
    Draft202012Validator.check_schema(demo_schema)
    schema_objects(demo_api)
    for value in demo_api.get("components", {}).get("schemas", {}).values():
        Draft202012Validator.check_schema(value)
    for error in official.iter_errors(demo_api):
        issues.append(f"Demo OpenAPI {list(error.absolute_path)}: {error.message}")
    invalid_api = copy.deepcopy(api)
    next(iter(next(iter(invalid_api["paths"].values())).values()))["tags"] = [None]
    detects_null_tag = bool(list(official.iter_errors(invalid_api)))
    if not detects_null_tag:
        issues.append("official OAS negative tag regression not detected")
    # Validate the examples actually embedded in OpenAPI, including external refs.
    for path, methods in api["paths"].items():
        for method, operation in methods.items():
            contents = [r["content"]["application/json"] for r in operation["responses"].values()]
            if "requestBody" in operation:
                contents.append(operation["requestBody"]["content"]["application/json"])
            for content in contents:
                if "example" not in content:
                    continue
                reference = content["schema"]["$ref"]
                uri = (base / "openapi.json").as_uri() + reference if reference.startswith("#") else (base / reference.split("#")[0]).as_uri() + "#" + reference.split("#")[1]
                validator = Draft202012Validator({"$ref": uri}, registry=registry, format_checker=checker)
                for error in validator.iter_errors(content["example"]):
                    issues.append(f"OpenAPI embedded example {method} {path}: {error.message}")
    fixtures = json.loads((base / "examples.json").read_text(encoding="utf-8"))["fixtures"]
    for fixture in fixtures:
        filename, _, fragment = fixture["schemaRef"].partition("#")
        reference = (base / filename).as_uri() + "#" + fragment
        validator = Draft202012Validator({"$ref": reference}, registry=registry, format_checker=checker)
        errors = [e.message for e in validator.iter_errors(fixture["instance"])]
        if not errors:
            errors = project.semantic(fixture["instance"])
        if (not errors) != fixture["valid"]:
            issues.append(f"fixture {fixture['id']}: {errors[:2]}")
    return {
        "official_openapi_structure_schema": schema["$id"],
        "official_schema_sha256": hashlib.sha256(schema_path.read_bytes()).hexdigest(),
        "jsonschema_version": importlib.metadata.version("jsonschema"),
        "referencing_version": importlib.metadata.version("referencing"),
        "fixtures": len(fixtures), "null_tag_negative_detected": detects_null_tag,
        "demo_http_operations": sum(len(methods) for methods in demo_api["paths"].values()),
        "issues": issues,
        "scope": "official OAS structure + Draft 2020-12 schemas/fixtures + project semantics; no application tested; not openapi-spec-validator",
    }


if __name__ == "__main__":
    try:
        result = validate()
        print(json.dumps(result, ensure_ascii=False, indent=2))
        sys.exit(bool(result["issues"]))
    except ImportError as error:
        print(f"standards validation unavailable: {error}; use a documentation Python environment with jsonschema>=4.18", file=sys.stderr)
        sys.exit(2)
