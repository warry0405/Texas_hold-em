package com.course.holdem.room;

import com.course.holdem.game.engine.GameEngine;
import java.util.LinkedHashMap;
import java.util.Map;

/** Contract-shaped hand result shared by the live snapshot and persisted history. */
public final class HandResultView {
    private HandResultView() { }

    public static Map<String, Object> of(String handId, GameEngine.State state) {
        GameEngine.Result result = state.result();
        return map("handId", handId, "handNo", state.handNo(), "endReason", result.endReason(),
                "board", result.board(), "revealedHoles", result.revealedHoles().stream()
                        .map(value -> map("seat", value.seat(), "cards", value.cards())).toList(),
                "pots", result.pots().stream().map(value -> map("potIndex", value.potIndex(),
                        "capContribution", value.capContribution(), "amount", value.amount(),
                        "eligibleSeats", value.eligibleSeats(), "winnerSeats", value.winnerSeats(),
                        "awards", value.awards().stream()
                                .map(award -> map("seat", award.seat(), "amount", award.amount()))
                                .toList())).toList(),
                "seatResults", result.seatResults().stream().map(value -> map("seat", value.seat(),
                        "startStack", value.startStack(), "grossContribution", value.grossContribution(),
                        "returned", value.returned(), "awarded", value.awarded(),
                        "netChange", value.netChange(), "endStack", value.endStack(),
                        "handCategory", value.handCategory(), "bestFive", value.bestFive())).toList());
    }

    public static Map<String, Object> map(Object... pairs) {
        var result = new LinkedHashMap<String, Object>();
        for (int i = 0; i < pairs.length; i += 2) {
            result.put((String) pairs[i], pairs[i + 1]);
        }
        return result;
    }
}
