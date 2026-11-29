package com.course.holdem.history;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** On boot, unfinished matches cannot be resumed; mark them aborted instead of pretending they continue. */
@Component
@Profile("formal")
public class MatchRecovery {
    private final HistoryMapper mapper;

    public MatchRecovery(HistoryMapper mapper) {
        this.mapper = mapper;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void recover() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        int hands = mapper.abortActiveHands(now);
        int matches = mapper.abortActiveMatches(now);
        if (hands > 0 || matches > 0) {
            System.out.println("Recovered unfinished games: hands=" + hands + " matches=" + matches);
        }
    }
}
