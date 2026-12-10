package com.smartkb.controller;

import com.smartkb.service.RagService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/*
 * ═══ ChatController —— 问答端点 ═══
 *
 * GET /api/chat?question=xxx      需要带令牌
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

    public ChatController(RagService ragService) {
        this.ragService = ragService;
    }

    // produces 防 String 返回的中文乱码
    @GetMapping(value = "/chat", produces = "text/plain;charset=UTF-8")
    public String chat(@RequestParam String question, Authentication auth) {
        return ragService.ask(question, auth.getName());
    }
}
