package com.smartkb.controller;

import dev.langchain4j.exception.LangChain4jException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/*
 * ═══ ApiExceptionHandler —— 统一处理"调用大模型服务失败" ═══
 *
 * 向量化、聊天模型都是通过网络去调用智谱的接口，可能因为余额不足、限流、网络等原因失败。
 * 失败时 LangChain4j 会抛出 LangChain4jException（它有很多子类，这里用父类一次接住）。
 *
 * 为什么要在这里接住它：
 *   不处理的话，异常会一路抛到 Spring Security 那里，用户看到的却是 401"请先登录"，
 *   和真实原因（比如余额不足）完全对不上，排查起来非常绕。
 *   接住之后返回 502，并把智谱返回的原因原样带出来。
 *
 * @RestControllerAdvice：AuthController 里那种 @ExceptionHandler 只对它自己那个类生效；
 *                        加了这个注解的类，里面的 @ExceptionHandler 对所有 Controller 都生效。
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    // 502 Bad Gateway：服务器作为中间人去调用另一个服务（智谱），是那个服务出了问题
    @ExceptionHandler(LangChain4jException.class)
    @ResponseStatus(HttpStatus.BAD_GATEWAY)
    public String modelServiceError(LangChain4jException e) {
        return "调用模型服务失败：" + e.getMessage();
    }
}
