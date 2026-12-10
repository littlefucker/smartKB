package com.smartkb.service;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;

import static dev.langchain4j.store.embedding.filter.MetadataFilterBuilder.metadataKey;

/*
 * ═══ RagService —— 问答链路（第3步的核心）═══
 *
 * 对应的正是 Day40 你写过的"闭环"：问题向量化 → search 检索 → buildPrompt 拼卷面 → chat 回答。
 * 区别只有：那时在 main 里写死问题，现在问题从 HTTP 进来。
 *
 * 两个 @Value 旋钮（application.yml 的 smartkb.rag.*）：
 *   max-results = topK，检索几块       —— Day39 学的
 *   min-score   = 及格线，低于不要      —— Day39 实测过垃圾命中能蹭 0.7+，所以能调
 */
@Service
public class RagService {

    private final ChatModel chatModel;
    private final EmbeddingModel embeddingModel;
    private final DocumentService documentService;   // 从它手里拿共享的向量仓库

    @Value("${smartkb.rag.max-results}")
    private int maxResults;

    @Value("${smartkb.rag.min-score}")
    private double minScore;

    public RagService(ChatModel chatModel, EmbeddingModel embeddingModel,
                      DocumentService documentService) {
        this.chatModel = chatModel;
        this.embeddingModel = embeddingModel;
        this.documentService = documentService;
    }

    /** 问答主流程：问一句，答一句（检索命中与否都给用户明确回应） */
    public String ask(String question, String username) {
        // ① 拿共享仓库（DocumentService 启动时从文件加载的那个）
        EmbeddingStore<TextSegment> store = documentService.getStore();

        // ② 问题变向量 + 检索 topK（参数从 yml 来）
        Embedding queryVec = embeddingModel.embed(question).content();
        List<EmbeddingMatch<TextSegment>> matches = store.search(EmbeddingSearchRequest.builder()
                .queryEmbedding(queryVec)
                .maxResults(maxResults)
                .minScore(minScore)
                .filter(metadataKey("owner").isEqualTo(username))   // 只在"上传者 = 当前用户"的块里找
                .build()).matches();

        // ③ 库里没有像的：老实说不知道（Day40 练习3 的防瞎编——不发请求，省 token）
        if (matches.isEmpty()) {
            return "知识库里没有找到相关内容，我回答不了这个问题。（先上传相关文档试试？）";
        }

        // ④ 拼卷面 + 生成回答
        String prompt = buildPrompt(question, matches);
        return chatModel.chat(prompt);
    }

    /*
     * ═══ buildPrompt —— Day39 你手写的那个方法，正式进项目 ⭐ ═══
     *
     * 原版在 Day39VecStore/VecStore.java，你写的逻辑原样搬运：
     * 开头要求 + 循环拼"资料n：内容" + 结尾问题。
     *
     * TODO ⭐⭐ 手写（就这一个方法，8 行以内，你写过——从记忆里捞出来）：
     *   提示：String prompt = "请只根据下面的资料回答问题，资料里没有的就回答"不知道"。\n";
     *        然后 for 下标循环 matches，每条 prompt = prompt + "资料" + (i+1) + "：" + 原文 + "\n";
     *        最后拼 "问题：" + question，return prompt。
     *   （match 的原文怎么取——Day39 的老链：matches.get(i).embedded().text()）
     *
     * v1 升级点（照抄即可）：把命中来源也拼进去，回答可溯源——
     *   metadata 里的文件名：match.embedded().metadata().getString("filename")
     *   每行格式改成：资料n（来自 xxx.txt）：内容
     *   这是真实 RAG 产品的标配，成本一行代码。
     */
    static String buildPrompt(String question, List<EmbeddingMatch<TextSegment>> matches) {
        // ① 卷面开头：考试要求
        String prompt = "请只根据下面的资料回答问题，资料里没有的就回答“不知道”。\n";

        // ② 循环：每条命中拼成一行"资料n（来自 文件名）：原文"
        for (int i = 0; i < matches.size(); i++) {
            TextSegment segment = matches.get(i).embedded();                  // 打开包裹
            String text = segment.text();                                      // 抽出信纸（原文）
            String filename = segment.metadata().getString("filename");        // 包裹上的寄件人（来源）
            prompt = prompt + "资料" + (i + 1) + "（来自 " + filename + "）：" + text + "\n";
        }
        // ③ 卷面结尾：问题
        prompt = prompt + "问题：" + question;
        return prompt;
    }
}
