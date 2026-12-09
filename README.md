# cURL2Java

基于 **Spring Boot 3.5 + JDK 25 + Gradle 9** 开发的 cURL 自动转 Java 接口调用代码工具，提供 **REST API** 与内置 **Web 可视化工作台**，支持四种主流 Java HTTP 客户端代码生成、自动参数/DTO 封装、详细中文注释以及**三层转换准确性校验（内存编译 + 语义比对 + 本地回环抓包）**。

---

## 一、核心特性

1. **多客户端代码风格自由切换**
   - `JDK_HTTP_CLIENT`：JDK 标准库 `java.net.http.HttpClient`（**零第三方依赖**，内置无依赖 JSON 序列化）
   - `SPRING_REST_CLIENT`：Spring Boot 3.2+ 推荐同步流畅客户端 `RestClient`
   - `OKHTTP3`：Square `OkHttp3`
   - `SPRING_HTTP_EXCHANGE`：Spring 6 声明式 HTTP 接口（`@HttpExchange` + `HttpServiceProxyFactory` 配置类）
2. **参数封装与强类型 DTO 建模**
   - 开启 `encapsulateParams=true` 后自动生成 `<ClassName>Request` 参数封装 `record`（含 `defaults()` 静态工厂，一键复用原始参数或按需覆盖）
   - 若请求体为 JSON 对象，自动推导强类型嵌套 `<ClassName>Payload` `record`（含 `@JsonProperty` 或零依赖 `toJson()`）
3. **三层准确性实测校验**
   - **Layer 1 · `STATIC_COMPILE`**：调用 JDK 25 内置 `javax.tools.JavaCompiler`（`javac`）对全部生成 `.java` 文件执行内存编译
   - **Layer 2 · `SEMANTIC_DIFF`**：将生成源码与 `CurlRequestSpec` 中间表示逐项比对（方法、URL/路径、Query、Header、Cookie、Auth、Body）
   - **Layer 3 · `LIVE_LOOPBACK`**：将内存编译产出的字节码加载到隔离 `ClassLoader`，启动本地随机端口回环 `HttpServer`，**真实执行生成的 Java 客户端代码**并抓包比对实际发出的 HTTP 请求报文（含 JSON 语义树等价比对）
4. **零外部 CDN 的内置 Web UI**
   - 启动后直接访问 `http://localhost:8080/` 即可粘贴 cURL、切换示例、查看多文件生成代码与实时三层校验报告

---

## 二、输入与输出数据结构

### 1. 输入：`ConvertRequest` (`POST /api/v1/convert`)

| 字段 | 类型 | 必填 | 默认值 | 说明 |
| --- | --- | --- | --- | --- |
| `curl` | `String` | 是 | - | 原始 cURL 命令文本（支持多行续行） |
| `clientType` | `ClientType` | 否 | `JDK_HTTP_CLIENT` | 目标客户端：`JDK_HTTP_CLIENT` / `SPRING_REST_CLIENT` / `OKHTTP3` / `SPRING_HTTP_EXCHANGE` |
| `packageName` | `String` | 否 | `com.example.client` | 生成代码包名 |
| `className` | `String` | 否 | 自动推导 | 主类名或接口名（大驼峰） |
| `methodName` | `String` | 否 | 自动推导 | 主方法名（小驼峰） |
| `includeComments` | `Boolean` | 否 | `true` | 是否生成中文 Javadoc 与行内注释 |
| `encapsulateParams` | `Boolean` | 否 | `true` | 是否生成 Request/Payload Record 参数封装 |
| `verify` | `Boolean` | 否 | `true` | 是否执行三层准确性校验 |

### 2. 中间表示（IR）：`CurlRequestSpec` (`POST /api/v1/parse`)

包含：`rawCurl`、`method`、`fullUrl`、`baseUrl`、`scheme`、`host`、`port`、`path`、`queryParams`（`List<KeyValue>`，保留顺序且允许同名多值）、`headers`、`cookies`、`auth`（`AuthInfo`）、`body`（`RequestBodyInfo`）、`options`（`RequestOptions`）、`warnings`、`ignoredFlags`。

### 3. 输出：`ConvertResponse`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `clientType` | `ClientType` | 实际生成的客户端类型 |
| `packageName` / `className` / `methodName` | `String` | 最终包名、主类名、主方法名 |
| `primaryCode` | `String` | 主 Java 源文件代码 |
| `files` | `List<GeneratedFile>` | 生成的全部源文件列表（含 `CLIENT` / `INTERFACE` / `CONFIG` / `DTO` 角色） |
| `requiredDependencies` | `List<String>` | 所需 Gradle 依赖提示 |
| `parsedSpec` | `CurlRequestSpec` | 结构化解析中间表示 |
| `verification` | `VerificationReport` | 三层校验汇总（`overallPassed` / `compilePassed` / `semanticPassed` / `loopbackPassed` / `checks`） |

---

## 三、支持的 cURL 语法范围

| 维度 | 支持语法 |
| --- | --- |
| **Shell 方言与词法** | POSIX Bash/Zsh（`\` 续行、单引号 `'...'`、双引号 `"..."`）、ANSI-C 引号（`$'...'`）、Windows CMD（`^` 续行与 `^"` 转义）、组合短参数（如 `-sSL`、`-XPOST`）、`--opt=val` 写法 |
| **HTTP 方法** | `-X` / `--request`、`-I` / `--head`、`-G` / `--get`、未指定时根据是否存在请求体自动推导 `POST` / `GET` |
| **URL 与查询参数** | 位置参数 URL、`--url`、URL 内嵌查询串（支持同名多值）、`-G` 自动将 `-d` / `--data-urlencode` 转为 Query 参数、URL 内嵌 `user:pass@host` |
| **请求头与 Cookie** | `-H` / `--header`（含空头 `Header;`）、`-A` / `--user-agent`、`-e` / `--referer`、`-b` / `--cookie` 及 `Cookie:` 请求头自动归集 |
| **请求体** | `-d` / `--data` / `--data-ascii`、`--data-raw`、`--data-binary`、`--data-urlencode`、`--json`、`-F` / `--form` / `--form-string`（支持文本、`@file`、`;type=`、`;filename=`）、`@filepath` 二进制文件体 |
| **认证信息** | `-u` / `--user`（`--basic` / `--digest` / `--ntlm`）、`Authorization: Basic`（自动 Base64 解码）、`Authorization: Bearer`、常见 API Key 请求头（`X-API-Key` 等）、API Key 查询参数、自定义 Scheme |
| **网络控制选项** | `-k` / `--insecure`、`-L` / `--location`、`--compressed`、`--connect-timeout`、`-m` / `--max-time`、`-x` / `--proxy`、`-U` / `--proxy-user`、`--http1.1` / `--http2` / `--http3` |
| **终端展示类选项** | `-s` / `-S` / `-v` / `-i` / `-f` / `-o` / `-O` / `-w` / `-c` 等自动安全忽略并记录到 `ignoredFlags` |

---

## 四、快速构建与运行

环境要求：**JDK 25**（Gradle Wrapper 已内置，无需提前安装 Gradle）。

```powershell
# 运行全量测试并打包可执行 Spring Boot JAR
.\gradlew.bat clean test bootJar

# 直接启动服务
.\gradlew.bat bootRun

# 或运行打包后的可执行 JAR
java -jar build\libs\curl2Java-1.0.0.jar
```

启动后访问：
- Web 工作台：`http://localhost:8080/`
- 转换接口：`POST http://localhost:8080/api/v1/convert`
- 解析接口：`POST http://localhost:8080/api/v1/parse`
- 能力清单：`GET http://localhost:8080/api/v1/capabilities`
