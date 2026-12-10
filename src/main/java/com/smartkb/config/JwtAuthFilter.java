package com.smartkb.config;

import com.smartkb.service.JwtService;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/*
 * ═══ JwtAuthFilter —— 检查令牌的"门卫" ═══
 *
 * 每个请求进来，它都先做三件事：
 *   ① 从请求头 Authorization 里取出令牌（请求头的值形如 "Bearer eyJhbGci..."）
 *   ② 交给 JwtService 验证，并读出用户名（令牌被改过或已过期，这一步会抛异常）
 *   ③ 把"这个请求是某某人发的"登记给 Spring Security
 *
 * 登记之后，SecurityConfig 里的规则才知道这个请求"已登录"，Controller 也才能拿到用户名。
 * 没有登记的请求会被规则拒绝，返回 401。
 *
 * 这个类没有交给 Spring 管理（类上没有 @Component）：它由 SecurityConfig 创建，并登记进规则里。
 */
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;

    public JwtAuthFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    // 每个请求都会进这里一次。request 是请求，response 是响应，chain 用来把请求交给下一个处理者
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        String token = extractToken(request.getHeader("Authorization"));     // ① 取令牌

        if (token != null) {
            try {
                String username = jwtService.parseUsername(token);          // ② 验证并读出用户名

                // ③ 登记：这个请求是 username 这个人发的（第三个参数是权限列表，这里用不到，给空的）
                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(username, null, List.of());
                SecurityContextHolder.getContext().setAuthentication(authentication);

            } catch (JwtException | IllegalArgumentException e) {
                // 令牌是空的、格式不对、被改过、已过期：不登记。
                // 这个请求会被当成"没登录"，由规则返回 401
            }
        }

        chain.doFilter(request, response);      // 无论登没登录，都交给下一个处理者
    }

    /**
     * 从请求头的值里取出令牌 —— 手写点 ⭐
     *
     * 请求头 Authorization 的值形如 "Bearer eyJhbGci.x.y"，要返回后面的令牌 "eyJhbGci.x.y"
     *
     * 规则：
     *   header 是 null                  → 返回 null（请求里根本没带这个头）
     *   header 不是以 "Bearer " 开头    → 返回 null
     *   否则                            → 返回 "Bearer " 后面的部分
     *
     * 三个用例：
     *   extractToken(null)                    → null
     *   extractToken("Basic abc")             → null
     *   extractToken("Bearer eyJhbGci.x.y")   → "eyJhbGci.x.y"
     *
     * 提示：header != null && header.startsWith("Bearer ")    条件成立再用 substring 取后半段。
     *      注意 "Bearer" 后面有一个空格，数一数 substring 该从第几个字符开始取。
     */
    static String extractToken(String header) {
        if(header==null||header.length()<7||!header.substring(0,6).equals("Bearer")) return null;
        return header.substring(7);
    }
}
