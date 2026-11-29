package com.course.holdem.meta;

import static com.course.holdem.common.ApiResponse.ok;

import com.course.holdem.common.ApiResponse;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** H21/H22/H23: rules, health and capabilities. Only enabled abilities are advertised. */
@RestController
@Profile("formal")
@RequestMapping("/api/v1")
public class MetaController {
    private static final String RULE_VERSION = "1.0";

    @GetMapping("/health")
    public ApiResponse health() {
        return ok(Map.of("status", "UP", "version", "0.1.0"));
    }

    @GetMapping("/capabilities")
    public ApiResponse capabilities() {
        return ok(Map.of(
                "protocolVersion", "1.0",
                "supportedTableCapacities", List.of(2),
                "supportedModes", List.of("HUMAN_VS_HUMAN", "HUMAN_VS_BOT"),
                "startMinPlayers", 2,
                "enabledCommands", List.of("READY_MATCH", "START_MATCH", "GAME_ACTION",
                        "MATCH_SURRENDER", "LEAVE_ROOM", "SNAPSHOT_REQUEST", "PING"),
                "ruleVersion", RULE_VERSION,
                "botProfiles", List.of("BASIC_MC_V1")));
    }

    @GetMapping("/rules")
    public ApiResponse rules() {
        return ok(Map.of("ruleVersion", RULE_VERSION, "sections", List.of(
                section("deck", "牌组与发牌",
                        "使用标准52张扑克牌（无大小王），服务端用安全随机数完整洗牌；"
                                + "每人两张底牌，公共牌按翻牌3张、转牌1张、河牌1张发出。"
                                + "底牌只对本人可见，摊牌后才公开。"),
                section("betting", "下注与动作",
                        "动作包括弃牌、过牌、跟注、下注、加注、全下。下注/加注填写的是本轮累计投入目标，"
                                + "不是本次追加额；全下投入本人剩余筹码，未被匹配的部分由服务端退回。" ),
                section("order", "行动顺序",
                        "双人桌中庄家为小盲，另一座为大盲；翻牌前小盲先行动，翻牌后每轮由大盲先行动。"
                                + "每轮所有需要响应的玩家都行动过后才进入下一轮。" ),
                section("result", "牌型与结算",
                        "按同花顺、四条、葫芦、同花、顺子、三条、两对、一对、高牌比较；"
                                + "七张牌取最佳五张。平局等分底池，无法均分的1筹码给庄家左侧座位。" ),
                section("timer", "超时、断线与认输",
                        "每回合30秒，超时能过牌则过牌、否则弃牌；手间5秒后自动下一手，"
                                + "缺席时等待60秒重连。认输结束整场比赛，当前手按真实结果结算。" ),
                section("bot", "电脑对手",
                        "基础电脑只读取自己的底牌、公共牌、公开投入与行动历史，通过蒙特卡洛抽样估计胜率，"
                                + "结合底池赔率决定弃牌、跟注或下注；不会读取对手底牌或真实牌序。" ),
                section("privacy", "隐私与记录",
                        "服务端是唯一裁决者，客户端不能提交结算结果；历史记录只向对局参与者展示，"
                                + "弃牌方底牌不会因为手牌结束而泄露。" ))));
    }

    private Map<String, Object> section(String id, String title, String body) {
        return Map.of("id", id, "title", title, "body", body);
    }
}
