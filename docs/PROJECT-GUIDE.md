# SmartKB 项目导读（忘了就翻这个）

> 最后更新：2026-12-17
> 配套：DEVLOG.md（决策记录，面试素材库）

## 一句话：这个项目是什么

一个需要登录的知识库问答服务：**上传文档，提问时在自己的文档里找资料，让大模型照着资料回答。**

## 一次请求是怎么走的

```
请求（请求头里带着令牌：Authorization: Bearer xxx）
  │
  ▼
JwtAuthFilter          验证令牌，读出用户名，登记"这是谁发的"
  │
  ▼
SecurityConfig 的规则    /api/auth/**    不用登录
                        其余接口         必须已登录，否则 401"请先登录"
  │
  ▼
Controller             收参数，拿到当前用户名（方法参数 Authentication auth）
  │
  ▼
Service                干活
```

## 两条业务流程

**上传**：`POST /api/doc/upload`

```
DocumentController.upload(file, auth)
  → DocumentService.ingest(file, 当前用户名)
      读出文本
      → Chunker.chunk        切块（每块约 300 字，相邻重叠 50 字）
      → 每块包成 TextSegment  标签：来自哪个文件、谁上传的（owner）
      → embedAll             每块变成向量
      → addAll               存进向量库，并写入 vector-store.json
      → MySQL documents 表记一笔
```

**问答**：`GET /api/chat?question=xxx`

```
ChatController.chat(question, auth)
  → RagService.ask(question, 当前用户名)
      问题变成向量
      → search               只在"上传者 = 当前用户"的块里找，最多 4 块，相关度不低于 0.6
      → 一块都没找到           直接返回"知识库里没有找到相关内容"，不调用大模型
      → buildPrompt          把找到的块和问题拼成提示词
      → chat                 大模型照资料回答
```

**v2 问答（2026-12-11 开工）**：`GET /api/agent/chat?question=xxx`——模型自己决定查不查、搜几次

```
ChatController.agentChat(question, auth)
  → AgentService.ask(question, 当前用户名)
      new KnowledgeBaseTools(ragService, 当前用户名)     工具对象带着"是谁"，权限不放模型手里
      AiServices.builder(KnowledgeAssistant.class)
          .chatModel(模型).tools(工具).build()           按接口造一个代理对象（不写实现类）
      assistant.ask(question)                            转圈发生在代理对象内部：
          ① 组消息：系统提示词 + 工具定义（searchKnowledge 的名字、描述、参数）+ 用户问题 → 发给模型
          ② 模型回"调 searchKnowledge(query=…)"            它决定要用工具
          ③ 框架执行工具 → 结果作为工具消息追加进消息列表    只在当前用户的块里找
          ④ 回到 ① 再发给模型 …… 直到模型回文字，作为 ask 的返回值
```

v1 和 v2 的区别就一句：v1 每一步由代码定（Workflow），v2 下一步由模型定（Agent）。两个接口并存，是为了同一个问题能对照两条链路。

**v2 第 2 步（2026-12-14 开工）：循环自己写。** 同一个接口改走 `AgentLoop`，上面的 AiServices 版留在 `AgentService.askWithFramework` 里当对照。

```
AgentService.ask(question, 当前用户名)
  → new KnowledgeBaseTools(ragService, 当前用户名)     工具对象不变
  → new AgentLoop(模型, max-steps, 工具对象)            构造器扫 @Tool 方法，登记"工具表"：
                                                        ToolSpecification（给模型看的）+ ToolExecutor（我们执行用的）
  → loop.run(系统提示词, question)
      messages = [系统提示词, 用户问题]                  短期记忆就是这个列表
      循环（最多 smartkb.agent.max-steps 圈）⭐手写：
        发请求（消息列表 + 工具定义）→ 收回 AiMessage → 追加进 messages
        没有工具调用 → 返回它的文字（最终回答）
        有 → executeTool 逐个执行（出错也回一句话给模型）→ 结果追加进 messages → 下一圈
      转够圈数还没回答 → 返回"已强制停止"
```

## 三个接口

| 接口 | 要不要令牌 | 作用 |
|---|---|---|
| `POST /api/auth/register` | 不要 | 注册，参数 `username`、`password` |
| `POST /api/auth/login` | 不要 | 登录，返回 `{"token": "..."}` |
| `GET /api/auth/check` | 不要 | 传入令牌，返回它属于谁（调试用） |
| `POST /api/doc/upload` | 要 | 上传文档，字段名 `file` |
| `GET /api/chat` | 要 | 提问，参数 `question`（v1 流水线） |
| `GET /api/agent/chat` | 要 | 提问，参数 `question`（v2，模型自己决定查不查、搜几次） |

令牌有效期 24 小时。签名密钥在环境变量 `SMARTKB_JWT_SECRET` 里，yml 里只写 `${SMARTKB_JWT_SECRET}`。

## 文件一览

| 包 | 文件 | 作用 |
|---|---|---|
| 根 | `SmartKbApplication` | 启动类 |
| `config` | `SecurityConfig` | 安全规则：哪些接口要登录、登记过滤器 |
| | `JwtAuthFilter` | 检查令牌、登记身份（`extractToken` 是手写的） |
| `controller` | `AuthController` | 注册、登录、查令牌 |
| | `DocumentController` | 上传 |
| | `ChatController` | 问答 |
| | `ApiExceptionHandler` | 调用大模型服务失败时，返回 502 和原因 |
| `service` | `AuthService` | 注册、登录（`register` 是手写的） |
| | `JwtService` | 制作令牌、从令牌读用户名 |
| | `Chunker` | 切块算法（手写的） |
| | `DocumentService` | 上传入库的总调度，保管向量库 |
| | `RagService` | 检索、拼提示词、调用大模型（`search` 是 v1 问答和 v2 工具共用的检索，`formatMatches` 是两边共用的拼法） |
| `agent` | `KnowledgeBaseTools` | 知识库工具：`searchKnowledge`，带 `@Tool`，模型能看见（手写的） |
| | `KnowledgeAssistant` | 第 1 步的框架版接口（AiServices），现在只做对照；系统提示词的常量 `SYSTEM_MESSAGE` 在这 |
| | `AgentLoop` | 手写的工具调用循环（`run` 里的循环是手写的）；构造器登记工具表，`executeTool` 管工具出错 |
| | `AgentService` | 接线：造工具对象和 `AgentLoop`，调 `run`；`askWithFramework` 是框架版对照 |
| `entity` | `UserEntity`、`DocumentEntity` | `users` 表、`documents` 表 |
| `repository` | `UserRepository`、`DocumentRepository` | 操作这两张表 |
| `resources` | `application.yml` | 端口、数据库、模型、各种参数。三个密钥不在这里，在环境变量里（见下面"读配置"） |
| 根 | `.gitignore` | 推 GitHub 时不进仓库的东西：编译产物、IDEA 工程文件、本地数据 |

分层的规矩：controller 只收发请求，service 干活，repository 碰数据库。

## 容易忘的知识点（写代码卡住时看这里）

**从 Spring 取对象（三行）**

```java
private final XxxService xxxService;                     // 成员变量
public 本类的构造器(XxxService xxxService) {              // 构造器参数
    this.xxxService = xxxService;                        // Spring 按类型把对象传进来
}
```

带 `@Service`、`@RestController` 的类由 Spring 创建和保管，这种对象叫 Bean。`@Bean` 方法的参数也按类型传入，返回值交给 Spring 保管。

**读配置**：yml 里的值是怎么进到 Java 变量里的。三个"名字"长得不一样，但只靠一处对上：

```yaml
smartkb:            # application.yml：缩进就是层级
  agent:
    max-steps: 6
```

```java
@Value("${smartkb.agent.max-steps}")   // AgentService.java
private int maxSteps;
```

1. yml 的缩进就是层级。`smartkb` → `agent` → `max-steps` 拍平成一条路径 `smartkb.agent.max-steps`，像文件夹路径。
2. `${...}` 是占位符，意思是"去配置里找这个 key，把值填进来"。key 要和拍平的路径一字不差。
3. 变量名 `maxSteps` 随便起，和查找无关，只是你的叫法。yml 里习惯用连字符（`max-steps`），Java 里习惯用驼峰（`maxSteps`），所以看着不一样。
4. 类型转换：yml 里写的都是文字（`6` 是字符串），按变量的类型转成 int。写成 `abc`，启动就报错。

同一个机制也用在 yml 内部：`password: ${SMARTKB_DB_PASSWORD}` 是在 yml 里写占位符。Spring 找 key 的时候，除了 application.yml 还会找操作系统的环境变量，所以同一个 `${}`，值可以来自 yml，也可以来自环境变量。

**`@Value` 只在 Spring 创建的对象上生效。** 注解本身什么都不干，干活的是 Spring：它创建一个 Bean 的时候，挨个看字段上有没有 `@Value`，有就去查、填进去。`AgentService` 是 `@Service`，Spring 创建的，所以它的 `@Value` 生效。`AgentLoop` 是我们在 `ask` 里 `new` 出来的，Spring 根本不知道有这个对象，不会去处理它——在它里面写 `@Value` 不报错，但值一直是 int 的默认值 0。所以 `AgentLoop`、`KnowledgeBaseTools` 要用的东西都从构造器参数传。同一条根因的另一个著名症状：`@Transactional` 在同一个类内部自己调自己时不生效。

**密钥不进仓库**：yml 里写 `${ZHIPU_API_KEY}`，意思是"去环境变量里取"。启动前要配三个环境变量（Windows：`setx 名字 "值"`，配完要完全重开 IDEA）：`ZHIPU_API_KEY`、`SMARTKB_DB_PASSWORD`、`SMARTKB_JWT_SECRET`。没配的话启动失败，报 `Could not resolve placeholder 'XXX'`——看到这句就是环境变量没配，或者 IDEA 没重开。

**类和表**：`@Entity` 的类对应一张表，`save` 写入，方法名里带 `findBy...`、`existsBy...` 的方法由 Spring 自动生成查询。

**声明变量和创建对象是两件事**：`new` 才是创建；从方法返回值、从 Spring 传进来的对象，直接存进变量就行。

**外面套了一层的返回值**：`.content()`、`.orElse(null)`、`.matches()` 都是把里面的东西取出来。

**出错时用 throw**：`throw new IllegalArgumentException("...")` 会被 `@ExceptionHandler` 接住，变成 400 加一句话。`return` 只是正常返回，状态码是 200。

**令牌（JWT）**：三段文字 `头部.内容.签名`。内容谁都能读；签名要用密钥才算得出，所以别人造不出有效令牌。

**在 PowerShell 里发请求**：要写 `curl.exe`，裸的 `curl` 是另一个命令的别名。

## 已知情况

- 登录功能之前上传的旧数据已清掉（2026-12-10，4 条没有 owner 的向量，谁都检索不到，留着只会误导）。`documents` 表里 11-09 的两行旧记录还在（owner 为空），不影响功能。
- 用 curl 上传中文文件名，存下来的文件名是乱码，文档内容不受影响。
- 同一份文档重复上传会重复入库。
- 智谱的向量化接口余额不足时，上传和提问会返回 502，原因写在返回内容里。

## 开发路线

- [x] 第 1 步 项目骨架
- [x] 第 2 步 上传、切块、入库
- [x] 第 3 步 检索、问答
- [x] 第 4 步（上）注册、登录、令牌
- [x] 第 4 步（下）令牌保护、按用户隔离（代码已完成并测试过）
- [x] 收尾 ① 密钥挪到环境变量（2026-12-10）
- [x] 收尾 ② 写 README（2026-12-10 初稿，自己再改一遍口吻）
- [x] 收尾 ③ 推 GitHub（2026-12-10，https://github.com/littlefucker/smartKB）
- [x] v2 第 1 步 Agentic RAG（2026-12-11 开工，12-14 跑通：`searchKnowledge` 手写完成，两条链路对照正常）
- [x] v2 第 2 步 手写工具循环（2026-12-14 开工，12-17 循环手写完成，12-18 跑通：模型调用 2 次、消息 2 条 → 4 条）
- [ ] v2 第 3 步 MCP
- [ ] 之后可以考虑：流式输出、混合检索、查询改写
