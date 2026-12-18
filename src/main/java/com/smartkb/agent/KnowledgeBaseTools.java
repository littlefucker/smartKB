package com.smartkb.agent;

import com.smartkb.service.RagService;
import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingMatch;

import java.util.List;

/*
 * ═══ KnowledgeBaseTools —— 知识库工具（v2 第 1 步的核心，手写部分在这）═══
 *
 * v1 的问答是一条写死的流水线：向量化 → 检索 → 拼提示词 → 回答，每一步都由代码决定，模型只在最后一步出场。
 * v2 把"检索"从流水线里拆出来，做成一个模型可以自己决定调不调的工具——这就是 Agentic RAG。
 * 模型可能不调（闲聊）、调一次、或者第一次没搜到换个关键词再搜一次。走几步由它定，不由代码定。
 *
 * ─── 新角色登场 ───
 *
 * @Tool  （LangChain4j 的注解，标在方法上）
 *   意思是"把这个 Java 方法告诉模型"。框架替你做三件事：
 *     ① 把方法名、括号里的描述、参数名和类型整理成一份 JSON Schema，随请求发给模型
 *        —— 八股 #1"Agent 怎么知道该调用哪个工具"的答案：靠这份描述
 *     ② 模型回"我要调 searchKnowledge，query=xxx"时，框架按名字找到这个方法，反射调用
 *     ③ 把返回值当成"工具结果"喂回模型，模型再决定：继续调、还是给最终回答
 *   和老朋友对照：@Service 是告诉 Spring"这个类交给你创建"；@Tool 是告诉 LangChain4j"这个方法告诉模型"。
 *
 * 返回值是 String：模型只认文字，所以要把命中的块拼成文字给它。拼法在 RagService.formatMatches，
 * 和 v1 buildPrompt 拼卷面用的是同一段（2026-12-14 抽出来的，之前两处各写了一遍）。
 *
 * ─── 为什么 username 不是工具参数 ───
 * 模型填的参数不可信（可能编，也可能被文档里的恶意指令带偏）。权限要在工具内部用服务端记下的
 * 当前用户来过滤，不能让模型自己说"我是谁"（八股 #34 最后一条）。所以 username 由 AgentService
 * 创建这个对象时从令牌里取好，存在成员变量里，模型看不见也改不了。
 */
public class KnowledgeBaseTools {

    private final RagService ragService;
    private final String username;      // 当前用户，服务端定，不从模型来

    public KnowledgeBaseTools(RagService ragService, String username) {
        this.ragService = ragService;
        this.username = username;
    }

    // 手写完成（2026-12-14）。
    // 这行日志是工具这一侧唯一能看见"模型到底传了什么"的地方；循环那一侧的日志在 AgentLoop 里。
    @Tool("在用户上传的知识库里按关键词搜索资料。问题涉及已上传文档的内容时先调用；一次没搜到可以换关键词再搜。")
    public String searchKnowledge(String query) {
        List<EmbeddingMatch<TextSegment>> matches = ragService.search(query, username);
        System.out.println("[tool] searchKnowledge query=" + query + " → " + matches.size() + " 条");
        if (matches.isEmpty()) return "知识库里没有找到相关内容，可以换一个关键词再搜一次。";
        return RagService.formatMatches(matches);
    }
}
