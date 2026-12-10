# SmartKB

一个要登录的知识库问答服务。上传文档，提问的时候只在自己的文档里找资料，让大模型照着资料回答；找不到就直说找不到，不让它编。

从零自己写的，后端 Spring Boot + Spring Security + LangChain4j，模型用智谱的 glm-4-flash 和 embedding-3。

## 能做什么

- 注册、登录，登录成功发一个 24 小时有效的 JWT
- 上传 txt / md：切块（一块约 300 字，相邻重叠 50 字）、向量化、入库，MySQL 里记一笔元数据
- 提问：问题先向量化，只在**当前用户自己上传的**文本块里检索，取相关度最高的 4 块（低于 0.6 的不要），拼进提示词让模型回答
- 一块都没命中：直接返回"知识库里没有找到相关内容"，不调模型，省 token
- 智谱那边出错（余额不足、限流之类）：返回 502，把原因带出来
- 不带令牌访问上传、提问接口：401

## 接口

| 接口 | 要令牌 | 说明 |
|---|---|---|
| `POST /api/auth/register` | 不要 | 注册，参数 `username`、`password` |
| `POST /api/auth/login` | 不要 | 登录，返回 `{"token": "..."}` |
| `GET /api/auth/check` | 不要 | 传令牌，返回它属于谁（调试用） |
| `POST /api/doc/upload` | 要 | 上传文档，字段名 `file` |
| `GET /api/chat` | 要 | 提问，参数 `question` |

## 技术栈

| 部分 | 用了什么 |
|---|---|
| 框架 | Spring Boot 3.5.4，Java 17 |
| 登录鉴权 | Spring Security，JWT 用 jjwt 0.11.5 |
| 数据库 | Spring Data JPA + MySQL，存用户和文档元数据 |
| 大模型 | LangChain4j 1.22.0，用 open-ai 模块接智谱的兼容端点 |
| 向量库 | LangChain4j 自带的 InMemoryEmbeddingStore，用 serializeToFile 落盘 |

## 跑起来

1. 建库（表不用建，`ddl-auto: update` 会自己建）：

   ```sql
   CREATE DATABASE smartkb DEFAULT CHARACTER SET utf8mb4;
   ```

2. 配三个环境变量。Windows 用 `setx 名字 "值"`，配完要把 IDEA 完全关掉重开才生效：

   ```
   ZHIPU_API_KEY         智谱的 key
   SMARTKB_DB_PASSWORD   MySQL 密码
   SMARTKB_JWT_SECRET    令牌签名密钥，随便一串至少 32 个字符
   ```

   yml 里只写 `${ZHIPU_API_KEY}` 这种占位符，没给默认值。少配一个就启动失败，报 `Could not resolve placeholder`，不会带着假 key 跑起来。

3. `application.yml` 里的 `smartkb.store-path` 改成本地路径（向量库落盘的 json 文件，目录要先建好）。

4. 运行 `SmartKbApplication`，端口 8090。

5. 试一遍（PowerShell 里 `curl` 是别名，要写成 `curl.exe`）：

   ```bash
   curl -X POST -d "username=xiaocai&password=123456" http://localhost:8090/api/auth/register
   curl -X POST -d "username=xiaocai&password=123456" http://localhost:8090/api/auth/login
   # 拿到 token 之后
   curl -F "file=@笔记.txt" -H "Authorization: Bearer $token" http://localhost:8090/api/doc/upload
   curl -G --data-urlencode "question=切块策略为什么影响检索质量" -H "Authorization: Bearer $token" http://localhost:8090/api/chat
   ```

## 几个决定

**为什么用 JWT 不用 Session。** 登录状态写在令牌里，服务端什么都不用存，重启、换机器都不受影响。代价是令牌过期之前作废不了，所以有效期只给 24 小时。

**为什么用一个过滤器统一检查令牌。** 不用在每个接口里重复写取令牌、验令牌、读用户名。`JwtAuthFilter` 验完把身份登记给 Spring Security，哪些接口要登录由 `SecurityConfig` 的规则决定，Controller 要用户名就从方法参数 `Authentication auth` 里拿。

**为什么按用户隔离放在检索这一步。** 上传时给每个文本块打上 `owner` 标签，检索时加一个过滤条件 `metadataKey("owner").isEqualTo(当前用户)`。向量库不用按用户拆成多份。

**为什么密钥放环境变量。** yml 要进仓库，key 不能跟着进去。只把三个值挪出去，yml 本身照常提交，别人能看懂项目怎么配。

## 踩过的坑

- **模型报错，用户看到的却是 401"请先登录"。** 智谱接口报错后异常一路抛到 Spring Security，Spring Boot 把请求转到 `/error` 生成错误响应，这次内部跳转没带登录身份，就被规则拦成了 401。修法是用 `@RestControllerAdvice` 接住 `LangChain4jException` 返回 502，再放行 ERROR 类型的内部跳转。教训：401 不一定是登录的问题，先看服务端日志。
- **`wc -c` 数出 1314 字，切块只切出 2 块。** 差点冤枉自己的切块算法。`wc -c` 数的是字节，`String.length()` 数的是字符，UTF-8 一个汉字 3 字节，文档其实只有 458 字符，2 块是对的。
- **LangChain4j 1.22 里按元数据过滤叫 `metadataKey`**，老版本叫 `metadata`。写之前用 javap 拆 jar 核对了一遍。

## 已知的不足

- 只支持 txt 和 md，PDF、Word 没做
- 同一份文档重复上传会入库两份
- 向量库在内存里，靠一个 json 文件落盘，数据量大了得换 ES 或专门的向量库
- 上传和提问都是同步处理，没有异步队列

## 目录

```
src/main/java/com/smartkb
├── config/        SecurityConfig（接口规则）、JwtAuthFilter（验令牌、登记身份）
├── controller/    AuthController、DocumentController、ChatController、ApiExceptionHandler
├── service/       AuthService、JwtService、DocumentService、Chunker、RagService
├── entity/        UserEntity、DocumentEntity
└── repository/    UserRepository、DocumentRepository
docs/              PROJECT-GUIDE.md（项目导读）、DEVLOG.md（决定和排查过程）
```

一次请求怎么走、容易忘的知识点在 `docs/PROJECT-GUIDE.md`；每个"为什么"和排查过程在 `docs/DEVLOG.md`。
