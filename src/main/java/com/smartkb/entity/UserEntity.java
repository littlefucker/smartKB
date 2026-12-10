package com.smartkb.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

/*
 * users 表的 Java 映射：每个注册过的用户占一行。
 * 注解的含义和 DocumentEntity 完全相同，只有一处是新的：
 *   unique = true  →  这一列不允许重复（两个用户不能同名）
 */
@Entity
@Table(name = "users")
@Data                    // 自动生成 getUsername、setUsername 等
@NoArgsConstructor
public class UserEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String username;

    @Column(nullable = false)
    private String password;      // 存的不是用户输入的原文，而是加密后的结果
}
