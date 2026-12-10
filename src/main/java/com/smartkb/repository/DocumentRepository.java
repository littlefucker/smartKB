package com.smartkb.repository;

import com.smartkb.entity.DocumentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/*
 * ═══ DocumentRepository —— 数据访问层═══
 *
 * 面试高频白板知识（Spring Data JPA 的"魔法"）：
 *   你只写接口，Spring 运行时给实现——和 Day34 MyBatis 的 Mapper、
 *   Day41 AiServices 的 Assistant 完全同一个套路（动态代理三兄弟）。
 *
 *   继承 JpaRepository<Entity, 主键类型> 即送全套：
 *     save()  findById()  findAll()  deleteById() ... 一行不用写
 *
 *   甚至方法名都是查询语句：以后想要"按文件名找"，直接声明
 *     List<DocumentEntity> findByFilename(String filename);
 *   Spring 会按方法名自动生成 SQL（NamedQuery 派生查询）——第4步用到再说。
 */
@Repository
public interface DocumentRepository extends JpaRepository<DocumentEntity, Long> {
}
