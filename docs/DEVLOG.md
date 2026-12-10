# SmartKB 开发日志

> 面试素材库：每个"为什么"和"踩坑"都记在这，面试前过一遍就是你的项目故事。

## 2026-11-02 v1 开工：项目骨架

### 决策记录（面试讲这个）

- **为什么用 LangChain4j 不自己写 HTTP 调大模型**：自己写要拼几百行（请求体、鉴权头、重试、错误处理），LangChain4j 六行等价——框架选型时"少写代码 = 少维护 = 少 bug"。
- **为什么 v1 用文件持久化而不是 ES**：InMemoryEmbeddingStore.serializeToFile 一行搞定，先把主链路跑通；v3 换 ES 时接口不变（EmbeddingStore 是接口，Day29 面向接口编程的实战收益）。
- **为什么 v1 同步处理而不是 Kafka**：上传→切块→向量化在 v1 是秒级操作，引入 MQ 是过度设计；v3 文档量上来再加异步。
- **为什么切块要 overlap（重叠）**：固定切块会把句子拦腰截断，边缘信息残缺导致检索漏召回；相邻块重叠 50 字，边界句子在两个块里都有完整版本。

### v1 范围

做：上传 txt/md、切块、向量化、文件持久化、检索、问答、JWT 登录、用户隔离
不做：微信支付、邀请码、管理后台、多租户（运营功能，和问答本身无关）
后置：限流（v2）、SSE 流式（v2）、Kafka（v3）、ES 混合检索（v3）

### 环境

- SpringBoot 3.5.4 + Java 17（starter 要求 3.4+，Day42 踩过 3.2.8 缺类坑）
- MySQL 新库：`CREATE DATABASE smartkb DEFAULT CHARACTER SET utf8mb4;`
- 端口 8090

### 待办

- [x] 第2步：文档上传 + 切块入库（2026-11-09 通关）
- [x] 第3步：检索 + 问答（2026-12-01 验收）
- [x] 第4步：登录 + 用户隔离（2026-12-08 完成，见 2026-12-06 和 12-08 两节）

## 2026-11-09 第2步通关 + 两个排查案例（面试故事素材）

### 案例1：字节数 vs 字符数（差点冤枉自己的算法）

**现象**：1314 字的文档只切出 2 块，疑似切块 bug。
**排查**：`wc -c` 数的是**字节**（UTF-8 汉字 3 字节/个），`String.length()` 数的是**字符**——文档实际 458 字符。458/300+尾块 = 正好 2 块，算法无 bug。
**教训**：中文文本处理，先问自己"这个长度是字节还是字符"——编码是老朋友了，但在新场景（文件大小/向量维度/DB 字段长度）会换马甲出现。

### 案例2：curl 传中文文件名乱码（已知问题，v1 不修）

**现象**：curl -F 上传"RAG学习笔记.txt"，文件名入库乱码。
**根因**：Git Bash 的 multipart 文件名编码 vs 服务端解析编码不一致，乱码在进入 Java 代码前就产生。
**决策**：真实用户走前端浏览器（会正确声明 UTF-8），curl 是开发期工具。记档不修，英文文件名测试可验证。真实项目这个该修（multipart character filter）。

### 重复上传特性（第4步解决）

同一文档上传两遍会入库两份（entries 0/2、1/3 重复）。单用户 v1 无害；第4步按用户+文件名去重。

## 2026-12-06 第3步通关、第4步（上）注册登录

### 进度

- 第3步（问答）2026-12-01 验收通过：问"切块策略为什么影响检索质量"，模型基于已上传的笔记作答。
- 第4步拆成两半：上半是注册、登录、发令牌（本次）；下半是请求带令牌才能访问，并且每个用户只能检索自己的文档。
- 上半新增的文件：`entity/UserEntity`、`repository/UserRepository`、`service/JwtService`、`service/AuthService`、`controller/AuthController`；`SecurityConfig` 加了密码加密器，`application.yml` 加了 `smartkb.jwt.*`。

### 决策记录（面试讲这个）

- **密码为什么存密文**：注册时用 BCrypt 把密码变成密文再入库。BCrypt 不可逆，数据库泄露也推不回原文。登录时用 `matches(原文, 密文)` 比对。
- **为什么用 JWT 而不是 Session**：登录状态写在令牌里，服务端不用存。代价是令牌过期之前没法作废，所以有效期不能设得太长（这里 24 小时）。
- **令牌的三段**：头部.内容.签名。内容谁都能读，所以不放密码；签名用密钥算出来，内容改一个字签名就对不上。
- **密钥放在配置里，不写死在代码里**（`smartkb.jwt.secret`，至少 32 个字符）。以后进代码仓库时要把它移到环境变量或不入库的本地配置。（2026-12-10 已挪到环境变量，见那一节）

### 排查记录

- PowerShell 5.1 里 `curl` 是 `Invoke-WebRequest` 的别名，`-G` 会报"找不到与参数名称 G 匹配的参数"。要写全 `curl.exe`。

### 待做

- [x] 用户手写 `AuthService.register`（2026-12-07。第一次漏了 `save`：注册一直显示"注册成功"，登录却报"用户名或密码错误"。原因是用户没写进表，查重永远不触发。一个原因，两个现象）
- [x] 验证令牌（2026-12-07）：正确的令牌能查回用户名；改掉末尾两个字符后返回"令牌无效"
上述三条待办已移到下面这一节。

## 2026-12-08 第4步下半：令牌保护 + 用户隔离

### 进度

- 上传、提问必须带令牌，不带返回 401"请先登录"；`/api/auth/**` 不用登录。
- 每个文本块记录上传者（`owner`），检索时只在自己的块里找。
- 启动日志里 Spring 自动生成的开发密码警告已消失（`application.yml` 里关掉了 `UserDetailsServiceAutoConfiguration`）。
- `PROJECT-GUIDE.md` 已按现状重写。
- `JwtAuthFilter.extractToken` 已手写完成（2026-12-08。第一版有两处错：用 `!=` 比较字符串内容，并把 `substring(6)` 当成了"前 6 个字符"；改用 `equals` 和 `substring(0, 6)` 后 8 种输入全部正确）。
- 待办：旧数据登录后重新上传。（12-08 已重新上传；12-10 清掉了旧的 4 条向量）

### 新增和改动

- 新增 `config/JwtAuthFilter`（检查令牌、登记身份）、`controller/ApiExceptionHandler`（模型服务出错时返回 502）。
- `SecurityConfig`：放行 `/api/auth/**`，其余要求已登录；登记过滤器；未登录返回 401。
- `DocumentEntity` 加了 `owner` 列；`DocumentService.ingest` 多一个 `username` 参数，给每块打上 `owner` 标签；`RagService.ask` 检索时按 `owner` 过滤；两个 Controller 方法多一个 `Authentication auth` 参数。

### 决策记录（面试讲这个）

- **令牌放在请求头 `Authorization: Bearer <token>`，不放网址**：网址会被记进浏览器历史和服务器访问日志，令牌会泄露。
- **用一个过滤器统一检查令牌**：不在每个接口里重复写检查代码。过滤器读出用户名后登记给 Spring Security，规则判断和 Controller 取用户名都用这份登记。
- **按用户隔离放在检索这一步**：上传时给每块打 `owner` 标签，检索时加过滤条件。向量库不用拆成多份。
- **服务端不存会话（STATELESS）**：登录状态全在令牌里，程序重启、多台服务器都不受影响。

### 排查记录

- **模型服务出错时，用户看到的是 401"请先登录"**（2026-12-08 实测）。过程：向量化接口报错，异常一路抛到 Spring Security；Spring Boot 把请求转到 `/error` 生成错误响应；这次内部跳转没带登录身份，被规则拦成 401。修了两处：
  1. `ApiExceptionHandler` 接住 `LangChain4jException`，返回 502 和智谱给的原始原因。
  2. `SecurityConfig` 放行 ERROR 类型的内部跳转（`dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()`），其他没预料的异常恢复成正常的 500。

  教训：**"请先登录"不一定是登录问题**，排查时先看服务端日志里的异常。
- **智谱向量化接口再次返回 1113（余额不足或无可用资源包）**，和 10 月那次是同一个错误。当天的表现是先时好时坏，后来持续失败。需要去智谱控制台确认余额。
- LangChain4j 1.22 里按元数据过滤的方法是 `MetadataFilterBuilder.metadataKey("owner").isEqualTo(x)`，旧版本里叫 `metadata(...)`。写之前用 javap 核对过。
- 用别人的用户名提问时，有时看到的是大模型回答"不知道"，而不是"知识库里没有找到相关内容"。原因是自己上传的块只要相关度过线也会被检索出来，大模型照着这些资料回答。没有读到别人的内容。

## 2026-12-10 收尾①：密钥挪出配置文件

### 进度

- `application.yml` 里的三个值（智谱 key、MySQL 密码、JWT 签名密钥）换成 `${名字}` 占位符，值存在操作系统环境变量里。
- 新建 `.gitignore`：`target/`、`.idea/`、`data/`、`*.log` 不进仓库。
- v1 代码全部过完一遍（令牌过滤器、`Authentication auth` 参数、按用户过滤、统一异常处理）。
- 推上 GitHub：https://github.com/littlefucker/smartKB（Public，main 分支）。
- 清掉向量库里 4 条没有 `owner` 的旧向量（登录前上传的）。用 LangChain4j 自己的 `InMemoryEmbeddingStore.fromFile` 加载清理后的文件验证过：共 2 条、按 owner 过滤正确。原文件备份在 `data/vector-store.json.bak`（不入库），确认无误后可删。

### 决策记录（面试讲这个）

- **为什么把密钥放环境变量，而不是把 yml 整个排除出仓库**：yml 里大部分内容（端口、模型名、检索参数）不是秘密，进仓库别人才看得懂项目怎么配；只把三个值挪出去，文件本身照常提交。
- **为什么不写默认值**：`${X:默认值}` 能让程序在忘配时也启动，但会带着假 key 跑到调用模型那一步才报错，排查绕远。不给默认值，忘配就启动失败，错误信息直接点名是哪个变量（fail fast）。
- **`setx` 只对新启动的程序生效**：配完要完全关掉 IDEA 重开，从开始菜单启动；从旧终端里启动的 IDEA 拿的还是旧环境。

### 排查记录

- 在临时副本里验证：不配环境变量 → `Could not resolve placeholder 'ZHIPU_API_KEY'`，启动失败；配了 → 正常启动，接口行为和原来一致。
- 清理向量库时用 Java 直接调库核对，拆 jar 发现三件事：`InMemoryEmbeddingStore` 的序列化用的是 Jackson（`loadCodec`），不是 Gson；`Embedding.from(...)` 只收 `float[]`；`minScore(...)` 收 `Double`，要写 `0.0` 不能写 `0`。
