package com.curl2java.service;

import com.curl2java.generator.CodeGenerationHelper;
import com.curl2java.generator.CodeGenerator;
import com.curl2java.generator.CodeGeneratorRegistry;
import com.curl2java.generator.GenerationContext;
import com.curl2java.model.ClientType;
import com.curl2java.model.ConvertRequest;
import com.curl2java.model.ConvertResponse;
import com.curl2java.model.CurlRequestSpec;
import com.curl2java.model.GeneratedFile;
import com.curl2java.model.VerificationReport;
import com.curl2java.parser.CurlParser;
import com.curl2java.verifier.ConversionVerifier;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * cURL 转 Java 核心业务编排服务。
 */
@Service
public class Curl2JavaService {

    private final CurlParser curlParser;
    private final CodeGeneratorRegistry generatorRegistry;
    private final ConversionVerifier verifier;

    public Curl2JavaService(
            CurlParser curlParser,
            CodeGeneratorRegistry generatorRegistry,
            ConversionVerifier verifier
    ) {
        this.curlParser = curlParser;
        this.generatorRegistry = generatorRegistry;
        this.verifier = verifier;
    }

    public ConvertResponse convert(ConvertRequest request) {
        CurlRequestSpec spec = curlParser.parse(request.curl());

        ClientType clientType = request.resolvedClientType();
        String packageName = request.resolvedPackageName();
        String className = (request.className() != null && !request.className().isBlank())
                ? request.className().trim()
                : CodeGenerationHelper.deriveClassName(spec);
        String methodName = (request.methodName() != null && !request.methodName().isBlank())
                ? request.methodName().trim()
                : CodeGenerationHelper.deriveMethodName(spec);

        GenerationContext context = new GenerationContext(
                packageName,
                className,
                methodName,
                request.resolvedIncludeComments(),
                request.resolvedEncapsulateParams()
        );

        CodeGenerator generator = generatorRegistry.get(clientType);
        List<GeneratedFile> files = generator.generate(spec, context);
        List<String> dependencies = generator.requiredDependencies(spec);

        String primaryCode = files.isEmpty() ? "" : files.get(0).content();

        VerificationReport report = null;
        if (request.resolvedVerify()) {
            report = verifier.verify(spec, clientType, packageName, className, methodName, files);
        }

        return new ConvertResponse(
                clientType,
                packageName,
                className,
                methodName,
                primaryCode,
                files,
                dependencies,
                spec,
                report
        );
    }

    public CurlRequestSpec parseOnly(String rawCurl) {
        return curlParser.parse(rawCurl);
    }

    public List<Map<String, String>> getClientTypes() {
        return List.of(ClientType.values()).stream()
                .map(type -> Map.of(
                        "code", type.name(),
                        "displayName", type.getDisplayName(),
                        "description", type.getDescription()
                ))
                .toList();
    }

    public List<Map<String, String>> getSamples() {
        return List.of(
                Map.of(
                        "name", "POST JSON + Bearer 认证",
                        "description", "包含 JSON 请求体、嵌套对象、Query 参数、自定义请求头与 Bearer Token",
                        "curl", """
                                curl -X POST 'https://api.example.com/v1/orders?source=web&tag=vip&tag=urgent' \\
                                  -H 'Content-Type: application/json' \\
                                  -H 'Accept: application/json' \\
                                  -H 'Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.demo-token' \\
                                  -H 'X-Trace-Id: trace-2026-001' \\
                                  -b 'session_id=abc123; locale=zh_CN' \\
                                  --connect-timeout 5 -m 15 -L \\
                                  -d '{"orderNo":"ORD-20261209","amount":199.5,"paid":true,"buyer":{"name":"Alice","vipLevel":3},"items":["book","pen"]}'"""
                ),
                Map.of(
                        "name", "GET + -G 查询参数 + Basic 认证",
                        "description", "将 -d/--data-urlencode 自动转换为 GET Query 参数并解析 -u Basic 认证",
                        "curl", """
                                curl -G 'https://api.example.com/v2/users/search' \\
                                  -u 'admin:s3cr3t!' \\
                                  -H 'Accept: application/json' \\
                                  --data-urlencode 'keyword=张 三' \\
                                  -d 'page=1' \\
                                  -d 'size=20'"""
                ),
                Map.of(
                        "name", "POST 表单（x-www-form-urlencoded）+ API Key",
                        "description", "OAuth/登录类表单提交与 X-API-Key 请求头认证",
                        "curl", """
                                curl -X POST 'https://auth.example.com/oauth/token' \\
                                  -H 'X-API-Key: sk_live_demo_998877' \\
                                  -H 'Content-Type: application/x-www-form-urlencoded' \\
                                  -d 'grant_type=client_credentials' \\
                                  -d 'scope=read write'"""
                ),
                Map.of(
                        "name", "Multipart 文件上传（-F）",
                        "description", "包含文本字段与文件上传字段的 multipart/form-data 请求",
                        "curl", """
                                curl -X POST 'https://upload.example.com/v1/files' \\
                                  -H 'Authorization: Bearer upload-token-123' \\
                                  -F 'category=avatar' \\
                                  -F 'description=user profile photo' \\
                                  -F 'file=@/tmp/avatar.png;type=image/png'"""
                ),
                Map.of(
                        "name", "Windows CMD 风格 cURL",
                        "description", "兼容 Chrome DevTools 复制的 Windows CMD ^ 续行与 ^\" 转义",
                        "curl", """
                                curl ^"https://api.example.com/v1/webhooks^" ^
                                  -H ^"Content-Type: application/json^" ^
                                  -H ^"X-Webhook-Secret: whsec_12345^" ^
                                  --data-raw ^"{\\"event\\":\\"order.paid\\",\\"retryCount\\":0}^" ^
                                  --compressed -k"""
                )
        );
    }

    public Map<String, Object> getCapabilities() {
        Map<String, Object> caps = new LinkedHashMap<>();
        caps.put("runtime", Map.of(
                "javaVersion", System.getProperty("java.version"),
                "springBoot", "3.5.16",
                "buildTool", "Gradle 9.1.0"
        ));
        caps.put("supportedClients", getClientTypes());
        caps.put("supportedSyntax", Map.of(
                "methods", List.of("-X/--request", "-I/--head", "-G/--get", "自动根据请求体推导 POST/GET"),
                "urlAndQuery", List.of("位置参数 URL", "--url", "URL 内嵌 Query 参数（支持同名多值）", "-G + -d/--data-urlencode 合并", "URL 内嵌 user:pass@host"),
                "headersAndCookies", List.of("-H/--header（含空头 Header;）", "-A/--user-agent", "-e/--referer", "-b/--cookie", "Cookie 请求头自动合并"),
                "body", List.of("-d/--data/--data-ascii", "--data-raw", "--data-binary", "--data-urlencode", "--json", "-F/--form/--form-string（文本+文件）", "@filepath 文件体"),
                "auth", List.of("-u/--user（Basic/Digest/NTLM）", "Authorization: Basic（自动 Base64 解码）", "Authorization: Bearer", "API Key Header（X-API-Key 等）", "API Key Query", "自定义 Authorization Scheme"),
                "options", List.of("-k/--insecure", "-L/--location", "--compressed", "--connect-timeout", "-m/--max-time", "-x/--proxy", "-U/--proxy-user", "--http1.1 / --http2 / --http3"),
                "shellDialects", List.of("POSIX Bash/Zsh（\\ 续行、单双引号）", "ANSI-C 引号（$'...'）", "Windows CMD（^ 续行、^\" 转义）", "组合短参数（如 -sSL、-XPOST）")
        ));
        caps.put("verificationLayers", List.of(
                Map.of("layer", "STATIC_COMPILE", "description", "使用 JDK 25 内置 JavaCompiler（javac）内存编译全部生成文件，确保零语法/类型错误"),
                Map.of("layer", "SEMANTIC_DIFF", "description", "逐项比对生成源码与 CurlRequestSpec 中间表示的方法、URL、Query、Header、Cookie、Auth 与 Body 完整性"),
                Map.of("layer", "LIVE_LOOPBACK", "description", "加载内存编译字节码并启动本地随机端口回环 HttpServer，真实执行生成的客户端代码并抓包比对实际 HTTP 报文")
        ));
        return caps;
    }
}
