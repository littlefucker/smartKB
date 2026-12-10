package com.smartkb.repository;

import com.smartkb.entity.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/*
 * users 表的数据访问层。用法和 DocumentRepository 一样。
 *
 * 下面两个方法没有方法体，也不用写：Spring 会根据方法名自动生成对应的 SQL。
 *   existsByUsername  →  select count(*) from users where username = ?
 *   findByUsername    →  select * from users where username = ?
 *
 * Optional<UserEntity> 是一个"可能有、也可能没有"的盒子：
 *   查到了   → 盒子里是那个用户
 *   没查到   → 盒子是空的（不会是 null）
 * 取出来最简单的写法：.orElse(null)  —— 有就给我，没有就给 null
 */
@Repository
public interface UserRepository extends JpaRepository<UserEntity, Long> {

    boolean existsByUsername(String username);

    Optional<UserEntity> findByUsername(String username);
}
