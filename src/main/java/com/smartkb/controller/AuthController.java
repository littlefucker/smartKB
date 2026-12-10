package com.smartkb.controller;

import com.smartkb.service.AuthService;
import io.jsonwebtoken.JwtException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/*
 * AuthController —— 注册、登录、查看令牌
 *
 *   POST /api/auth/register   参数 username、password   →  "注册成功"
 *   POST /api/auth/login      参数 username、password   →  {"token": "一串令牌"}
 *   GET  /api/auth/check      参数 token                →  "这个令牌属于：xxx"
 *
 * 参数都是用 @RequestParam 取的（和 /api/chat 的 question 同一个做法）。
 * 前两个是 POST：参数放在请求体里，不显示在网址上，密码适合这样传。
 *
 * 最下面两个带 @ExceptionHandler 的方法：出错了时，用它们返回"400 + 一句话"。
 * 没有它们的话，程序抛异常时用户只会看到一个 500 错误页。
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public String register(@RequestParam String username, @RequestParam String password) {
        return authService.register(username, password);
    }

    // 返回一个 Map，Spring 会把它变成 JSON：{"token": "eyJhbGci..."}
    @PostMapping("/login")
    public Map<String, String> login(@RequestParam String username, @RequestParam String password) {
        return Map.of("token", authService.login(username, password));
    }

    @GetMapping("/check")
    public String check(@RequestParam String token) {
        return "这个令牌属于：" + authService.readUsername(token);
    }

    // 用户名被占用、用户名或密码错误
    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public String badRequest(IllegalArgumentException e) {
        return e.getMessage();
    }

    // 令牌被改过，或者已经过期
    @ExceptionHandler(JwtException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public String badToken() {
        return "令牌无效：被改过，或者已过期";
    }
}
