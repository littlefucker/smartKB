package com.smartkb.agent;

import com.smartkb.service.RagService;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.service.AiServices;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/*
 * ═══ AgentService —— v2 问答入口：把模型和工具接起来 ═══
 *
 * 和 v1 RagService.ask 的区别就一句话：v1 是代码决定"先检索再回答"，v2 是模型自己决定。
 *
 * ask（现在的接口走这个）：循环是手写的 AgentLoop，步数上限从 yml 的 smartkb.agent.max-steps 来。
 * askWithFramework（没有接口指向它）：第 1 步的 AiServices 版，留着和手写版对照——
 *   同一个工具对象、同一段系统提示词，一个框架转圈、一个我们转圈。
 */
@Service
public class AgentService {

    private final ChatModel chatModel;
    private final RagService ragService;

    @Value("${smartkb.agent.max-steps}")
    private int maxSteps;

    public AgentService(ChatModel chatModel, RagService ragService) {
        this.chatModel = chatModel;
        this.ragService = ragService;
    }

    /** v2 问答：模型自己决定要不要检索、搜几次；最多转 maxSteps 圈 */
    public String ask(String question, String username) {
        KnowledgeBaseTools tools = new KnowledgeBaseTools(ragService, username);      // 身份照旧装进工具对象
        AgentLoop loop = new AgentLoop(chatModel, maxSteps, tools);                   // 工具表从它身上扫出来
        return loop.run(KnowledgeAssistant.SYSTEM_MESSAGE, question);
    }

    /** 第 1 步的框架版，没有接口指向它，只做对照 */
    public String askWithFramework(String question, String username) {
        KnowledgeBaseTools tools = new KnowledgeBaseTools(ragService, username);
        KnowledgeAssistant assistant = AiServices.builder(KnowledgeAssistant.class)
                .chatModel(chatModel)
                .tools(tools)
                .build();
        return assistant.ask(question);
    }
}
