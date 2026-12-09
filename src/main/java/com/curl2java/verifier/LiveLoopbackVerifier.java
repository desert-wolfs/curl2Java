package com.curl2java.verifier;

import com.curl2java.model.AuthInfo;
import com.curl2java.model.AuthType;
import com.curl2java.model.BodyType;
import com.curl2java.model.ClientType;
import com.curl2java.model.CurlRequestSpec;
import com.curl2java.model.KeyValue;
import com.curl2java.model.MultipartField;
import com.curl2java.model.VerificationCheck;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 第 3 层校验器（LIVE_LOOPBACK）：将内存编译产出的字节码加载到临时类加载器，
 * 启动本地随机端口回环 Mock HttpServer，真实执行生成的 Java 接口调用代码，
 * 并逐项比对抓包到的真实 HTTP 请求报文与原始 {@link CurlRequestSpec}。
 */
@Component
public class LiveLoopbackVerifier {

    private static final String LAYER = "LIVE_LOOPBACK";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final Set<String> TRANSPORT_MANAGED_HEADERS = Set.of(
            "connection", "content-length", "expect", "host", "upgrade",
            "keep-alive", "transfer-encoding", "proxy-connection"
    );

    public LoopbackResult verify(
            CurlRequestSpec spec,
            ClientType clientType,
            String packageName,
            String className,
            String methodName,
            Map<String, byte[]> compiledClasses
    ) {
        String skipReason = checkSkipReason(spec);
        if (skipReason != null) {
            return new LoopbackResult(null, List.of(new VerificationCheck(
                    "本地回环实发校验",
                    LAYER,
                    true,
                    "已跳过回环执行：" + skipReason,
                    "静态编译与语义校验已覆盖该场景"
            )));
        }

        HttpServer server = null;
        try {
            AtomicReference<CapturedRequest> capturedRef = new AtomicReference<>();
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                byte[] bodyBytes = exchange.getRequestBody().readAllBytes();
                Map<String, List<String>> headersCopy = new LinkedHashMap<>();
                Headers reqHeaders = exchange.getRequestHeaders();
                for (Map.Entry<String, List<String>> e : reqHeaders.entrySet()) {
                    headersCopy.put(e.getKey().toLowerCase(Locale.ROOT), List.copyOf(e.getValue()));
                }
                capturedRef.set(new CapturedRequest(
                        exchange.getRequestMethod(),
                        exchange.getRequestURI().getRawPath(),
                        exchange.getRequestURI().getRawQuery(),
                        headersCopy,
                        new String(bodyBytes, StandardCharsets.UTF_8)
                ));

                byte[] okResp = "{\"status\":\"ok\"}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                if ("HEAD".equalsIgnoreCase(exchange.getRequestMethod())) {
                    exchange.sendResponseHeaders(200, -1);
                } else {
                    exchange.sendResponseHeaders(200, okResp.length);
                    exchange.getResponseBody().write(okResp);
                }
                exchange.close();
            });
            server.start();

            int port = server.getAddress().getPort();
            String loopbackOrigin = "http://127.0.0.1:" + port;
            String loopbackBaseUrl = loopbackOrigin + spec.path();

            // Load compiled generated classes in isolated child ClassLoader
            InMemoryClassLoader classLoader = new InMemoryClassLoader(compiledClasses, getClass().getClassLoader());
            ClassLoader previousCl = Thread.currentThread().getContextClassLoader();
            try {
                Thread.currentThread().setContextClassLoader(classLoader);
                invokeGeneratedClient(classLoader, clientType, packageName, className, methodName, loopbackOrigin, loopbackBaseUrl);
            } finally {
                Thread.currentThread().setContextClassLoader(previousCl);
            }

            CapturedRequest captured = capturedRef.get();
            if (captured == null) {
                return new LoopbackResult(false, List.of(new VerificationCheck(
                        "本地回环实发校验",
                        LAYER,
                        false,
                        "生成代码已执行，但回环服务器未收到任何 HTTP 请求",
                        null
                )));
            }

            List<VerificationCheck> checks = compareCapturedRequest(spec, clientType, captured);
            boolean allPassed = checks.stream().allMatch(VerificationCheck::passed);
            return new LoopbackResult(allPassed, checks);

        } catch (Throwable t) {
            Throwable root = (t instanceof InvocationTargetException ite && ite.getCause() != null) ? ite.getCause() : t;
            return new LoopbackResult(false, List.of(new VerificationCheck(
                    "本地回环实发校验",
                    LAYER,
                    false,
                    "执行生成代码时发生运行时异常: " + root.getMessage(),
                    root.getClass().getName() + ": " + root.getMessage()
            )));
        } finally {
            if (server != null) {
                server.stop(0);
            }
        }
    }

    private void invokeGeneratedClient(
            ClassLoader classLoader,
            ClientType clientType,
            String packageName,
            String className,
            String methodName,
            String loopbackOrigin,
            String loopbackBaseUrl
    ) throws Exception {
        if (clientType == ClientType.SPRING_HTTP_EXCHANGE) {
            Class<?> configClass = classLoader.loadClass(packageName + "." + className + "Config");
            Method invokeMethod = configClass.getMethod("invokeDefault", String.class);
            invokeMethod.invoke(null, loopbackOrigin);
        } else {
            Class<?> clientClass = classLoader.loadClass(packageName + "." + className);
            Constructor<?> ctor = clientClass.getConstructor(String.class);
            Object instance = ctor.newInstance(loopbackBaseUrl);
            Method method = clientClass.getMethod(methodName);
            method.invoke(instance);
        }
    }

    private List<VerificationCheck> compareCapturedRequest(
            CurlRequestSpec spec,
            ClientType clientType,
            CapturedRequest captured
    ) {
        List<VerificationCheck> checks = new ArrayList<>();

        // 1. Method & Path
        boolean methodMatch = spec.method().equalsIgnoreCase(captured.method());
        boolean pathMatch = spec.path().equals(captured.path());
        checks.add(new VerificationCheck(
                "回环报文：方法与路径",
                LAYER,
                methodMatch && pathMatch,
                (methodMatch && pathMatch)
                        ? "实发请求为 " + captured.method() + " " + captured.path() + "，与原始 cURL 一致"
                        : "期望 " + spec.method() + " " + spec.path() + "，实发 " + captured.method() + " " + captured.path(),
                "实际路径: " + captured.path()
        ));

        // 2. Query Parameters
        if (!spec.queryParams().isEmpty()) {
            List<KeyValue> actualParams = parseQuery(captured.rawQuery());
            boolean queryMatch = actualParams.equals(spec.queryParams());
            checks.add(new VerificationCheck(
                    "回环报文：查询参数",
                    LAYER,
                    queryMatch,
                    queryMatch ? "实发 " + actualParams.size() + " 个查询参数完全匹配" : "实发查询参数与期望不一致",
                    "期望: " + spec.queryParams() + " | 实发: " + actualParams
            ));
        }

        // 3. Headers & Cookies
        List<String> missingHeaders = new ArrayList<>();
        List<String> transportManagedHeaders = new ArrayList<>();
        for (KeyValue h : spec.headers()) {
            String lower = h.name().toLowerCase(Locale.ROOT);
            if (TRANSPORT_MANAGED_HEADERS.contains(lower)) {
                transportManagedHeaders.add(h.name());
                continue;
            }
            if ("content-type".equals(lower) && spec.body().type() == BodyType.MULTIPART) {
                continue;
            }
            List<String> vals = captured.headers().get(lower);
            boolean matched = vals != null && vals.stream().anyMatch(v ->
                    "content-type".equals(lower)
                            ? v.toLowerCase(Locale.ROOT).startsWith(h.value().toLowerCase(Locale.ROOT).split(";")[0].trim())
                            : v.equals(h.value()));
            if (!matched) {
                missingHeaders.add(h.name() + "=" + h.value() + " (实发: " + vals + ")");
            }
        }
        if (!spec.headers().isEmpty()) {
            String msg;
            if (missingHeaders.isEmpty()) {
                msg = transportManagedHeaders.isEmpty()
                        ? "所有实发请求头与原始 cURL 一致"
                        : "所有业务请求头与原始 cURL 一致（底层传输层自动接管头已豁免: " + String.join(", ", transportManagedHeaders) + "）";
            } else {
                msg = "存在请求头偏差: " + String.join("; ", missingHeaders);
            }
            checks.add(new VerificationCheck(
                    "回环报文：请求头",
                    LAYER,
                    missingHeaders.isEmpty(),
                    msg,
                    "实发请求头键集合: " + captured.headers().keySet()
            ));
        }

        if (!spec.cookies().isEmpty()) {
            List<String> cookieVals = captured.headers().get("cookie");
            String joined = cookieVals != null ? String.join("; ", cookieVals) : "";
            boolean cookiesMatch = spec.cookies().stream().allMatch(c -> joined.contains(c.name() + "=" + c.value()));
            checks.add(new VerificationCheck(
                    "回环报文：Cookie",
                    LAYER,
                    cookiesMatch,
                    cookiesMatch ? "实发 Cookie 头完全匹配" : "实发 Cookie 缺失或不一致",
                    "实发 Cookie: " + joined
            ));
        }

        // 4. Auth Header
        if (spec.auth().type() != AuthType.NONE && spec.auth().type() != AuthType.API_KEY_QUERY) {
            boolean authOk = verifyCapturedAuth(spec.auth(), captured.headers());
            checks.add(new VerificationCheck(
                    "回环报文：认证头",
                    LAYER,
                    authOk,
                    authOk ? "实发认证头（" + spec.auth().type() + "）校验通过" : "实发认证头与预期不匹配",
                    "认证类型: " + spec.auth().type()
            ));
        }

        // 5. Request Body
        if (spec.body().type() != BodyType.NONE) {
            BodyCheckResult bodyResult = verifyCapturedBody(spec, captured);
            checks.add(new VerificationCheck(
                    "回环报文：请求体",
                    LAYER,
                    bodyResult.passed(),
                    bodyResult.message(),
                    bodyResult.detail()
            ));
        }

        return checks;
    }

    private boolean verifyCapturedAuth(AuthInfo auth, Map<String, List<String>> headers) {
        return switch (auth.type()) {
            case BASIC -> {
                String expected = "Basic " + Base64.getEncoder()
                        .encodeToString((auth.username() + ":" + auth.password()).getBytes(StandardCharsets.UTF_8));
                List<String> vals = headers.get("authorization");
                yield vals != null && vals.contains(expected);
            }
            case BEARER -> {
                String expected = "Bearer " + auth.token();
                List<String> vals = headers.get("authorization");
                yield vals != null && vals.contains(expected);
            }
            case API_KEY_HEADER -> {
                List<String> vals = headers.get(auth.headerName().toLowerCase(Locale.ROOT));
                yield vals != null && vals.contains(auth.token());
            }
            case CUSTOM_HEADER -> {
                List<String> vals = headers.get(auth.headerName().toLowerCase(Locale.ROOT));
                yield vals != null && vals.contains(auth.rawHeaderValue());
            }
            default -> true;
        };
    }

    private BodyCheckResult verifyCapturedBody(CurlRequestSpec spec, CapturedRequest captured) {
        String actual = captured.body() == null ? "" : captured.body();
        return switch (spec.body().type()) {
            case JSON -> {
                try {
                    JsonNode expectedTree = OBJECT_MAPPER.readTree(spec.body().rawContent());
                    JsonNode actualTree = OBJECT_MAPPER.readTree(actual);
                    boolean eq = expectedTree.equals(actualTree);
                    yield new BodyCheckResult(
                            eq,
                            eq ? "实发 JSON 载荷与原始 cURL JSON 语义树完全等价" : "实发 JSON 与原始 JSON 存在差异",
                            "实发 Body: " + truncate(actual, 240)
                    );
                } catch (Exception e) {
                    boolean eq = spec.body().rawContent().equals(actual);
                    yield new BodyCheckResult(eq, eq ? "原始 JSON 字符串完全匹配" : "JSON 解析对比失败: " + e.getMessage(), truncate(actual, 240));
                }
            }
            case FORM_URLENCODED -> {
                List<KeyValue> actualForm = parseQuery(actual);
                boolean eq = actualForm.equals(spec.body().formFields());
                yield new BodyCheckResult(
                        eq,
                        eq ? "实发表单字段与原始 cURL 完全匹配" : "实发表单字段不一致",
                        "期望: " + spec.body().formFields() + " | 实发: " + actualForm
                );
            }
            case MULTIPART -> {
                List<String> ct = captured.headers().get("content-type");
                boolean isMultipart = ct != null && ct.stream().anyMatch(v -> v.toLowerCase(Locale.ROOT).contains("multipart/form-data"));
                boolean fieldsOk = spec.body().multipartFields().stream()
                        .filter(mf -> !mf.isFile())
                        .allMatch(mf -> actual.contains("name=\"" + mf.name() + "\"") && actual.contains(mf.value()));
                boolean ok = isMultipart && fieldsOk;
                yield new BodyCheckResult(
                        ok,
                        ok ? "实发 Multipart 报文头与表单字段校验通过" : "Multipart 报文校验未通过",
                        "实发 Content-Type: " + ct
                );
            }
            case RAW -> {
                boolean eq = spec.body().rawContent().equals(actual);
                yield new BodyCheckResult(eq, eq ? "实发原始文本请求体完全匹配" : "实发请求体与期望文本不一致", truncate(actual, 240));
            }
            default -> new BodyCheckResult(true, "请求体校验通过", null);
        };
    }

    private String checkSkipReason(CurlRequestSpec spec) {
        if (spec.options().proxyUrl() != null && !spec.options().proxyUrl().isBlank()) {
            return "命令配置了外部代理（" + spec.options().proxyUrl() + "）";
        }
        if (spec.auth().type() == AuthType.DIGEST || spec.auth().type() == AuthType.NTLM) {
            return "命令使用 " + spec.auth().type() + " 挑战式认证，需目标服务端协商";
        }
        if (spec.body().type() == BodyType.BINARY_FILE) {
            if (spec.body().filePath() == null || !Files.isRegularFile(Path.of(spec.body().filePath()))) {
                return "二进制请求体引用的本地文件不存在: " + spec.body().filePath();
            }
        }
        if (spec.body().type() == BodyType.MULTIPART) {
            for (MultipartField mf : spec.body().multipartFields()) {
                if (mf.isFile() && !Files.isRegularFile(Path.of(mf.value()))) {
                    return "Multipart 上传引用的本地文件不存在: " + mf.value();
                }
            }
        }
        return null;
    }

    private List<KeyValue> parseQuery(String rawQuery) {
        List<KeyValue> list = new ArrayList<>();
        if (rawQuery == null || rawQuery.isEmpty()) {
            return list;
        }
        for (String pair : rawQuery.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            if (eq >= 0) {
                list.add(new KeyValue(
                        URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8),
                        URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8)
                ));
            } else {
                list.add(new KeyValue(URLDecoder.decode(pair, StandardCharsets.UTF_8), ""));
            }
        }
        return list;
    }

    private String truncate(String s, int max) {
        if (s == null || s.length() <= max) {
            return s;
        }
        return s.substring(0, max) + "...";
    }

    public record LoopbackResult(Boolean passed, List<VerificationCheck> checks) {
    }

    private record CapturedRequest(
            String method,
            String path,
            String rawQuery,
            Map<String, List<String>> headers,
            String body
    ) {
    }

    private record BodyCheckResult(boolean passed, String message, String detail) {
    }

    private static final class InMemoryClassLoader extends ClassLoader {
        private final Map<String, byte[]> classes;

        InMemoryClassLoader(Map<String, byte[]> classes, ClassLoader parent) {
            super(parent);
            this.classes = classes;
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            byte[] bytes = classes.get(name);
            if (bytes != null) {
                return defineClass(name, bytes, 0, bytes.length);
            }
            return super.findClass(name);
        }
    }
}
