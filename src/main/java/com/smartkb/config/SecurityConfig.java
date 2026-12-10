package com.smartkb.config;

import com.smartkb.service.JwtService;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/*
 * ═══ SecurityConfig —— 安全规则 ═══
 *
 * 现在每个请求的经过是这样的：
 *
 *   请求进来
 *     → JwtAuthFilter：检查令牌，登记"这是谁"        （最下面 addFilterBefore 那一行登记的）
 *     → 规则判断：
 *         /api/auth/**      不用登录
 *         其余接口           必须已登录，否则 401 并返回"请先登录"
 *     → 通过之后才进 Controller
 *
 * 参数 jwtService 由 Spring 传进来（按类型），再交给过滤器使用。
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, JwtService jwtService) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .formLogin(form -> form.disable())                  // 不用网页登录表单
                .httpBasic(basic -> basic.disable())                // 不用浏览器弹窗输密码的那种登录
                .sessionManagement(sm -> sm
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))   // 登录状态只认令牌，服务器不记会话
                .authorizeHttpRequests(auth -> auth
                        // 程序内部出错时，Spring Boot 会把请求转到 /error 去生成错误响应。
                        // 这种内部跳转不是用户在访问接口，不要要求令牌，否则出错时用户看到的会是 401"请先登录"
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/api/auth/**").permitAll()   // 注册、登录、查令牌：不用登录
                        .anyRequest().authenticated())                // 其余接口：必须已登录
                .exceptionHandling(e -> e.authenticationEntryPoint((request, response, ex) -> {
                    // 没登录就访问受保护的接口：返回 401 和这句话
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType("text/plain;charset=UTF-8");
                    response.getWriter().write("请先登录");
                }))
                // 登记令牌过滤器。第二个参数只用来指定位置：加在 Spring Security 自带的那个过滤器前面
                .addFilterBefore(new JwtAuthFilter(jwtService), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /*
     * 密码加密器：AuthService 用它做两件事
     *   注册时  encode(原文)                    → 变成密文，存进数据库
     *   登录时  matches(原文, 数据库里的密文)    → 是不是同一个密码
     * BCrypt 是不可逆的：从密文推不回原文，所以数据库里看不到任何人的密码。
     */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
