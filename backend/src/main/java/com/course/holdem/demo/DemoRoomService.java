package com.course.holdem.demo;

import com.course.holdem.bot.BasicMcPolicy;
import com.course.holdem.game.engine.GameEngine;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.*;
import static com.course.holdem.demo.DemoJson.*;

@Service @Profile("demo")
final class DemoRoomService {
    private final ObjectMapper mapper; private final Clock clock;
    private final SecureRandom random=new SecureRandom();
    private final AtomicLong ids=new AtomicLong(100);
    private final Map<String,DemoRoom> rooms=new ConcurrentHashMap<>();
    private final Map<String,WebSocketSession> connections=new ConcurrentHashMap<>();
    private final Map<String,Receipt> receipts=new ConcurrentHashMap<>();
    private final Map<String,Rate> rates=new ConcurrentHashMap<>();
    private final ScheduledExecutorService scheduler=Executors.newSingleThreadScheduledExecutor(r->{var t=new Thread(r,"demo-room-timer");t.setDaemon(true);return t;});
    private final ThreadPoolExecutor bots=new ThreadPoolExecutor(2,2,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(16),r->{var t=new Thread(r,"demo-bot");t.setDaemon(true);return t;},new ThreadPoolExecutor.AbortPolicy());
    static final class Receipt {
        final JsonNode command; final String userId,roomId,requestId;
        final Map<String,Object> ack;
        volatile Map<String,Object> terminal; volatile Instant expires;
        Receipt(JsonNode c,DemoIdentity u,Map<String,Object> ack,Instant now){command=c.deepCopy();userId=u.userId;roomId=c.path("roomId").asText();requestId=c.path("requestId").asText();this.ack=ack;expires=now.plusSeconds(600);}
    }
    static final class Rate {long second;int count; synchronized boolean allow(long epoch){if(second!=epoch){second=epoch;count=0;}return ++count<=40;}}
    DemoRoomService(ObjectMapper mapper,Clock clock){this.mapper=mapper;this.clock=clock;scheduler.scheduleWithFixedDelay(this::tickSafely,250,250,TimeUnit.MILLISECONDS);}
    DemoIdentity newIdentity(String name){return new DemoIdentity(Long.toString(ids.incrementAndGet()),name);}
    synchronized Map<String,Object> create(DemoIdentity u,String name,String mode){
        free(u); if(rooms.size()>=64)throw fail(409,"ROOM_FULL","试玩房间已满，请稍后重试");
        String code;do{code=String.format(Locale.ROOT,"%06d",random.nextInt(1_000_000));}while(findCode(code)!=null);
        var r=new DemoRoom(code,name,mode,clock.instant());
        occupy(r,u);r.hostSeat=r.seatOf(u);
        if(mode.equals("HUMAN_VS_BOT"))for(int i=0;i<r.capacity;i++)if(r.slots.get(i)==null){r.slots.set(i,new DemoRoom.Slot(i,null));break;}
        rooms.put(r.id,r);return DemoView.joined(r);
    }
    synchronized Map<String,Object> join(DemoIdentity u,String code){
        free(u);var r=findCode(code);if(r==null)throw fail(404,"ROOM_NOT_FOUND","房间不存在");
        synchronized(r){
            if(rooms.get(r.id)!=r)throw fail(404,"ROOM_NOT_FOUND","房间已关闭");
            if(!r.mode.equals("HUMAN_VS_HUMAN"))throw fail(409,"ROOM_FULL","电脑桌不能加入其他玩家");
            if(r.slots.stream().noneMatch(Objects::isNull))throw fail(409,"ROOM_FULL","房间已满");
            if(!List.of("WAITING_PLAYERS","WAITING_READY","MATCH_RESULT").contains(r.phase()))throw fail(409,"MATCH_STARTED","本场已开始");
            reset(r);occupy(r,u);r.version++;broadcast(r);return DemoView.joined(r);
        }
    }
    private void free(DemoIdentity u){if(u.currentRoomId!=null)throw fail(409,"ALREADY_IN_ROOM","请先离开当前房间");}
    private DemoRoom findCode(String code){return rooms.values().stream().filter(r->r.code.equals(code)).findFirst().orElse(null);}
    private void occupy(DemoRoom r,DemoIdentity u){for(int i=0;i<r.capacity;i++)if(r.slots.get(i)==null){var s=new DemoRoom.Slot(i,u);s.connected=connections.containsKey(u.userId);r.slots.set(i,s);u.currentRoomId=r.id;return;}throw fail(409,"ROOM_FULL","房间已满");}
    Map<String,Object> snapshot(DemoIdentity u,String id){var r=room(id);synchronized(r){member(r,u);return DemoView.snapshot(r,u,clock.instant());}}
    private DemoRoom room(String id){var r=rooms.get(id);if(r==null)throw fail(404,"ROOM_NOT_FOUND","房间不存在");return r;}
    private int member(DemoRoom r,DemoIdentity u){int seat=r.seatOf(u);if(seat<0)throw fail(403,"FORBIDDEN","没有该房间的访问权限");return seat;}
    void connected(DemoIdentity u,WebSocketSession session){
        var previous=connections.put(u.userId,session);
        if(previous!=null&&!previous.getId().equals(session.getId()))close(previous,4001,"连接已在另一页面打开");
        send(session,event("CONNECTION_READY",null,null,null,map("userId",u.userId,"currentRoomId",u.currentRoomId)));
        var r=rooms.get(u.currentRoomId==null?"":u.currentRoomId);if(r!=null)synchronized(r){int seat=r.seatOf(u);if(seat>=0){r.slots.get(seat).connected=true;r.version++;resume(r);broadcast(r);}}
    }
    void disconnected(DemoIdentity u,WebSocketSession session){
        var current=connections.get(u.userId);if(current==null||!current.getId().equals(session.getId()))return;
        connections.remove(u.userId,current);rates.remove(session.getId());
        var r=rooms.get(u.currentRoomId==null?"":u.currentRoomId);if(r!=null)synchronized(r){int seat=r.seatOf(u);if(seat>=0){r.slots.get(seat).connected=false;r.version++;broadcast(r);}}
    }
    void expired(DemoIdentity u,WebSocketSession session){send(session,event("SESSION_EXPIRED",null,null,null,map("code","UNAUTHENTICATED","message","试玩身份已过期，请重新进入")));close(session,4003,"session expired");disconnected(u,session);}
    void receive(DemoIdentity u,WebSocketSession session,String text){
        if(connections.get(u.userId)!=session)return;
        if(!rates.computeIfAbsent(session.getId(),k->new Rate()).allow(clock.instant().getEpochSecond())){protocolError(session,"RATE_LIMITED","请求过于频繁");return;}
        JsonNode c;
        try{c=mapper.readTree(text);validate(c);}catch(Exception ex){protocolError(session,"INVALID_MESSAGE","消息不符合接口契约");return;}
        String type=c.path("type").asText(),requestId=c.path("requestId").asText();
        if(type.equals("PING")){send(session,event("PONG",requestId,null,null,map()));return;}
        String id=c.path("roomId").asText();
        if(type.equals("SNAPSHOT_REQUEST")){
            try{var r=room(id);synchronized(r){member(r,u);sendSnapshot(r,u,requestId);}}
            catch(DemoException e){protocolError(session,e.code,e.getMessage());}return;
        }
        String key=u.userId+"/"+id+"/"+requestId;
        var r=rooms.get(id);
        // Even after room deletion terminal receipts can be replayed, never re-executed.
        Receipt existing=receipts.get(key);
        if(existing!=null){
            if(!existing.command.equals(c)){send(session,ack(id,requestId,r!=null&&r.seatOf(u)>=0?r.version:null,false,"REQUEST_ID_CONFLICT","同一请求号不能用于其他内容"));return;}
            send(session,existing.ack);if(existing.terminal!=null)send(session,existing.terminal);
            else if(r!=null)synchronized(r){if(r.seatOf(u)>=0)sendSnapshot(r,u,requestId);}return;
        }
        if(r==null){send(session,ack(id,requestId,null,false,"ROOM_NOT_FOUND","房间不存在"));return;}
        synchronized(r){
            if(r.seatOf(u)<0){send(session,ack(id,requestId,null,false,"FORBIDDEN","没有该房间的访问权限"));return;}
            try{
                if(c.path("expectedVersion").asLong()!=r.version)throw fail(409,"STALE_VERSION","房间状态已更新，请重试");
                int seat=member(r,u);JsonNode p=c.path("payload");
                switch(type){
                    case "READY_MATCH" -> {
                        if(r.phase().equals("MATCH_RESULT")&&p.path("ready").asBoolean())reset(r);
                        if(!List.of("WAITING_READY","WAITING_PLAYERS").contains(r.phase()))throw fail(409,"ILLEGAL_ACTION","当前阶段不能准备");
                        if(r.slots.get(seat).ready!=p.path("ready").asBoolean()){r.slots.get(seat).ready=p.path("ready").asBoolean();r.version++;}
                    }
                    case "START_MATCH" -> {
                        if(!Objects.equals(r.hostSeat,seat))throw fail(409,"NOT_HOST","只有房主可以开始");
                        if(!r.phase().equals("WAITING_READY")||r.slots.stream().anyMatch(s->s==null||!s.ready))throw fail(409,"NOT_READY","请等待双方准备");
                        var specs=r.slots.stream().map(s->new GameEngine.PlayerSpec(s.seat,s.nickname(),s.identity==null)).toList();
                        r.engine=new GameEngine(specs,new SecureRandom());r.matchId=nextId();r.engine.startMatch(random.nextInt(r.capacity));r.slots.forEach(s->s.ready=false);r.version++;advance(r);
                    }
                    case "GAME_ACTION" -> {
                        if(r.engine==null||!r.phase().equals("IN_HAND"))throw fail(409,"ILLEGAL_ACTION","当前没有正在进行的手牌");
                        if(!Objects.equals(r.handId,c.path("handId").asText()))throw fail(409,"HAND_MISMATCH","手牌已经切换");
                        if(!Objects.equals(r.turnId,c.path("turnId").asText())||!clock.instant().isBefore(r.actionDeadline))throw fail(409,"TURN_EXPIRED","行动回合已经结束");
                        if(!Objects.equals(r.engine.state().actorSeat(),seat))throw fail(409,"NOT_YOUR_TURN","尚未轮到你");
                        String action=p.path("actionType").asText();Long amount=p.has("raiseTo")?p.path("raiseTo").asLong():null;
                        try{r.engine.act(seat,action,amount,"HUMAN");}catch(IllegalArgumentException e){throw fail(409,amount==null?"ILLEGAL_ACTION":"INVALID_RAISE","请选择服务端允许的动作及额度");}
                        r.version++;advance(r);
                    }
                    case "MATCH_SURRENDER" -> {
                        if(!Objects.equals(r.matchId,p.path("matchId").asText()))throw fail(409,"HAND_MISMATCH","场次已经切换");
                        surrender(r,seat);
                    }
                    case "LEAVE_ROOM" -> {
                        if(r.phase().equals("IN_HAND")){surrender(r,seat);r.leaveSeats.add(seat);}
                        else if(r.phase().equals("WAITING_RECONNECT")||r.phase().equals("HAND_RESULT")){surrender(r,seat);r.leaveSeats.add(seat);}
                        else r.leaveSeats.add(seat);
                    }
                    default -> throw fail(409,"ILLEGAL_ACTION","本地试玩未启用此功能");
                }
                r.lastBusiness=clock.instant();
                if(type.equals("LEAVE_ROOM")&&!r.phase().equals("IN_HAND"))r.version++;
                var receipt=new Receipt(c,u,ack(id,requestId,r.version,true,"OK","操作已接受"),clock.instant());receipts.put(key,receipt);
                if(type.equals("LEAVE_ROOM")){r.leaves.put(seat,receipt);receipt.expires=Instant.MAX;}
                send(session,receipt.ack);broadcast(r);finishLeaves(r);
            }catch(DemoException e){var a=ack(id,requestId,r.version,false,e.code,e.getMessage());receipts.put(key,new Receipt(c,u,a,clock.instant()));send(session,a);sendSnapshot(r,u,requestId);}
        }
    }
    private void surrender(DemoRoom r,int seat){
        if(r.engine==null||!List.of("IN_HAND","HAND_RESULT","WAITING_RECONNECT").contains(r.phase()))throw fail(409,"ILLEGAL_ACTION","当前场次已经结束");
        if(!r.surrenderSeats.isEmpty()&&!r.surrenderSeats.contains(seat))throw fail(409,"MATCH_END_PENDING","正在处理认输，请稍候");
        if(r.surrenderSeats.add(seat)){r.engine.surrender(seat);r.reconnectDeadline=null;r.version++;advance(r);}
    }
    private String nextId(){return Long.toString(ids.incrementAndGet());}
    private void reset(DemoRoom r){cancelBot(r);r.engine=null;r.matchId=null;r.handId=null;r.observedHand=0;r.turnId=null;r.actionDeadline=null;r.nextHandAt=null;r.reconnectDeadline=null;r.overrideReason=null;r.aborted=false;r.surrenderSeats.clear();r.leaveSeats.clear();r.cashOutStacks.clear();r.actionViews.clear();for(var s:r.slots)if(s!=null)s.ready=s.identity==null;}
    private void advance(DemoRoom r){
        var state=r.engine.state();String previousTurn=r.turnId;
        cancelBot(r);
        if(r.observedHand!=state.handNo()){r.observedHand=state.handNo();r.handId=nextId();r.actionViews.clear();}
        for(var action:state.actions())if(action.seq()>r.actionViews.size()){
            r.actionViews.add(map("seq",action.seq(),"seat",action.seat(),"street",action.street(),"actionType",action.actionType(),"raiseTo",action.raiseTo(),"chipsPaid",action.chipsPaid(),"source",action.source(),"createdAt",DemoView.time(clock.instant()),"turnId",previousTurn==null?UUID.randomUUID().toString():previousTurn));
            previousTurn=UUID.randomUUID().toString();
        }
        r.turnId=null;r.actionDeadline=null;
        if(state.phase().equals("IN_HAND")){
            r.nextHandAt=null;r.turnId=UUID.randomUUID().toString();r.actionDeadline=clock.instant().plusSeconds(30);
            var slot=r.slots.get(state.actorSeat());
            if(slot.identity==null){
                var ticket=new DemoRoom.BotTicket(r.turnId,clock.instant());r.bot=ticket;
                var observation=r.engine.observation(slot.seat);
                try{ticket.future=bots.submit(()->{try{ticket.decision=new BasicMcPolicy().decide(observation,new SplittableRandom());}catch(RuntimeException ignored){/* deadline fallback remains independent */}});}
                catch(RejectedExecutionException ignored){/* independent timer supplies fallback */}
            }
        }else if(state.phase().equals("HAND_RESULT")){r.nextHandAt=clock.instant().plusSeconds(5);}
        else r.nextHandAt=null;
    }
    private void cancelBot(DemoRoom r){if(r.bot!=null&&r.bot.future!=null){r.bot.future.cancel(true);if(r.bot.future instanceof Runnable task)bots.remove(task);}r.bot=null;}
    private boolean humansConnected(DemoRoom r){return r.slots.stream().filter(s->s!=null&&s.identity!=null).allMatch(s->s.connected);}
    private void resume(DemoRoom r){if(r.reconnectDeadline!=null&&clock.instant().isBefore(r.reconnectDeadline)&&humansConnected(r)){r.reconnectDeadline=null;r.engine.nextHand();r.version++;advance(r);}}
    void tick(){
        Instant now=clock.instant();receipts.entrySet().removeIf(e->now.isAfter(e.getValue().expires));
        for(var r:rooms.values())synchronized(r){
            boolean changed=false;
            if(r.phase().equals("IN_HAND")){
                var state=r.engine.state();int seat=state.actorSeat();var ticket=r.bot;
                if(ticket!=null&&ticket.turnId.equals(r.turnId)&&(!now.isBefore(ticket.deadline)||(ticket.decision!=null&&!now.isBefore(ticket.earliest)))){
                    var legal=r.engine.legalActions(seat);String action=legal.types().contains("CHECK")?"CHECK":"FOLD";Long amount=null;
                    if(now.isBefore(ticket.deadline)&&ticket.decision!=null){action=ticket.decision.actionType();amount=ticket.decision.raiseTo();}
                    try{r.engine.act(seat,action,amount,"BOT");}catch(IllegalArgumentException ex){r.engine.act(seat,legal.types().contains("CHECK")?"CHECK":"FOLD",null,"BOT");}
                    r.version++;advance(r);changed=true;
                }else if(!now.isBefore(r.actionDeadline)){var legal=r.engine.legalActions(seat);r.engine.act(seat,legal.types().contains("CHECK")?"CHECK":"FOLD",null,"TIMEOUT");r.version++;advance(r);changed=true;}
            }else if(r.phase().equals("HAND_RESULT")&&r.nextHandAt!=null&&!now.isBefore(r.nextHandAt)){
                if(humansConnected(r)){r.engine.nextHand();advance(r);}else{r.nextHandAt=null;r.reconnectDeadline=now.plusSeconds(60);}r.version++;changed=true;
            }else if(r.phase().equals("WAITING_RECONNECT")&&!now.isBefore(r.reconnectDeadline)){
                var offline=r.slots.stream().filter(s->s!=null&&s.identity!=null&&!s.connected).toList();r.reconnectDeadline=null;
                if(offline.size()>1){r.aborted=true;r.overrideReason="DISCONNECT";}
                else if(!offline.isEmpty()){r.engine.surrender(offline.get(0).seat);r.surrenderSeats.add(offline.get(0).seat);r.overrideReason="DISCONNECT";advance(r);}
                else {r.engine.nextHand();advance(r);}r.version++;changed=true;
            }
            if(changed){broadcast(r);finishLeaves(r);}
            if(Duration.between(r.lastBusiness,now).toMinutes()>=30&&!r.phase().equals("IN_HAND"))closeRoom(r,"IDLE");
        }
    }
    private void tickSafely(){try{tick();}catch(RuntimeException e){System.err.println("Demo timer error: "+e.getClass().getSimpleName());}}
    private void finishLeaves(DemoRoom r){
        if(r.phase().equals("IN_HAND"))return;
        for(var entry:new ArrayList<>(r.leaves.entrySet())){
            int seat=entry.getKey();var slot=r.slots.get(seat);var receipt=entry.getValue();if(slot==null)continue;
            if(r.engine!=null)r.engine.state().players().stream().filter(player->player.seat()==seat)
                .findFirst().ifPresent(player->r.cashOutStacks.put(seat,player.stack()));
            r.slots.set(seat,null);slot.identity.currentRoomId=null;r.version++;
            receipt.terminal=event("ROOM_LEFT",receipt.requestId,r.id,r.version,map("reason",r.surrenderSeats.contains(seat)?"SURRENDER_COMPLETE":"VOLUNTARY","releasedSeat",seat));receipt.expires=clock.instant().plusSeconds(600);
            send(connections.get(slot.identity.userId),receipt.terminal);r.leaves.remove(seat);
            if(Objects.equals(r.hostSeat,seat))r.hostSeat=r.slots.stream().filter(s->s!=null&&s.identity!=null).map(s->s.seat).findFirst().orElse(null);
        }
        if(r.slots.stream().noneMatch(s->s!=null&&s.identity!=null)){cancelBot(r);rooms.remove(r.id,r);}else broadcast(r);
    }
    private void closeRoom(DemoRoom r,String reason){for(var s:r.slots)if(s!=null&&s.identity!=null){send(connections.get(s.identity.userId),event("ROOM_CLOSED",null,r.id,r.version,map("reason",reason)));s.identity.currentRoomId=null;}cancelBot(r);rooms.remove(r.id,r);}
    private void broadcast(DemoRoom r){for(var s:r.slots)if(s!=null&&s.identity!=null)sendSnapshot(r,s.identity,null);}
    private void sendSnapshot(DemoRoom r,DemoIdentity u,String requestId){send(connections.get(u.userId),event("ROOM_SNAPSHOT",requestId,r.id,r.version,DemoView.snapshot(r,u,clock.instant())));}
    private Map<String,Object> event(String type,String requestId,String roomId,Long version,Object data){return map("protocolVersion","1.0","type",type,"requestId",requestId,"roomId",roomId,"stateVersion",version,"serverTime",DemoView.time(clock.instant()),"data",data);}
    private Map<String,Object> ack(String roomId,String requestId,Long version,boolean ok,String code,String message){return event("COMMAND_ACK",requestId,roomId,version,map("status",ok?"ACCEPTED":"REJECTED","code",code,"message",message,"acceptedVersion",ok?version:null));}
    private void protocolError(WebSocketSession session,String code,String message){send(session,event("ERROR",null,null,null,map("code",code,"message",message,"traceId",UUID.randomUUID().toString())));}
    private void send(WebSocketSession session,Object value){if(session==null||!session.isOpen())return;try{session.sendMessage(new TextMessage(mapper.writeValueAsString(value)));}catch(Exception ignored){close(session,1011,"transport error");}}
    private void close(WebSocketSession session,int code,String reason){try{session.close(new CloseStatus(code,reason));}catch(Exception ignored){}}
    private static DemoException fail(int status,String code,String message){return new DemoException(status,code,message);}
    private void validate(JsonNode c){
        String type=text(c,"type");uuid(c,"requestId");if(!text(c,"protocolVersion").equals("1.0"))throw invalid("协议版本错误");
        Set<String> keys=new HashSet<>(Set.of("protocolVersion","type","requestId","payload"));
        if(!type.equals("PING")){keys.add("roomId");uuid(c,"roomId");}
        if(!List.of("PING","SNAPSHOT_REQUEST").contains(type)){keys.add("expectedVersion");integer(c,"expectedVersion");}
        if(type.equals("GAME_ACTION")){keys.add("handId");keys.add("turnId");dbId(c,"handId");uuid(c,"turnId");}
        fields(c,keys,Set.of());var p=c.path("payload");
        switch(type){
            case "READY_MATCH" -> {fields(p,Set.of("ready"),Set.of());if(!p.path("ready").isBoolean())throw invalid("ready");}
            case "START_MATCH","LEAVE_ROOM","SNAPSHOT_REQUEST" -> fields(p,Set.of(),Set.of());
            case "MATCH_SURRENDER" -> {fields(p,Set.of("matchId"),Set.of());dbId(p,"matchId");}
            case "PING" -> {fields(p,Set.of("clientTime"),Set.of());String t=text(p,"clientTime");if(!t.matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d{3}Z"))throw invalid("clientTime");Instant.parse(t);}
            case "GAME_ACTION" -> {String a=text(p,"actionType");if(List.of("BET","RAISE").contains(a)){fields(p,Set.of("actionType","raiseTo"),Set.of());integer(p,"raiseTo");}else{fields(p,Set.of("actionType"),Set.of());if(!List.of("FOLD","CHECK","CALL","ALL_IN").contains(a))throw invalid("actionType");}}
            case "PERSISTENCE_RETRY" -> fields(p,Set.of("operationId"),Set.of());
            default -> throw invalid("type");
        }
    }
    private void dbId(JsonNode node,String key){if(!text(node,key).matches("[1-9][0-9]{0,18}"))throw invalid(key);}
    @PreDestroy void shutdown(){scheduler.shutdownNow();bots.shutdownNow();for(var r:rooms.values())synchronized(r){closeRoom(r,"SERVER_SHUTDOWN");}}
}
