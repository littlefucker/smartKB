package com.smartkb.service;

import com.smartkb.entity.DocumentEntity;
import com.smartkb.repository.DocumentRepository;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import org.springframework.web.multipart.MultipartFile;
import dev.langchain4j.data.embedding.Embedding;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.List;
import java.util.ArrayList;

/*
 * ═══ DocumentService —— 上传链路总调度═══
 *
 * 数据流（对照启动类注释里的全图）：
 *   MultipartFile（HTTP 上传的文件）
 *     → 读成 String（v1 只支持 txt/md，UTF-8）
 *     → Chunker.chunk() 切块（★你的算法）
 *     → 每块包成 TextSegment + Metadata（文件名——以后检索能溯源）
 *     → embeddingModel.embedAll() 批量向量化（Day38）
 *     → store.addAll() 入库（Day39）
 *     → serializeToFile 持久化（重启不丢——v1 的"硬盘"）
 *     → MySQL 记一笔元数据
 *
 * 向量库的"单例"问题（为什么 store 是成员变量而不是方法里 new）：
 *   InMemoryEmbeddingStore 活在内存——如果每次上传都 new 一个，
 *   之前入库的知识就丢了。所以：
 *     ① 成员变量：整个应用生命周期共享一个仓库
 *     ② @PostConstruct 启动时从文件加载（上次存的还在）
 *     ③ 每次入库后立刻写回文件（这次存的马上落盘）
 */
@Service
public class DocumentService {

    private final EmbeddingModel embeddingModel;      // starter 造好的，注入即用（Day42）
    private final Chunker chunker;
    private final DocumentRepository repository;

    @Value("${smartkb.store-path}")
    private String storePath;

    private EmbeddingStore<TextSegment> store;        // 见上：全应用共享一个

    public DocumentService(EmbeddingModel embeddingModel, Chunker chunker,
                           DocumentRepository repository) {
        this.embeddingModel = embeddingModel;
        this.chunker = chunker;
        this.repository = repository;
    }

    /** 启动时：磁盘上有旧库就加载（程序重启知识不丢） */
    @jakarta.annotation.PostConstruct
    void loadStore() {
        Path path = Paths.get(storePath);
        if (Files.exists(path)) {
            store = InMemoryEmbeddingStore.fromFile(path);
        } else {
            store = new InMemoryEmbeddingStore<>();
        }
    }

    /** 上传并入库。返回入库统计（给接口调用方看）。username：谁上传的 */
    public String ingest(MultipartFile file, String username) throws IOException {
        // ① 文件 → 文本（v1：txt/md 直接读；PDF/Word 是 v2+ 的活）
        String text = new String(file.getBytes(), StandardCharsets.UTF_8);
        String filename = file.getOriginalFilename();

        // ② 切块（你的算法上岗）
        List<String> pieces = chunker.chunk(text);

        // ③ 每块包 TextSegment + Metadata（文件名溯源用——Day38 说过 Metadata 能挂来源）
        List<TextSegment> segments = new ArrayList<>();
        for (String piece : pieces) {
            // filename：这一块来自哪个文件；owner：这一块是谁上传的（检索时只找自己上传的块）
            Metadata metadata = new Metadata().put("filename", filename).put("owner", username);
            segments.add(TextSegment.from(piece, metadata));
        }

        // ④ 批量向量化（Day38 embedAll 老配方）
        List<Embedding> vectors = embeddingModel.embedAll(segments).content();

        // ⑤ 入库 + 立刻持久化（InMemory 的命门：不写盘重启就丢）
        store.addAll(vectors, segments);
        // 声明类型为 EmbeddingStore（接口）时编译器看不见实现类的 serializeToFile，
        // 强转回 InMemoryEmbeddingStore 调用（serializeToFile 是它独有的方法）
        ((InMemoryEmbeddingStore<TextSegment>) store).serializeToFile(storePath);

        // ⑥ MySQL 记元数据（文件名、块数、时间）
        DocumentEntity doc = new DocumentEntity();
        doc.setFilename(filename);
        doc.setOwner(username);
        doc.setChunkCount(pieces.size());
        doc.setUploadedAt(LocalDateTime.now());
        repository.save(doc);                          // JPA 一行入库，SQL 都不用写

        return "入库完成：" + filename + "，切块 " + pieces.size() + " 条";
    }

    /** 给第3步的 RagService 用：拿到共享的向量仓库 */
    public EmbeddingStore<TextSegment> getStore() {
        return store;
    }
}
