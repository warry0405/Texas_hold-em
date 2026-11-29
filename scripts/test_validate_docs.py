"""Regression checks for documentation validation, not game/runtime tests."""
import copy
import unittest

import validate_docs as v


class ContractRegressionTests(unittest.TestCase):
    def setUp(self):
        v.CACHE.clear()
        fixtures = v.read_json(v.CONTRACTS / "examples.json")["fixtures"]
        self.examples = {f["id"]: f["instance"] for f in fixtures}
        self.ws = v.read_json(v.CONTRACTS / "websocket.schema.json")

    def ws_errors(self, instance):
        return v.check(instance, self.ws["$defs"]["ServerMessage"], v.CONTRACTS / "websocket.schema.json")

    def test_null_openapi_tag_is_detected(self):
        # A metadata validator that ignores null/string scalar tags must fail.
        validate = v.operation_metadata_errors
        for tags in ([None], "auth", [1], [""]):
            with self.subTest(tags=tags):
                self.assertTrue(validate({"tags": tags}))
        self.assertEqual([], validate({"tags": ["auth"]}))

    def test_schema_constrained_http_input_requires_a_400_response(self):
        operation = {"tags": ["auth"], "requestBody": {"content": {}}, "responses": {"200": {}}}
        self.assertIn("schema-constrained input missing 400 response", v.operation_metadata_errors(operation))

    def test_cancel_matchmaking_requires_a_correlatable_idempotency_header(self):
        operation = {"operationId": "cancelMatchmaking", "responses": {"200": {}, "400": {}}, "parameters": []}
        self.assertIn("cancelMatchmaking missing required X-Request-ID UUID header", v.operation_metadata_errors(operation))

    def test_absent_or_forbidden_room_can_reject_without_disclosing_version(self):
        ack = copy.deepcopy(self.examples["E02_event"])
        ack["stateVersion"] = None
        for code in ("ROOM_NOT_FOUND", "FORBIDDEN"):
            ack["data"].update(status="REJECTED", code=code, acceptedVersion=None)
            self.assertEqual([], self.ws_errors(ack))

    def test_accepted_ack_requires_real_version(self):
        ack = copy.deepcopy(self.examples["E02_event"])
        ack["stateVersion"] = None
        self.assertTrue(self.ws_errors(ack))

    def test_action_log_gap_is_detected(self):
        snapshot = copy.deepcopy(self.examples["H10_response"]["data"])
        action = {"seq": 1, "turnId": "b0000000-0000-4000-8000-000000000001", "seat": 0,
                  "street": "PREFLOP", "actionType": "CALL", "raiseTo": None,
                  "chipsPaid": 10, "source": "HUMAN", "createdAt": snapshot["serverTime"]}
        snapshot.update(actions=[action, dict(action, seq=3)], actionLogStartSeq=1, actionLogTruncated=False)
        self.assertIn("action log sequence mismatch", v.semantic(snapshot))

    def test_pending_phase_requires_an_operation(self):
        snapshot = copy.deepcopy(self.examples["H10_response"]["data"])
        snapshot.update(phase="PERSISTENCE_PENDING", pendingPersistence=None)
        self.assertIn("pending persistence phase mismatch", v.semantic(snapshot))

    def test_multi_bot_history_cannot_join_on_turn_alone(self):
        detail = copy.deepcopy(self.examples["negative_multi_bot_history_wrong_seat"])
        self.assertIn("bot decision/action association mismatch", v.semantic(detail))

    def test_timeout_cannot_call_or_pay_chips(self):
        action = copy.deepcopy(self.examples["positive_action_source_timeout"])
        action.update(actionType="CALL", chipsPaid=10)
        self.assertIn("automatic action must check or fold without paying", v.semantic(action))

    def test_live_action_log_cannot_reuse_turn_id(self):
        snapshot = copy.deepcopy(self.examples["positive_live_action_log"])
        snapshot["actions"].append(dict(snapshot["actions"][0], seq=2))
        self.assertIn("action log duplicate turn", v.semantic(snapshot))

    def test_retry_can_address_a_start_operation_without_hand_id(self):
        command = copy.deepcopy(self.examples["W06_command"])
        command.pop("handId", None)
        command["payload"] = {"operationId": "c0000000-0000-4000-8000-000000000001"}
        self.assertEqual([], v.check(command, self.ws["$defs"]["PERSISTENCE_RETRYCommand"],
                                     v.CONTRACTS / "websocket.schema.json"))

    def test_room_left_can_be_replayed_after_room_deletion(self):
        event = copy.deepcopy(self.examples["E02_event"])
        event.update(type="ROOM_LEFT", stateVersion=13,
                     data={"reason": "VOLUNTARY", "releasedSeat": 0})
        self.assertEqual([], self.ws_errors(event))

    def test_active_match_history_explicitly_exposes_null_end_reason(self):
        summary = copy.deepcopy(self.examples["H19_response"]["data"]["summary"])
        summary["endReason"] = None
        schema = v.read_json(v.CONTRACTS / "models.schema.json")["$defs"]["MatchSummary"]
        self.assertEqual([], v.check(summary, schema, v.CONTRACTS / "models.schema.json"))


if __name__ == "__main__":
    unittest.main()
