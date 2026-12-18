package com.smartkb.agent;

import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.agent.tool.ToolSpecifications;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.service.tool.DefaultToolExecutor;
import dev.langchain4j.service.tool.ToolExecutor;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/*
 * ═══ AgentLoop —— 手写的工具调用循环（v2 第 2 步的核心，手写部分在这）═══
 *
 * 第 1 步用 AiServices：一行 ask 进去，一段文字出来，中间转了几圈看不见、也拦不住。
 * 这一步把那个圈拿出来自己写。它干的事和框架一模一样，区别是每转一圈都过我们的手：
 * 步数上限、每一步的日志、工具出错怎么办，都成了我们代码里的 if。
 *
 * ─── 新角色登场 ───
 *
 * ChatMessage 的四种（消息列表里的四种角色，每个都是 messages 里的一条）：
 *   SystemMessage.from("…")                       系统提示词（= 第 1 步的 @SystemMessage）
 *   UserMessage.from("…")                         用户说的话
 *   AiMessage                                     模型说的话：要么是一段文字（text()），要么是"我要调工具"（toolExecutionRequests()）
 *   ToolExecutionResultMessage.from(请求, 结果)    工具的返回，对着它回应的那次调用（请求里带 id，模型靠 id 对上号）
 * ChatRequest：发出去的东西 = 消息列表 + 工具定义。ChatResponse.aiMessage() = 模型这一轮说的话。
 *
 * 对照第 1 步：AiServices 在背后维护的就是这个 List<ChatMessage>，每转一圈往里追加 AiMessage 和
 * ToolExecutionResultMessage。八股 #45"短期记忆就是 messages 数组"——它不在模型里，在这个 list 里。
 *
 * ─── 工具表是怎么来的 ───
 * 构造器扫一遍传进来的对象，把标了 @Tool 的方法登记成两样东西：
 *   ToolSpecification  给模型看的：名字、描述、参数的 JSON Schema（#1：模型靠它决定调谁）
 *   ToolExecutor       我们用的：按名字反射调用那个方法（框架的 DefaultToolExecutor 替我们做了反射和参数解析）
 * 这就是八股里说的 ToolRegistry。
 */
public class AgentLoop {

    private final ChatModel chatModel;
    private final int maxSteps;                                            // 硬上限：转够这么多圈还没回答就强制停
    private final List<ToolSpecification> toolSpecs = new ArrayList<>();
    private final Map<String, ToolExecutor> executors = new HashMap<>();

    public AgentLoop(ChatModel chatModel, int maxSteps, Object... toolsWithMethods) {
        this.chatModel = chatModel;
        this.maxSteps = maxSteps;
        for (Object tools : toolsWithMethods) {
            for (Method method : tools.getClass().getDeclaredMethods()) {
                if (method.isAnnotationPresent(Tool.class)) {                          // 只收标了 @Tool 的方法
                    ToolSpecification spec = ToolSpecifications.toolSpecificationFrom(method);
                    toolSpecs.add(spec);
                    executors.put(spec.name(), new DefaultToolExecutor(tools, method));
                }
            }
        }
    }

    /** 跑完一次对话：返回模型最终的文字回答 */
    public String run(String systemMessage, String question) {
        // ① 消息列表：一个请求一份，从空开始（这个请求的"短期记忆"就是它）
        List<ChatMessage> messages = new ArrayList<>();
        messages.add(SystemMessage.from(systemMessage));
        messages.add(UserMessage.from(question));
        for(int step=1;step<=maxSteps;step++){
            System.out.println("[loop]第"+step+"步：调模型，带着"+messages.size()+"条消息");
            ChatRequest request=ChatRequest.builder().messages(messages).toolSpecifications(toolSpecs).build();
            AiMessage ai=chatModel.chat(request).aiMessage();
            messages.add(ai);
            if(!ai.hasToolExecutionRequests()){return ai.text();}
            for(ToolExecutionRequest call:ai.toolExecutionRequests()){
                String result=executeTool(call);
                messages.add(ToolExecutionResultMessage.from(call,result));
            }
        }
        // 循环走完还没 return：说明转够了 maxSteps 圈模型都没给出最终回答
        return "已达到最大执行次数"+maxSteps+"次，强制停止";
    }

    /** 执行一次工具调用：不管出什么错，都回给模型一句话，让它下一轮自己改（#27 工具失败、#283 工具幻觉） */
    private String executeTool(ToolExecutionRequest call) {
        ToolExecutor executor = executors.get(call.name());
        if (executor == null) {                                           // 模型编了一个不存在的工具名
            System.out.println("[loop] 工具不存在：" + call.name());
            return "没有名为 " + call.name() + " 的工具。可用工具：" + executors.keySet();
        }
        long start = System.currentTimeMillis();
        try {
            String result = executor.execute(call, null);               // 第二个参数是 memoryId，我们没有多会话，给 null
            System.out.println("[loop] 工具 " + call.name() + " 参数=" + call.arguments()
                    + " → " + result.length() + " 字，" + (System.currentTimeMillis() - start) + "ms");
            return result;
        } catch (Exception e) {                                           // 工具炸了：把原因告诉模型，而不是让整个请求 500
            System.out.println("[loop] 工具出错：" + e);
            return "工具执行出错：" + e.getMessage() + "。请检查参数后重试，或换个办法。";
        }
    }
}
