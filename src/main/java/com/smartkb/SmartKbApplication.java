package com.smartkb;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/*
 * SmartKB v1 —— 个人知识库问答系统
 *
 * ═══ 数据流全图═══
 *
 *   上传文档 ──→ DocumentController ──→ DocumentService
 *                                     ├─ 存 MySQL（文档元数据）
 *                                     └─ 切块 → 向量化 → 持久化到向量库文件
 *                                                （以后升级走 Kafka 异步+ES，
 *                                                 v1 先同步+文件，v3 升级）
 *
 *   提问 ──→ ChatController ──→ RagService
 *                              ├─ 问题向量化
 *                              ├─ 向量库检索 topK（按用户过滤）
 *                              ├─ buildPrompt 拼卷面（你的 Day39 作品）
 *                              └─ chatModel 生成回答
 *
 * ═══ 包结构（Day29 三层架构的老规矩 + JPA）═══
 *   controller  接人（HTTP 端点）
 *   service     干活（业务逻辑）
 *   entity      数据库表映射（JPA 实体）
 *   repository  数据访问（继承 JpaRepository 白得增删改查）
 *   config      配置（Security/JWT/向量库）
 *
 * ═══ v1 开发顺序（每步可跑可验证）═══
 *   第1步  项目骨架 + 双模型连通（本文件 + application.yml）
 *   第2步  文档上传 + 切块入库（DocumentController/Service）
 *   第3步  检索 + 问答（ChatController/RagService）
 *   第4步  登录 + 用户隔离（Security/JWT + metadata 过滤）
 */
@SpringBootApplication
public class SmartKbApplication {

    public static void main(String[] args) {
        SpringApplication.run(SmartKbApplication.class, args);
    }
}
