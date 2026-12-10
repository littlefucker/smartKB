package com.smartkb.service;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.Date;

/*
 * JwtService —— 制作和解读"登录令牌"
 *
 * 令牌（JWT）是一串文字，分三段，用点隔开：
 *
 *   头部 . 内容 . 签名
 *
 *   头部   记用了什么算法，固定内容
 *   内容   记用户名、签发时间、过期时间 —— 这一段谁都能读，不要放密码
 *   签名   用密钥对前两段算出来的一串码 —— 内容被改过一个字，签名就对不上
 *
 * 登录成功时用 generate 制作一个发给用户；以后用户带着它来，用 parseUsername 读出是谁。
 * 这里用的是 jjwt 这个库（pom 里的 jjwt-api），方法名照它的文档写，不用背。
 */
@Service
public class JwtService {

    @Value("${smartkb.jwt.secret}")
    private String secret;

    @Value("${smartkb.jwt.expire-minutes}")
    private long expireMinutes;

    /** 给指定用户制作一个令牌 */
    public String generate(String username) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + expireMinutes * 60 * 1000);   // N 分钟后的时间点

        return Jwts.builder()
                .setSubject(username)            // 内容里写上用户名
                .setIssuedAt(now)                // 签发时间
                .setExpiration(expiry)           // 过期时间
                .signWith(signingKey(), SignatureAlgorithm.HS256)   // 用密钥签名
                .compact();                      // 做成那串三段的文字
    }

    /** 从令牌里读出用户名。令牌被改过或已过期时，这里会抛出 JwtException */
    public String parseUsername(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(signingKey())     // 用同一把密钥验证签名
                .build()
                .parseClaimsJws(token)           // 这一步会验证：被改过就在这里抛异常
                .getBody()                       // 取出"内容"那一段
                .getSubject();                   // 读出当初写入的用户名
    }

    private Key signingKey() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }
}
