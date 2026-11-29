"""The page map must expose missing/unknown contract connections."""
import copy
import unittest
import validate_docs as v


class DeliveryMapTests(unittest.TestCase):
    def setUp(self):
        self.catalog = {"requirements": ["F01"], "http": [{"id": "H01"}],
                        "clientCommands": [{"id": "W01"}], "serverEvents": [{"id": "E01"}]}
        self.mapping = {"implementationStatus": "PLANNED", "pages": [{
            "id": "P01", "route": "/login", "component": "LoginPage",
            "requirements": ["F01"], "http": ["H01"], "clientCommands": ["W01"],
            "serverEvents": ["E01"], "states": ["LOADING", "READY", "ERROR"],
            "tests": ["UI01"], "frontendFile": "frontend/src/views/LoginPage.vue"}],
            "features": [{"id": "F01", "pages": ["P01"], "tests": ["UI01"],
                          "backendModules": ["auth"], "frontendModules": ["authStore"],
                          "completion": "Registration, login and logout work with real session validation."}]}

    def errors(self, mapping):
        return v.delivery_map_errors(mapping, self.catalog)

    def test_unknown_interface_is_not_silently_accepted(self):
        self.assertEqual([], self.errors(self.mapping))
        self.mapping["pages"][0]["http"].append("H99")
        self.assertIn("frontend page references unknown interface: P01:H99", self.errors(self.mapping))

    def test_interface_without_any_page_is_reported(self):
        self.mapping["pages"][0]["http"] = []
        self.assertIn("frontend interface coverage missing: H01", self.errors(self.mapping))

    def test_required_feature_without_completion_criteria_is_reported(self):
        self.mapping["features"][0]["completion"] = ""
        self.assertIn("feature completion criteria missing: F01", self.errors(self.mapping))

    def test_duplicate_route_is_reported(self):
        page = copy.deepcopy(self.mapping["pages"][0]); page["id"] = "P02"
        self.mapping["pages"].append(page)
        self.assertIn("duplicate frontend route: /login", self.errors(self.mapping))
