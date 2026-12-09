package com.curl2java.verifier;

import com.curl2java.generator.CodeGenerationHelper;
import com.curl2java.model.AuthInfo;
import com.curl2java.model.AuthType;
import com.curl2java.model.BodyType;
import com.curl2java.model.ClientType;
import com.curl2java.model.CurlRequestSpec;
import com.curl2java.model.GeneratedFile;
import com.curl2java.model.KeyValue;
import com.curl2java.model.MultipartField;
import com.curl2java.model.VerificationCheck;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 第 2 层校验器（SEMANTIC_DIFF）：比对生成源码与 {@link CurlRequestSpec} 中间表示的语义一致性。
 */
@Component
public class SemanticConsistencyChecker {

    private static final String LAYER = "SEMANTIC_DIFF";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    public List<VerificationCheck> check(CurlRequestSpec spec, ClientType clientType, List<GeneratedFile> files) {
        String combinedSource = files.stream()
                .map(GeneratedFile::content)
                .reduce("", (a, b) -> a + "\n" + b);

        List<VerificationCheck> checks = new ArrayList<>();

        // 1. HTTP Method
        boolean methodPresent = checkMethod(spec.method(), clientType, combinedSource);
        checks.add(new VerificationCheck(
                "HTTP 方法一致性",
                LAYER,
                methodPresent,
                methodPresent ? "已准确映射 HTTP 方法 " + spec.method() : "生成代码中未找到对应的 HTTP 方法 " + spec.method(),
                "期望方法: " + spec.method()
        ));

        // 2. Base URL / Path
        boolean urlPresent = clientType == ClientType.SPRING_HTTP_EXCHANGE
                ? combinedSource.contains(CodeGenerationHelper.escapeJava(spec.path()))
                  && combinedSource.contains(CodeGenerationHelper.escapeJava(CodeGenerationHelper.extractOrigin(spec)))
                : combinedSource.contains(CodeGenerationHelper.escapeJava(spec.baseUrl()));
        checks.add(new VerificationCheck(
                "URL 与路径一致性",
                LAYER,
                urlPresent,
                urlPresent ? "目标 URL 与路径完整保留" : "生成代码中缺少期望的 URL 或路径",
                "期望基础 URL: " + spec.baseUrl()
        ));

        // 3. Query Parameters
        if (!spec.queryParams().isEmpty()) {
            List<String> missing = new ArrayList<>();
            for (KeyValue qp : spec.queryParams()) {
                if (!combinedSource.contains(CodeGenerationHelper.escapeJava(qp.name()))
                        || (!qp.value().isEmpty() && !combinedSource.contains(CodeGenerationHelper.escapeJava(qp.value())))) {
                    missing.add(qp.name() + "=" + qp.value());
                }
            }
            boolean ok = missing.isEmpty();
            checks.add(new VerificationCheck(
                    "查询参数完整性",
                    LAYER,
                    ok,
                    ok ? "全部 " + spec.queryParams().size() + " 个查询参数已保留" : "缺失查询参数: " + String.join(", ", missing),
                    "参数数量: " + spec.queryParams().size()
            ));
        }

        // 4. Headers
        if (!spec.headers().isEmpty()) {
            List<String> missing = new ArrayList<>();
            for (KeyValue h : spec.headers()) {
                if (clientType == ClientType.SPRING_HTTP_EXCHANGE
                        && h.name().equalsIgnoreCase("Content-Type")
                        && spec.body().type() != BodyType.NONE) {
                    continue;
                }
                if (!combinedSource.contains(CodeGenerationHelper.escapeJava(h.name()))
                        || (!h.value().isEmpty() && !combinedSource.contains(CodeGenerationHelper.escapeJava(h.value())))) {
                    missing.add(h.name());
                }
            }
            boolean ok = missing.isEmpty();
            checks.add(new VerificationCheck(
                    "请求头完整性",
                    LAYER,
                    ok,
                    ok ? "全部 " + spec.headers().size() + " 个请求头已映射" : "缺失请求头: " + String.join(", ", missing),
                    "请求头数量: " + spec.headers().size()
            ));
        }

        // 5. Cookies
        if (!spec.cookies().isEmpty()) {
            List<String> missing = new ArrayList<>();
            for (KeyValue c : spec.cookies()) {
                if (!combinedSource.contains(CodeGenerationHelper.escapeJava(c.name()))
                        || !combinedSource.contains(CodeGenerationHelper.escapeJava(c.value()))) {
                    missing.add(c.name());
                }
            }
            boolean ok = missing.isEmpty();
            checks.add(new VerificationCheck(
                    "Cookie 完整性",
                    LAYER,
                    ok,
                    ok ? "全部 " + spec.cookies().size() + " 个 Cookie 已映射" : "缺失 Cookie: " + String.join(", ", missing),
                    "Cookie 数量: " + spec.cookies().size()
            ));
        }

        // 6. Auth
        if (spec.auth().type() != AuthType.NONE) {
            boolean authOk = checkAuth(spec.auth(), combinedSource);
            checks.add(new VerificationCheck(
                    "认证信息一致性",
                    LAYER,
                    authOk,
                    authOk ? "认证方式 " + spec.auth().type() + " 及凭据已准确映射" : "认证信息未完整出现在生成代码中",
                    "认证类型: " + spec.auth().type()
            ));
        }

        // 7. Body
        if (spec.body().type() != BodyType.NONE) {
            boolean bodyOk = checkBody(spec, combinedSource);
            checks.add(new VerificationCheck(
                    "请求体语义一致性",
                    LAYER,
                    bodyOk,
                    bodyOk ? "请求体（" + spec.body().type() + "）内容已准确映射" : "生成代码中缺少部分请求体字段或内容",
                    "请求体类型: " + spec.body().type()
            ));
        }

        return checks;
    }

    private boolean checkMethod(String method, ClientType clientType, String source) {
        if (source.contains("\"" + method + "\"")) {
            return true;
        }
        if (clientType == ClientType.SPRING_HTTP_EXCHANGE) {
            String expectedAnn = switch (method.toUpperCase(Locale.ROOT)) {
                case "GET" -> "@GetExchange";
                case "POST" -> "@PostExchange";
                case "PUT" -> "@PutExchange";
                case "DELETE" -> "@DeleteExchange";
                case "PATCH" -> "@PatchExchange";
                default -> "@HttpExchange";
            };
            return source.contains(expectedAnn);
        }
        return false;
    }

    private boolean checkAuth(AuthInfo auth, String source) {
        return switch (auth.type()) {
            case BASIC, DIGEST, NTLM ->
                    source.contains(CodeGenerationHelper.escapeJava(auth.username()))
                            && (auth.password().isEmpty() || source.contains(CodeGenerationHelper.escapeJava(auth.password())));
            case BEARER ->
                    source.contains(CodeGenerationHelper.escapeJava(auth.token()));
            case API_KEY_HEADER ->
                    source.contains(CodeGenerationHelper.escapeJava(auth.headerName()))
                            && source.contains(CodeGenerationHelper.escapeJava(auth.token()));
            case API_KEY_QUERY ->
                    source.contains(CodeGenerationHelper.escapeJava(auth.queryParamName()))
                            && source.contains(CodeGenerationHelper.escapeJava(auth.token()));
            case CUSTOM_HEADER ->
                    source.contains(CodeGenerationHelper.escapeJava(auth.headerName()))
                            && source.contains(CodeGenerationHelper.escapeJava(auth.rawHeaderValue()));
            case NONE -> true;
        };
    }

    private boolean checkBody(CurlRequestSpec spec, String source) {
        return switch (spec.body().type()) {
            case JSON -> {
                String raw = spec.body().rawContent();
                if (source.contains(CodeGenerationHelper.escapeJava(raw))) {
                    yield true;
                }
                // Check all top-level JSON keys when converted to strongly typed Record DTO
                try {
                    JsonNode root = OBJECT_MAPPER.readTree(raw);
                    if (root.isObject()) {
                        Iterator<Map.Entry<String, JsonNode>> it = root.fields();
                        while (it.hasNext()) {
                            Map.Entry<String, JsonNode> e = it.next();
                            String key = e.getKey();
                            String camel = CodeGenerationHelper.toCamelCase(key);
                            if (!source.contains(key) && !source.contains(camel)) {
                                yield false;
                            }
                        }
                        yield true;
                    }
                    yield false;
                } catch (Exception e) {
                    yield false;
                }
            }
            case FORM_URLENCODED -> spec.body().formFields().stream().allMatch(kv ->
                    source.contains(CodeGenerationHelper.escapeJava(kv.name()))
                            && (kv.value().isEmpty() || source.contains(CodeGenerationHelper.escapeJava(kv.value()))));
            case MULTIPART -> spec.body().multipartFields().stream().allMatch((MultipartField mf) ->
                    source.contains(CodeGenerationHelper.escapeJava(mf.name()))
                            && source.contains(CodeGenerationHelper.escapeJava(mf.value())));
            case BINARY_FILE -> source.contains(CodeGenerationHelper.escapeJava(spec.body().filePath()));
            case RAW -> source.contains(CodeGenerationHelper.escapeJava(spec.body().rawContent()));
            case NONE -> true;
        };
    }
}
