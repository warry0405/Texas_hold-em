package com.course.holdem.experiment;

import com.course.holdem.bot.BasicMcPolicy;
import com.course.holdem.game.engine.GameEngine;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.SplittableRandom;

/**
 * Offline paired-deal experiment: BASIC_MC_V1 against the passive baseline
 * ("check when possible, otherwise call") with different sample budgets.
 *
 * <p>Each deal is played twice with the same shuffle seed and swapped seats, so card luck is
 * controlled. The experiment never touches the network, database or production deck.
 */
public final class BotExperiment {
    private record Config(int samples, long budgetNanos) { }

    private record HandOutcome(long net, long decisions, long nanos, long maxNanos,
                               long samples, long fallbacks) { }

    private record Stats(int samples, long hands, long net, long wins, long losses, long ties,
                         long decisions, double avgMs, double p95Ms, double maxMs,
                         double avgSamples, long fallbacks) { }

    private BotExperiment() { }

    public static void main(String[] args) throws IOException {
        int deals = args.length > 0 ? Integer.parseInt(args[0]) : 500;
        List<Config> configs = List.of(
                new Config(100, 1_000_000_000L),
                new Config(300, 1_000_000_000L),
                new Config(1000, 5_000_000_000L));
        List<Stats> all = new ArrayList<>();
        for (Config config : configs) {
            long started = System.currentTimeMillis();
            Stats stats = run(deals, config.samples(), config.budgetNanos());
            all.add(stats);
            System.out.printf("samples=%d hands=%d net=%d wins=%d losses=%d ties=%d avg=%.2fms p95=%.2fms fallback=%d (%dms)%n",
                    stats.samples(), stats.hands(), stats.net(), stats.wins(), stats.losses(), stats.ties(),
                    stats.avgMs(), stats.p95Ms(), stats.fallbacks(),
                    System.currentTimeMillis() - started);
        }
        Path dir = Path.of("output", "experiment");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("bot-experiment.json"), json(deals, all), StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("bot-experiment.txt"), text(deals, all), StandardCharsets.UTF_8);
    }

    private static Stats run(int deals, int samples, long budgetNanos) {
        long net = 0, wins = 0, losses = 0, ties = 0, decisions = 0, nanos = 0, samplesSum = 0, fallbacks = 0;
        List<Long> times = new ArrayList<>();
        for (int deal = 0; deal < deals; deal++) {
            int seed = 10_000 + deal;
            for (boolean mcFirst : new boolean[] { true, false }) {
                HandOutcome outcome = play(seed, mcFirst, samples, budgetNanos);
                net += outcome.net();
                if (outcome.net() > 0) wins++;
                else if (outcome.net() < 0) losses++;
                else ties++;
                decisions += outcome.decisions();
                nanos += outcome.nanos();
                samplesSum += outcome.samples();
                fallbacks += outcome.fallbacks();
                if (outcome.decisions() > 0) {
                    times.add(outcome.nanos() / outcome.decisions());
                }
            }
        }
        times.sort(Long::compare);
        long p95 = times.isEmpty() ? 0 : times.get((int) Math.min(times.size() - 1, times.size() * 0.95));
        return new Stats(samples, (long) deals * 2, net, wins, losses, ties, decisions,
                decisions == 0 ? 0 : (nanos / 1_000_000.0) / decisions,
                p95 / 1_000_000.0,
                times.isEmpty() ? 0 : times.get(times.size() - 1) / 1_000_000.0,
                decisions == 0 ? 0 : (double) samplesSum / decisions,
                fallbacks);
    }

    private static HandOutcome play(int seed, boolean mcSeat0, int samples, long budgetNanos) {
        List<GameEngine.PlayerSpec> specs = List.of(
                new GameEngine.PlayerSpec(0, "MC", true),
                new GameEngine.PlayerSpec(1, "PASSIVE", true));
        GameEngine engine = new GameEngine(specs, new Random(seed));
        engine.startMatch(0);
        int mcSeat = mcSeat0 ? 0 : 1;
        BasicMcPolicy policy = new BasicMcPolicy();
        SplittableRandom random = new SplittableRandom(seed * 31L + (mcSeat0 ? 1 : 2));
        long decisions = 0, nanos = 0, maxNanos = 0, samplesSum = 0, fallbacks = 0;
        int guard = 0;
        while (engine.state().phase().equals("IN_HAND") && guard++ < 200) {
            int seat = engine.state().actorSeat();
            var observation = engine.observation(seat);
            String action;
            Long raiseTo = null;
            if (seat == mcSeat) {
                long started = System.nanoTime();
                var decision = policy.decide(observation, random, samples, budgetNanos);
                long elapsed = System.nanoTime() - started;
                decisions++;
                nanos += elapsed;
                maxNanos = Math.max(maxNanos, elapsed);
                samplesSum += decision.sampleCount();
                if (decision.fallbackReason() != null) {
                    fallbacks++;
                }
                action = decision.actionType();
                raiseTo = decision.raiseTo();
            } else {
                var types = observation.legalActions().types();
                action = types.contains("CHECK") ? "CHECK" : types.contains("CALL") ? "CALL" : "FOLD";
            }
            engine.act(seat, action, raiseTo, "BOT");
        }
        var result = engine.state().result();
        long net = result.seatResults().stream()
                .filter(row -> row.seat() == mcSeat)
                .findFirst().orElseThrow().netChange();
        return new HandOutcome(net, decisions, nanos, maxNanos, samplesSum, fallbacks);
    }

    private static String json(int deals, List<Stats> all) {
        StringBuilder json = new StringBuilder();
        json.append("{\n  \"dealsPerConfig\": ").append(deals).append(",\n  \"configs\": [\n");
        for (int index = 0; index < all.size(); index++) {
            Stats stats = all.get(index);
            json.append("    {")
                    .append("\"samples\": ").append(stats.samples())
                    .append(", \"hands\": ").append(stats.hands())
                    .append(", \"mcNetChips\": ").append(stats.net())
                    .append(", \"wins\": ").append(stats.wins())
                    .append(", \"losses\": ").append(stats.losses())
                    .append(", \"ties\": ").append(stats.ties())
                    .append(", \"decisions\": ").append(stats.decisions())
                    .append(", \"avgDecisionMs\": ").append(String.format("%.3f", stats.avgMs()))
                    .append(", \"p95DecisionMs\": ").append(String.format("%.3f", stats.p95Ms()))
                    .append(", \"maxDecisionMs\": ").append(String.format("%.3f", stats.maxMs()))
                    .append(", \"avgSamples\": ").append(String.format("%.1f", stats.avgSamples()))
                    .append(", \"fallbacks\": ").append(stats.fallbacks())
                    .append("}");
            if (index < all.size() - 1) json.append(",");
            json.append("\n");
        }
        json.append("  ]\n}\n");
        return json.toString();
    }

    private static String text(int deals, List<Stats> all) {
        StringBuilder text = new StringBuilder();
        text.append("deals per config: ").append(deals).append(" (each deal played twice, seats swapped)\n");
        text.append("samples\thands\tnet\twins\tlosses\tties\tavgMs\tp95Ms\tmaxMs\tavgSamples\tfallbacks\n");
        for (Stats stats : all) {
            text.append(stats.samples()).append('\t')
                    .append(stats.hands()).append('\t')
                    .append(stats.net()).append('\t')
                    .append(stats.wins()).append('\t')
                    .append(stats.losses()).append('\t')
                    .append(stats.ties()).append('\t')
                    .append(String.format("%.2f", stats.avgMs())).append('\t')
                    .append(String.format("%.2f", stats.p95Ms())).append('\t')
                    .append(String.format("%.2f", stats.maxMs())).append('\t')
                    .append(String.format("%.1f", stats.avgSamples())).append('\t')
                    .append(stats.fallbacks()).append('\n');
        }
        return text.toString();
    }
}
