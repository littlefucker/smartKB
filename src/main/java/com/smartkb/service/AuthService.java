package com.smartkb.service;

import com.smartkb.entity.UserEntity;
import com.smartkb.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/*
 * AuthService —— 注册和登录
 *
 * 两个方法里用到的三个帮手：
 *   userRepository    查、存 users 表
 *   passwordEncoder   密码加密器：encode 把原文变成密文；matches 判断"原文"和"密文"是不是同一个密码
 *   jwtService        制作令牌
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    /**
     * 注册 —— 手写点 ⭐（照下面四步写，写不出来再对照 login 和 DocumentService.ingest 的最后几行）
     *
     *   1. userRepository.existsByUsername(username) 是 true，说明名字已被占用：
     *          throw new IllegalArgumentException("用户名已被占用：" + username);
     *   2. new 一个 UserEntity，setUsername(username)
     *   3. setPassword 里不要放用户输入的原文，放 passwordEncoder.encode(password)
     *   4. userRepository.save(user)，然后 return "注册成功"
     */
    public String register(String username, String password) {
        if(userRepository.existsByUsername(username)){throw new IllegalArgumentException("用户名已经被占用:"+username);}
        UserEntity user=new UserEntity();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(password));
        userRepository.save(user);
        return "注册成功";
    }

    /** 登录：用户名和密码都对，就发一个令牌 */
    public String login(String username, String password) {
        UserEntity user = userRepository.findByUsername(username).orElse(null);

        // 没有这个用户，或者密码不对
        if (user == null || !passwordEncoder.matches(password, user.getPassword())) {
            throw new IllegalArgumentException("用户名或密码错误");
        }

        return jwtService.generate(username);
    }

    /** 读出一个令牌属于谁 */
    public String readUsername(String token) {
        return jwtService.parseUsername(token);
    }
}
