package com.smartkb.agent;

import dev.langchain4j.service.SystemMessage;

/*
 * ═══ KnowledgeAssistant —— 一个"只声明、不实现"的助手接口（v2 第 1 步用的框架版）═══
 *
 * ─── 新角色登场 ───
 * AiServices（LangChain4j）：你只写接口，不写实现类。框架在运行时用"动态代理"造一个实现对象——
 * 平时是"接口 + 写实现类 + new"，这里中间两步由框架代劳（Day29 讲的面向接口编程，这是它的极致版）。
 * 这个代理对象干的事，是 v1 RagService.ask 里 chatModel.chat 那一步的升级版：
 *   组装消息（系统提示词 + 工具定义 + 用户问题）→ 调模型 → 模型要调工具就执行、把结果追加进消息
 *   → 再调模型 → …… → 模型给出文字，作为 ask 的返回值
 * 这个"调模型 → 执行工具 → 再调模型"的转圈就是 ReAct 循环（八股 #10）。
 *
 * 2026-12-14 起这个接口不再接任何接口：/api/agent/chat 改走 AgentLoop（第 2 步，循环自己写）。
 * 它留在 AgentService.askWithFramework 里当对照：同一个工具、同一段系统提示词，一个框架转圈、一个我们转圈。
 *
 * @SystemMessage：标在接口上，就是这个助手的人设和规矩，每次请求都放在消息列表第一条。
 * 文字存在下面的常量里，手写循环那边用的是同一个常量。
 *
 * 系统提示词里"最多搜索两次"是给模型的软约束——模型可能不听。框架版的循环没有步数硬上限，
 * 这是它被换成手写循环的直接原因之一（八股 #13 为什么手搓）。
 */
public interface KnowledgeAssistant {

    String SYSTEM_MESSAGE = """
            你是一个知识库助手。回答用户问题前，先用工具在知识库里搜索资料，只根据搜到的资料回答；
            资料里没有的，如实说不知道。最多搜索两次，两次都搜不到就直接告诉用户没找到，不要再搜。
            回答里注明资料来自哪个文件。
            """;

    @SystemMessage(SYSTEM_MESSAGE)
    String ask(String question);
}
