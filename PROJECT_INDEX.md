# curl2Java 项目索引

> 更新时间：2026-12-09  
> 项目定位：cURL 转 Java 接口代码工具，支持多 HTTP 客户端代码生成、强类型参数/DTO 封装与多层准确性校验模型。

---

## 1. 项目概览

| 项目属性 | 配置值 | 来源文件 |
| --- | --- | --- |
| 项目名称 | `curl2Java` | [`settings.gradle`](settings.gradle) |
| Group / Version | `com.curl2java` / `1.0.0` | [`build.gradle`](build.gradle) |
| Java 版本 | Java 25 (Gradle Toolchain) | [`build.gradle`](build.gradle) |
| 框架 | Spring Boot `3.5.16` + Dependency Management `1.1.7` | [`build.gradle`](build.gradle) |
| 构建工具 | Gradle `9.1.0` (Wrapper) | [`gradle/wrapper/gradle-wrapper.properties`](gradle/wrapper/gradle-wrapper.properties) |
| 核心依赖 | `spring-boot-starter-web`、`spring-boot-starter-validation`、`okhttp:4.12.0`、`spring-boot-starter-test` | [`build.gradle`](build.gradle) |
| 服务配置 | `server.port=8080`、`spring.application.name=curl2java`、Jackson `non_null` | [`src/main/resources/application.yml`](src/main/resources/application.yml) |

---

## 2. 目录结构

```text
curl2Java/
├── build.gradle                                      # Gradle 构建脚本与依赖管理
├── settings.gradle                                   # 项目名与插件仓库配置
├── gradle.properties                                 # Gradle 守护进程、并行、缓存与自动探测 JDK 配置
├── gradlew / gradlew.bat                             # Gradle Wrapper 脚本
├── gradle/wrapper/gradle-wrapper.properties          # Gradle 9.1.0 分发配置
├── .gitignore                                        # Git 忽略规则
└── src/main/
    ├── resources/
    │   └── application.yml                           # Spring Boot 运行配置
    └── java/com/curl2java/
        ├── Curl2JavaApplication.java                 # Spring Boot 启动入口
        ├── parser/                                   # cURL 词法 & 语法解析层
        │   ├── ShellTokenizer.java                   # 兼容 POSIX / ANSI-C / Windows CMD 的词法分析器
        │   ├── CurlParser.java                       # cURL 命令解析器（输出 CurlRequestSpec IR）
        │   └── CurlParseException.java               # 解析异常
        ├── model/                                    # 中间表示（IR）、API 模型与校验报告模型
        │   ├── CurlRequestSpec.java                  # 核心标准化中间表示（IR）
        │   ├── AuthInfo.java                         # 结构化认证信息
        │   ├── AuthType.java                         # 认证类型枚举
        │   ├── RequestBodyInfo.java                  # 结构化请求体模型
        │   ├── BodyType.java                         # 请求体类型枚举
        │   ├── MultipartField.java                   # multipart/form-data 字段模型
        │   ├── RequestOptions.java                   # 超时、代理、SSL、重定向、HTTP 版本等选项
        │   ├── KeyValue.java                         # 保留顺序、允许重复键的键值对
        │   ├── ClientType.java                       # 目标 Java HTTP 客户端类型枚举
        │   ├── ConvertRequest.java                   # 转换接口入参（含 Jakarta Validation 校验）
        │   ├── ConvertResponse.java                  # 转换接口出参
        │   ├── GeneratedFile.java                    # 单个生成的 Java 源文件描述
        │   ├── VerificationReport.java               # 多层准确性校验综合报告
        │   └── VerificationCheck.java                # 单项校验检查结果
        └── generator/                                # 多目标 Java HTTP 客户端代码生成层
            ├── CodeGenerator.java                    # 代码生成器统一接口
            ├── GenerationContext.java                # 代码生成上下文配置
            ├── CodeGenerationHelper.java             # 命名推导、转义、JSON/Request DTO 建模工具
            ├── JdkHttpClientGenerator.java           # JDK java.net.http.HttpClient 生成器（零依赖）
            └── SpringRestClientGenerator.java        # Spring RestClient 生成器
```

---

## 3. 核心架构与数据流

```mermaid
flowchart LR
    RawCurl["原始 cURL 文本"] --> Tokenizer["ShellTokenizer\n(词法分词/续行与引号处理)"]
    Tokenizer --> Parser["CurlParser\n(选项展开/URL/Header/Auth/Body 解析)"]
    Parser --> IR["CurlRequestSpec (IR)\nAuthInfo / RequestBodyInfo / RequestOptions"]
    Context["GenerationContext\n(包名/类名/方法名/注释/封装开关)"] --> Generator["CodeGenerator 实现"]
    IR --> Generator
    Generator --> Helper["CodeGenerationHelper\n(命名推导 & Request/Payload Record DTO)"]
    Generator --> JdkGen["JdkHttpClientGenerator"]
    Generator --> SpringGen["SpringRestClientGenerator"]
    JdkGen --> Output["List<GeneratedFile>\n(CLIENT + DTO 源码)"]
    SpringGen --> Output
```

---

## 4. 模块与文件详细索引

### 4.1 构建、配置与启动入口

| 文件 | 符号 / 配置 | 职责说明 |
| --- | --- | --- |
| [`build.gradle`](build.gradle) | `bootJar`, `JavaCompile(-parameters)` | 配置 Java 25 Toolchain、阿里云/Maven Central 仓库、Spring Boot 3.5.16、OkHttp3 4.12.0 与 JUnit Platform |
| [`settings.gradle`](settings.gradle) | `rootProject.name = 'curl2Java'` | 配置 Gradle 插件仓库（阿里云优先）与 `foojay-resolver-convention` |
| [`gradle.properties`](gradle.properties) | `daemon`, `parallel`, `caching` | 开启 Gradle 并行、缓存及 JDK 自动下载/探测 |
| [`src/main/resources/application.yml`](src/main/resources/application.yml) | `server.port: 8080` | 应用名 `curl2java`，Jackson 忽略 `null` 字段，包日志级别 `INFO` |
| [`src/main/java/com/curl2java/Curl2JavaApplication.java`](src/main/java/com/curl2java/Curl2JavaApplication.java) | `Curl2JavaApplication.main` | Spring Boot 启动类（`@SpringBootApplication`） |

---

### 4.2 解析层 (`com.curl2java.parser`)

| 文件 | 核心类 / 关键方法 | 职责与核心能力 |
| --- | --- | --- |
| [`ShellTokenizer.java`](src/main/java/com/curl2java/parser/ShellTokenizer.java) | `tokenize(String)`<br>`normalizeLineContinuations`<br>`appendAnsiCEscape` | 词法分析器：处理 POSIX `\` 与 Windows CMD `^` 多行续行；支持 `'...'`、`"..."`（含 CMD `^"`）、`$'...'`（`\n/\r/\t/\xHH/\uHHHH`）及相邻引用自动拼接 |
| [`CurlParser.java`](src/main/java/com/curl2java/parser/CurlParser.java) | `@Component`<br>`parse(String)`<br>`expandTokens`<br>`extractAuth`<br>`buildRequestBody`<br>`parseUrl` | 语法解析器：自动跳过前导 `$`/`curl`/`curl.exe`；展开 `--opt=val` 与组合短参数（如 `-sSL`、`-XPOST`）；解析 HTTP 方法（`-X/-I/-G`）、URL/Query、Header/Cookie（`-H/-A/-e/-b`）、认证（`-u/--basic/--digest/--ntlm`、Header/Query API Key、Bearer/Basic）、请求体（`-d/--data-raw/--data-binary/--data-urlencode/--json/-F/--form-string`）、网络选项（`-k/-L/--compressed/--connect-timeout/-m/-x/-U/--http*`）；输出标准化 `CurlRequestSpec` |
| [`CurlParseException.java`](src/main/java/com/curl2java/parser/CurlParseException.java) | `CurlParseException` | 词法未闭合引号、缺少参数值、URL 非法、空命令等场景抛出的运行时异常 |

---

### 4.3 数据模型层 (`com.curl2java.model`)

#### A. 中间表示（IR）模型

| 文件 | 类型 | 核心字段 / 枚举值 | 说明 |
| --- | --- | --- | --- |
| [`CurlRequestSpec.java`](src/main/java/com/curl2java/model/CurlRequestSpec.java) | `record` | `rawCurl`, `method`, `fullUrl`, `baseUrl`, `scheme`, `host`, `port`, `path`, `queryParams`, `headers`, `cookies`, `auth`, `body`, `options`, `warnings`, `ignoredFlags` | 解析器与生成器的核心桥梁数据结构 |
| [`AuthInfo.java`](src/main/java/com/curl2java/model/AuthInfo.java) | `record` | `type`, `username`, `password`, `token`, `headerName`, `queryParamName`, `rawHeaderValue`; `none()` | 结构化认证信息 |
| [`AuthType.java`](src/main/java/com/curl2java/model/AuthType.java) | `enum` | `NONE`, `BASIC`, `BEARER`, `API_KEY_HEADER`, `API_KEY_QUERY`, `DIGEST`, `NTLM`, `CUSTOM_HEADER` | 支持识别的 8 种认证分类 |
| [`RequestBodyInfo.java`](src/main/java/com/curl2java/model/RequestBodyInfo.java) | `record` | `type`, `contentType`, `rawContent`, `formFields`, `multipartFields`, `filePath`; `none()` | 结构化请求体描述 |
| [`BodyType.java`](src/main/java/com/curl2java/model/BodyType.java) | `enum` | `NONE`, `JSON`, `FORM_URLENCODED`, `MULTIPART`, `RAW`, `BINARY_FILE` | 6 种请求体分类 |
| [`MultipartField.java`](src/main/java/com/curl2java/model/MultipartField.java) | `record` | `name`, `value`, `isFile`, `fileName`, `contentType` | `-F` / `--form-string` 表单项（含 `;type=`、`;filename=`） |
| [`RequestOptions.java`](src/main/java/com/curl2java/model/RequestOptions.java) | `record` | `insecure`, `followRedirects`, `compressed`, `connectTimeoutSeconds`, `maxTimeSeconds`, `proxyUrl`, `proxyUser`, `httpVersion`; `defaults()` | 客户端传输与行为控制选项 |
| [`KeyValue.java`](src/main/java/com/curl2java/model/KeyValue.java) | `record` | `name`, `value` | 保持顺序且允许重复键（Query、Header、Cookie、Form） |

#### B. 接口与校验模型

| 文件 | 类型 | 核心字段 / 方法 | 说明 |
| --- | --- | --- | --- |
| [`ClientType.java`](src/main/java/com/curl2java/model/ClientType.java) | `enum` | `JDK_HTTP_CLIENT`, `SPRING_REST_CLIENT`, `OKHTTP3`, `SPRING_HTTP_EXCHANGE` | 目标客户端类型枚举（含 `displayName`、`description`） |
| [`ConvertRequest.java`](src/main/java/com/curl2java/model/ConvertRequest.java) | `record` | `curl` (`@NotBlank`), `clientType`, `packageName`, `className`, `methodName`, `includeComments`, `encapsulateParams`, `verify`; `resolved*()` | 转换入参模型，含合法 Java 包名/类名/方法名正则校验与默认值解析 |
| [`ConvertResponse.java`](src/main/java/com/curl2java/model/ConvertResponse.java) | `record` | `clientType`, `packageName`, `className`, `methodName`, `primaryCode`, `files`, `requiredDependencies`, `parsedSpec`, `verification` | 转换输出结果（含主源码、多文件列表、依赖提示、解析 IR 与校验报告） |
| [`GeneratedFile.java`](src/main/java/com/curl2java/model/GeneratedFile.java) | `record` | `fileName`, `className`, `role`, `content` | 单个生成的 Java 文件（`role` 如 `CLIENT`/`INTERFACE`/`CONFIG`/`DTO`） |
| [`VerificationReport.java`](src/main/java/com/curl2java/model/VerificationReport.java) | `record` | `overallPassed`, `compilePassed`, `semanticPassed`, `loopbackPassed`, `checks` | 多层准确性校验汇总结果 |
| [`VerificationCheck.java`](src/main/java/com/curl2java/model/VerificationCheck.java) | `record` | `name`, `layer`, `passed`, `message`, `detail` | 单项校验结果（层级：`STATIC_COMPILE` / `SEMANTIC_DIFF` / `LIVE_LOOPBACK`） |

---

### 4.4 代码生成层 (`com.curl2java.generator`)

| 文件 | 核心类 / 关键方法 | 职责与生成特性 |
| --- | --- | --- |
| [`CodeGenerator.java`](src/main/java/com/curl2java/generator/CodeGenerator.java) | `supportedType()`<br>`generate(CurlRequestSpec, GenerationContext)`<br>`requiredDependencies(CurlRequestSpec)` | 多客户端代码生成器扩展点接口 |
| [`GenerationContext.java`](src/main/java/com/curl2java/generator/GenerationContext.java) | `record(packageName, className, methodName, includeComments, encapsulateParams)` | 传递给生成器的配置上下文 |
| [`CodeGenerationHelper.java`](src/main/java/com/curl2java/generator/CodeGenerationHelper.java) | `deriveClassName` / `deriveMethodName`<br>`toPascalCase` / `toCamelCase` / `escapeJava` / `quote`<br>`generateJsonBodyDto`<br>`generateRequestDto` | ① 按 URL 语义路径段推导类名（过滤 `api`/`v1`/纯数字/UUID）与按 HTTP 动词推导方法名；<br>② 递归解析 JSON 对象生成强类型 Java `record` Payload DTO（支持嵌套 record、`defaults()` 工厂；`zeroDependency=true` 时生成纯标准库 `toJson()`，否则生成 `@JsonProperty`）；<br>③ 生成统一参数封装 `<ClassName>Request` record（含 `defaults()` 方法） |
| [`JdkHttpClientGenerator.java`](src/main/java/com/curl2java/generator/JdkHttpClientGenerator.java) | `@Component`<br>`supportedType() -> JDK_HTTP_CLIENT` | 生成基于 `java.net.http.HttpClient` 的零第三方依赖客户端：支持重定向、超时、HTTP/1.1 & HTTP/2、代理、`-k` 信任全证书 `SSLContext`、自动过滤 JDK 受限请求头（`connection/content-length/expect/host/upgrade`）、手动构造 Multipart 报文、Query/Form/JSON/Binary/Raw 请求体及全部认证方式 |
| [`SpringRestClientGenerator.java`](src/main/java/com/curl2java/generator/SpringRestClientGenerator.java) | `@Component`<br>`supportedType() -> SPRING_REST_CLIENT` | 生成基于 Spring 6.1+ `RestClient` 的客户端：使用 `UriComponentsBuilder`、`SimpleClientHttpRequestFactory`（超时与代理）、`LinkedMultiValueMap`（Form/Multipart）、`FileSystemResource`（文件上传）、Jackson 注解 DTO 序列化及 `setBasicAuth` / `setBearerAuth` |

---

## 5. 客户端支持与项目实现进度

| 模块 / 能力 | 状态 | 说明 |
| --- | --- | --- |
| 词法/语法解析 (`parser`) | 已实现 | 完整支持 POSIX/CMD cURL 语法解析为 `CurlRequestSpec` |
| 核心 IR 与接口/校验模型 (`model`) | 已实现 | 14 个模型/枚举定义齐备 |
| `JDK_HTTP_CLIENT` 生成器 | 已实现 | [`JdkHttpClientGenerator.java`](src/main/java/com/curl2java/generator/JdkHttpClientGenerator.java) |
| `SPRING_REST_CLIENT` 生成器 | 已实现 | [`SpringRestClientGenerator.java`](src/main/java/com/curl2java/generator/SpringRestClientGenerator.java) |
| `OKHTTP3` 生成器 | 待实现 | `ClientType.OKHTTP3` 与 `build.gradle` 依赖已预留，尚无对应 `CodeGenerator` 实现类 |
| `SPRING_HTTP_EXCHANGE` 生成器 | 待实现 | `ClientType.SPRING_HTTP_EXCHANGE` 已预留，尚无对应 `CodeGenerator` 实现类 |
| Service / Controller (Web API) | 待实现 | `ConvertRequest` / `ConvertResponse` 已定义，尚无编排服务与 REST 控制器 |
| 准确性校验引擎 (Verifier) | 待实现 | `VerificationReport` / `VerificationCheck` 已定义三层校验模型，尚无实现类 |
| 自动化测试 (`src/test`) | 待实现 | `build.gradle` 已配置 JUnit 5，尚无测试目录与用例 |
