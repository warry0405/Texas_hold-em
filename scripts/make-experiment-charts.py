import json
import os

import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt

with open(os.path.join("output", "experiment", "bot-experiment.json"), encoding="utf-8") as handle:
    data = json.load(handle)

configs = data["configs"]
samples = [config["samples"] for config in configs]
net = [config["mcNetChips"] / 1000 for config in configs]
avg = [config["avgDecisionMs"] for config in configs]
p95 = [config["p95DecisionMs"] for config in configs]
wins = [config["wins"] for config in configs]
losses = [config["losses"] for config in configs]
ties = [config["ties"] for config in configs]

os.makedirs(os.path.join("output", "experiment"), exist_ok=True)

plt.figure(figsize=(6, 3.6))
plt.bar([str(value) for value in samples], net, color="#1f5343")
plt.xlabel("Monte-Carlo samples per decision")
plt.ylabel("MC net chips per 1000 hands")
plt.title("Pair-deal profit vs passive baseline")
plt.grid(axis="y", alpha=0.3)
plt.tight_layout()
plt.savefig(os.path.join("output", "experiment", "exp-net.png"), dpi=160)
plt.close()

plt.figure(figsize=(6, 3.6))
width = 0.35
positions = range(len(samples))
plt.bar([p - width / 2 for p in positions], avg, width, label="avg", color="#1f5343")
plt.bar([p + width / 2 for p in positions], p95, width, label="p95", color="#d4ba80")
plt.xticks(list(positions), [str(value) for value in samples])
plt.xlabel("Monte-Carlo samples per decision")
plt.ylabel("Decision time (ms)")
plt.title("Decision latency by sample budget")
plt.legend()
plt.grid(axis="y", alpha=0.3)
plt.tight_layout()
plt.savefig(os.path.join("output", "experiment", "exp-latency.png"), dpi=160)
plt.close()

plt.figure(figsize=(6, 3.6))
plt.bar([str(value) for value in samples], wins, color="#1f5343", label="wins")
plt.bar([str(value) for value in samples], losses, bottom=wins, color="#a3443a", label="losses")
plt.bar([str(value) for value in samples], ties, bottom=[w + l for w, l in zip(wins, losses)],
        color="#d4ba80", label="ties")
plt.xlabel("Monte-Carlo samples per decision")
plt.ylabel("Hands (1000 per config)")
plt.title("Outcome counts against passive baseline")
plt.legend()
plt.tight_layout()
plt.savefig(os.path.join("output", "experiment", "exp-outcomes.png"), dpi=160)
plt.close()

print("charts written")
