package com.course.holdem.demo;

import com.course.holdem.game.engine.GameEngine;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.Future;
import com.course.holdem.bot.BasicMcPolicy;

final class DemoRoom {
    static final class Slot {
        final int seat; final DemoIdentity identity; boolean ready, connected;
        Slot(int seat, DemoIdentity identity) { this.seat=seat; this.identity=identity; ready=identity==null; connected=identity==null; }
        String nickname() { return identity==null ? "基础电脑" : identity.nickname; }
    }
    final String id=UUID.randomUUID().toString(), code,name,mode;
    final int capacity=2;
    final List<Slot> slots=new ArrayList<>(Collections.nCopies(capacity,null));
    Integer hostSeat; long version=1;
    GameEngine engine; String matchId,handId,turnId;
    Instant actionDeadline,nextHandAt,reconnectDeadline;
    Instant lastBusiness;
    int observedHand;
    final Set<Integer> surrenderSeats=new TreeSet<>(),leaveSeats=new TreeSet<>();
    final List<Map<String,Object>> actionViews=new ArrayList<>();
    final Map<Integer,DemoRoomService.Receipt> leaves=new HashMap<>();
    final Map<Integer,Long> cashOutStacks=new HashMap<>();
    String overrideReason; boolean aborted;
    BotTicket bot;
    DemoRoom(String code,String name,String mode,Instant now) {this.code=code;this.name=name;this.mode=mode;lastBusiness=now;}
    String phase() {
        if(aborted || overrideReason!=null) return "MATCH_RESULT";
        if(reconnectDeadline!=null) return "WAITING_RECONNECT";
        if(engine!=null) return engine.state().phase();
        return slots.stream().filter(Objects::nonNull).count()<2 ? "WAITING_PLAYERS" : "WAITING_READY";
    }
    int seatOf(DemoIdentity who) {for(var s:slots)if(s!=null&&s.identity==who)return s.seat;return -1;}
    static final class BotTicket {
        final String turnId; final Instant earliest,deadline;
        volatile BasicMcPolicy.Decision decision;
        Future<?> future;
        BotTicket(String turnId,Instant now){this.turnId=turnId;earliest=now.plusMillis(500);deadline=now.plusMillis(1500);}
    }
}
