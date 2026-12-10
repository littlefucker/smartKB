package com.smartkb.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/*
 * ═══ documents 表的 Java 映射（JPA 实体）═══
 *
 * 对照 Day34 的 MyBatis：那时你写 User 类 + XML 里的 SQL 映射；
 * JPA 更进一步——类即表，方法都不用写， CrudRepository 接口送全套增删改查。
 *
 * 概念对照表：
 *   @Entity              这个类对应一张表
 *   @Table(name=...)     表名（不写则默认类名）
 *   @Id + @GeneratedValue 主键，自增（AUTO_INCREMENT 的 JPA 说法）
 *   @Column              字段（名字一致时可省，这里显式写出便于对照看表）
 *
 * 运行后 JPA 自动建表（application.yml 的 ddl-auto: update）——
 * 跑完可以去 MySQL 黑窗口 SHOW TABLES; 亲眼看 documents 表出生。
 *

 */
@Entity
@Table(name = "documents")
@Data                    // Lombok：getter/setter/toString 一把梭（Day30）
@NoArgsConstructor       // JPA 需要无参构造
public class DocumentEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String filename;          // 原始文件名（用户上传时的名字）

    private int chunkCount;           // 切了多少块（调试+统计用）

    private LocalDateTime uploadedAt; // 上传时间

    private String owner;            // 谁上传的（用户名）。登录功能之前上传的旧数据，这一列是空的
}
