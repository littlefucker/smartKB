package com.smartkb.controller;

import com.smartkb.agent.AgentService;
import com.smartkb.service.RagService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/*
 * ═══ ChatController —— 问答端点 ═══
 *
 * GET /api/chat?question=xxx          需要带令牌   v1：写死的流水线（检索 → 回答）
 * GET /api/agent/chat?question=xxx    需要带令牌   v2：模型自己决定查不查、搜几次（见 agent 包）
 *
 * 参数 auth 的类型是 Authentication：Spring 看到这个类型，就把"当前登录的人"传进来，
 * 也就是 JwtAuthFilter 里登记的那个。auth.getName() 就是令牌里的用户名。
 * （和构造器参数按类型传对象是同一个道理，只不过这里是方法参数。）
 *
 * 测试（PowerShell，$t 是登录拿到的令牌）：
 *   curl.exe -s -G -H "Authorization: Bearer $t" "http://localhost:8090/api/chat" --data-urlencode "question=切块策略为什么影响检索质量"
 */
@RestController
@RequestMapping("/api")
public class ChatController {

    private final RagService ragService;
    private final AgentService agentService;

    public ChatController(RagService ragService, AgentService agentService) {
        this.ragService = ragService;
        this.agentService = agentService;
    }

    // produces 防 String 返回的中文乱码
    @GetMapping(value = "/chat", produces = "text/plain;charset=UTF-8")
    public String chat(@RequestParam String question, Authentication auth) {
        return ragService.ask(question, auth.getName());
    }

    // v2（2026-12-11）：同一个问题走两条链路——/api/chat 是写死的流水线，/api/agent/chat 由模型决定查不查、搜几次
    // 测试：curl.exe -s -G -H "Authorization: Bearer $t" "http://localhost:8090/api/agent/chat" --data-urlencode "question=切块策略为什么影响检索质量"
    @GetMapping(value = "/agent/chat", produces = "text/plain;charset=UTF-8")
    public String agentChat(@RequestParam String question, Authentication auth) {
        return agentService.ask(question, auth.getName());
    }
}
