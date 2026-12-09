package com.curl2java.generator;

import com.curl2java.model.AuthInfo;
import com.curl2java.model.AuthType;
import com.curl2java.model.BodyType;
import com.curl2java.model.ClientType;
import com.curl2java.model.CurlRequestSpec;
import com.curl2java.model.GeneratedFile;
import com.curl2java.model.KeyValue;
import com.curl2java.model.MultipartField;
import com.curl2java.model.RequestOptions;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static com.curl2java.generator.CodeGenerationHelper.*;

/**
 * JDK 标准库 {@code java.net.http.HttpClient} 代码生成器（零第三方依赖）。
 */
@Component
public class JdkHttpClientGenerator implements CodeGenerator {

    private static final Set<String> JDK_RESTRICTED_HEADERS = Set.of(
            "connection", "content-length", "expect", "host", "upgrade"
    );

    @Override
    public ClientType supportedType() {
        return ClientType.JDK_HTTP_CLIENT;
    }

    @Override
    public List<String> requiredDependencies(CurlRequestSpec spec) {
        return List.of("无需额外依赖（直接使用 JDK 标准库 java.net.http.HttpClient，支持 JDK 11+ / JDK 25）");
    }

    @Override
    public List<GeneratedFile> generate(CurlRequestSpec spec, GenerationContext context) {
        List<GeneratedFile> files = new ArrayList<>();

        boolean useEncapsulation = context.encapsulateParams() && hasEncapsulatedRequest(spec);
        GeneratedFile payloadFile = null;
        GeneratedFile requestFile = null;
        if (useEncapsulation) {
            payloadFile = generateJsonBodyDto(spec, context, true);
            requestFile = generateRequestDto(spec, context, payloadFile != null ? payloadFile.className() : null);
        }

        String primarySource = buildClientSource(spec, context, useEncapsulation,
                requestFile != null ? requestFile.className() : null,
                payloadFile != null ? payloadFile.className() : null);

        files.add(new GeneratedFile(context.className() + ".java", context.className(), "CLIENT", primarySource));
        if (requestFile != null) {
            files.add(requestFile);
        }
        if (payloadFile != null) {
            files.add(payloadFile);
        }
        return files;
    }

    private String buildClientSource(
            CurlRequestSpec spec,
            GenerationContext context,
            boolean useEncapsulation,
            String requestClassName,
            String payloadClassName
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append("package ").append(context.packageName()).append(";\n\n");

        RequestOptions opts = spec.options();
        boolean hasQuery = !spec.queryParams().isEmpty();
        boolean hasHeaders = !spec.headers().isEmpty();
        boolean hasCookies = !spec.cookies().isEmpty();
        boolean hasForm = spec.body().type() == BodyType.FORM_URLENCODED;
        boolean hasMultipart = spec.body().type() == BodyType.MULTIPART;
        boolean hasBinaryFile = spec.body().type() == BodyType.BINARY_FILE;
        boolean hasBasicAuth = spec.auth().type() == AuthType.BASIC
                || spec.auth().type() == AuthType.DIGEST
                || spec.auth().type() == AuthType.NTLM;
        boolean hasContentTypeHeader = spec.headers().stream().anyMatch(h -> h.name().equalsIgnoreCase("Content-Type"));

        Set<String> imports = new LinkedHashSet<>();
        imports.add("java.io.IOException");
        imports.add("java.net.URI");
        imports.add("java.net.http.HttpClient");
        imports.add("java.net.http.HttpRequest");
        imports.add("java.net.http.HttpResponse");
        imports.add("java.nio.charset.StandardCharsets");
        if (hasQuery || hasForm) {
            imports.add("java.net.URLEncoder");
        }
        if (hasBasicAuth) {
            imports.add("java.util.Base64");
        }
        if (opts.connectTimeoutSeconds() != null || opts.maxTimeSeconds() != null) {
            imports.add("java.time.Duration");
        }
        if (opts.proxyUrl() != null && !opts.proxyUrl().isBlank()) {
            imports.add("java.net.InetSocketAddress");
            imports.add("java.net.ProxySelector");
        }
        if (opts.insecure()) {
            imports.add("javax.net.ssl.SSLContext");
            imports.add("javax.net.ssl.TrustManager");
            imports.add("javax.net.ssl.X509TrustManager");
            imports.add("java.security.SecureRandom");
            imports.add("java.security.cert.X509Certificate");
        }
        if (hasMultipart) {
            imports.add("java.io.ByteArrayOutputStream");
            imports.add("java.nio.file.Files");
            imports.add("java.nio.file.Path");
            imports.add("java.util.UUID");
        }
        if (hasBinaryFile) {
            imports.add("java.nio.file.Path");
        }
        if (useEncapsulation && (hasQuery || hasForm)) {
            imports.add("java.util.List");
            imports.add("java.util.Map");
        } else if (useEncapsulation && (hasHeaders || hasCookies || hasMultipart)) {
            imports.add("java.util.Map");
        }
        if (hasHeaders) {
            imports.add("java.util.Set");
        }

        for (String imp : imports) {
            sb.append("import ").append(imp).append(";\n");
        }
        sb.append("\n");

        if (context.includeComments()) {
            sb.append("/**\n");
            sb.append(" * 由 cURL 自动转换生成的 JDK HttpClient 接口调用类（零外部依赖）。\n");
            sb.append(" * <p>\n");
            sb.append(" * 目标接口：").append(spec.method()).append(" ").append(spec.baseUrl()).append("\n");
            sb.append(" */\n");
        }

        sb.append("public class ").append(context.className()).append(" {\n\n");
        sb.append("    public static final String DEFAULT_BASE_URL = ").append(quote(spec.baseUrl())).append(";\n");
        if (hasHeaders) {
            sb.append("    private static final Set<String> RESTRICTED_HEADERS = Set.of(\"connection\", \"content-length\", \"expect\", \"host\", \"upgrade\");\n");
        }
        sb.append("\n");
        sb.append("    private final String baseUrl;\n");
        sb.append("    private final HttpClient httpClient;\n\n");

        if (context.includeComments()) {
            sb.append("    /** 使用 cURL 中的原始 URL 构造客户端。 */\n");
        }
        sb.append("    public ").append(context.className()).append("() {\n");
        sb.append("        this(DEFAULT_BASE_URL);\n");
        sb.append("    }\n\n");

        if (context.includeComments()) {
            sb.append("    /** 指定自定义基础 URL（便于切换测试/生产环境或本地 Mock 校验）。 */\n");
        }
        sb.append("    public ").append(context.className()).append("(String baseUrl) {\n");
        sb.append("        this.baseUrl = baseUrl;\n");
        sb.append("        this.httpClient = buildHttpClient();\n");
        sb.append("    }\n\n");

        // Build HttpClient method
        sb.append("    private static HttpClient buildHttpClient() {\n");
        sb.append("        HttpClient.Builder builder = HttpClient.newBuilder();\n");
        if (opts.followRedirects()) {
            sb.append("        builder.followRedirects(HttpClient.Redirect.NORMAL);\n");
        }
        if (opts.connectTimeoutSeconds() != null) {
            sb.append("        builder.connectTimeout(Duration.ofMillis(").append(Math.round(opts.connectTimeoutSeconds() * 1000)).append("L));\n");
        }
        if (opts.httpVersion() != null) {
            if ("HTTP/1.1".equals(opts.httpVersion())) {
                sb.append("        builder.version(HttpClient.Version.HTTP_1_1);\n");
            } else if ("HTTP/2".equals(opts.httpVersion())) {
                sb.append("        builder.version(HttpClient.Version.HTTP_2);\n");
            }
        }
        if (opts.proxyUrl() != null && !opts.proxyUrl().isBlank()) {
            sb.append("        URI proxyUri = URI.create(").append(quote(normalizeProxyUrl(opts.proxyUrl()))).append(");\n");
            sb.append("        int proxyPort = proxyUri.getPort() > 0 ? proxyUri.getPort() : 80;\n");
            sb.append("        builder.proxy(ProxySelector.of(new InetSocketAddress(proxyUri.getHost(), proxyPort)));\n");
        }
        if (opts.insecure()) {
            if (context.includeComments()) {
                sb.append("        // 警告：对应 cURL -k/--insecure，跳过 TLS 证书校验，仅建议在测试环境使用\n");
            }
            sb.append("        builder.sslContext(createTrustAllSslContext());\n");
        }
        sb.append("        return builder.build();\n");
        sb.append("    }\n\n");

        // No-arg convenience method when encapsulated
        if (useEncapsulation) {
            if (context.includeComments()) {
                sb.append("    /**\n");
                sb.append("     * 使用 cURL 原始默认参数发起 ").append(spec.method()).append(" 请求。\n");
                sb.append("     */\n");
            }
            sb.append("    public String ").append(context.methodName()).append("() throws IOException, InterruptedException {\n");
            sb.append("        return ").append(context.methodName()).append("(").append(requestClassName).append(".defaults());\n");
            sb.append("    }\n\n");
        }

        // Main invocation method
        if (context.includeComments()) {
            sb.append("    /**\n");
            sb.append("     * 执行 ").append(spec.method()).append(" ").append(spec.path()).append(" 接口调用并返回响应正文。\n");
            if (useEncapsulation) {
                sb.append("     *\n");
                sb.append("     * @param request 封装后的请求参数对象\n");
            }
            sb.append("     * @return HTTP 响应体文本\n");
            sb.append("     */\n");
        }

        if (useEncapsulation) {
            sb.append("    public String ").append(context.methodName()).append("(").append(requestClassName).append(" request) throws IOException, InterruptedException {\n");
        } else {
            sb.append("    public String ").append(context.methodName()).append("() throws IOException, InterruptedException {\n");
        }

        // 1. Build target URI with query params
        if (hasQuery) {
            if (context.includeComments()) {
                sb.append("        // 1. 拼接查询参数\n");
            }
            sb.append("        StringBuilder urlBuilder = new StringBuilder(this.baseUrl);\n");
            sb.append("        StringBuilder queryBuilder = new StringBuilder();\n");
            if (useEncapsulation) {
                sb.append("        if (request.queryParams() != null) {\n");
                sb.append("            for (Map.Entry<String, List<String>> entry : request.queryParams().entrySet()) {\n");
                sb.append("                for (String value : entry.getValue()) {\n");
                sb.append("                    if (!queryBuilder.isEmpty()) queryBuilder.append('&');\n");
                sb.append("                    queryBuilder.append(urlEncode(entry.getKey())).append('=').append(urlEncode(value));\n");
                sb.append("                }\n");
                sb.append("            }\n");
                sb.append("        }\n");
            } else {
                for (KeyValue qp : spec.queryParams()) {
                    sb.append("        if (!queryBuilder.isEmpty()) queryBuilder.append('&');\n");
                    sb.append("        queryBuilder.append(urlEncode(").append(quote(qp.name())).append(")).append('=').append(urlEncode(").append(quote(qp.value())).append("));\n");
                }
            }
            sb.append("        if (!queryBuilder.isEmpty()) {\n");
            sb.append("            urlBuilder.append(this.baseUrl.contains(\"?\") ? '&' : '?').append(queryBuilder);\n");
            sb.append("        }\n");
            sb.append("        URI targetUri = URI.create(urlBuilder.toString());\n\n");
        } else {
            sb.append("        URI targetUri = URI.create(this.baseUrl);\n\n");
        }

        // 2. Build BodyPublisher
        String bodyPublisherExpr = "HttpRequest.BodyPublishers.noBody()";
        String multipartBoundaryVar = null;
        if (spec.body().type() != BodyType.NONE) {
            if (context.includeComments()) {
                sb.append("        // 2. 构造请求体（").append(spec.body().type()).append("）\n");
            }
            switch (spec.body().type()) {
                case JSON -> {
                    if (useEncapsulation && payloadClassName != null) {
                        sb.append("        String jsonBody = request.body() != null ? request.body().toJson() : \"\";\n");
                    } else if (useEncapsulation) {
                        sb.append("        String jsonBody = request.body() != null ? request.body() : \"\";\n");
                    } else {
                        sb.append("        String jsonBody = ").append(quote(spec.body().rawContent())).append(";\n");
                    }
                    bodyPublisherExpr = "HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8)";
                }
                case FORM_URLENCODED -> {
                    sb.append("        StringBuilder formBuilder = new StringBuilder();\n");
                    if (useEncapsulation) {
                        sb.append("        if (request.formFields() != null) {\n");
                        sb.append("            for (Map.Entry<String, List<String>> entry : request.formFields().entrySet()) {\n");
                        sb.append("                for (String value : entry.getValue()) {\n");
                        sb.append("                    if (!formBuilder.isEmpty()) formBuilder.append('&');\n");
                        sb.append("                    formBuilder.append(urlEncode(entry.getKey())).append('=').append(urlEncode(value));\n");
                        sb.append("                }\n");
                        sb.append("            }\n");
                        sb.append("        }\n");
                    } else {
                        for (KeyValue kv : spec.body().formFields()) {
                            sb.append("        if (!formBuilder.isEmpty()) formBuilder.append('&');\n");
                            sb.append("        formBuilder.append(urlEncode(").append(quote(kv.name())).append(")).append('=').append(urlEncode(").append(quote(kv.value())).append("));\n");
                        }
                    }
                    bodyPublisherExpr = "HttpRequest.BodyPublishers.ofString(formBuilder.toString(), StandardCharsets.UTF_8)";
                }
                case MULTIPART -> {
                    multipartBoundaryVar = "boundary";
                    sb.append("        String boundary = \"----Curl2JavaBoundary\" + UUID.randomUUID().toString().replace(\"-\", \"\");\n");
                    sb.append("        ByteArrayOutputStream multipartOut = new ByteArrayOutputStream();\n");
                    if (useEncapsulation) {
                        sb.append("        if (request.formTextFields() != null) {\n");
                        sb.append("            for (Map.Entry<String, String> entry : request.formTextFields().entrySet()) {\n");
                        sb.append("                writeMultipartText(multipartOut, boundary, entry.getKey(), entry.getValue());\n");
                        sb.append("            }\n");
                        sb.append("        }\n");
                        if (spec.body().multipartFields().stream().anyMatch(MultipartField::isFile)) {
                            sb.append("        if (request.formFileFields() != null) {\n");
                            sb.append("            for (Map.Entry<String, Path> entry : request.formFileFields().entrySet()) {\n");
                            sb.append("                writeMultipartFile(multipartOut, boundary, entry.getKey(), entry.getValue(), \"application/octet-stream\");\n");
                            sb.append("            }\n");
                            sb.append("        }\n");
                        }
                    } else {
                        for (MultipartField mf : spec.body().multipartFields()) {
                            if (mf.isFile()) {
                                String ct = mf.contentType() != null ? mf.contentType() : "application/octet-stream";
                                sb.append("        writeMultipartFile(multipartOut, boundary, ")
                                        .append(quote(mf.name())).append(", Path.of(").append(quote(mf.value()))
                                        .append("), ").append(quote(ct)).append(");\n");
                            } else {
                                sb.append("        writeMultipartText(multipartOut, boundary, ")
                                        .append(quote(mf.name())).append(", ").append(quote(mf.value())).append(");\n");
                            }
                        }
                    }
                    sb.append("        multipartOut.write((\"--\" + boundary + \"--\\r\\n\").getBytes(StandardCharsets.UTF_8));\n");
                    bodyPublisherExpr = "HttpRequest.BodyPublishers.ofByteArray(multipartOut.toByteArray())";
                }
                case BINARY_FILE -> {
                    if (useEncapsulation) {
                        bodyPublisherExpr = "HttpRequest.BodyPublishers.ofFile(request.bodyFile())";
                    } else {
                        bodyPublisherExpr = "HttpRequest.BodyPublishers.ofFile(Path.of(" + quote(spec.body().filePath()) + "))";
                    }
                }
                case RAW -> {
                    if (useEncapsulation) {
                        sb.append("        String rawBody = request.body() != null ? request.body() : \"\";\n");
                    } else {
                        sb.append("        String rawBody = ").append(quote(spec.body().rawContent())).append(";\n");
                    }
                    bodyPublisherExpr = "HttpRequest.BodyPublishers.ofString(rawBody, StandardCharsets.UTF_8)";
                }
                case NONE -> {
                }
            }
            sb.append("\n");
        }

        // 3. Build HttpRequest
        if (context.includeComments()) {
            sb.append("        // 3. 构造 HttpRequest（方法、请求头、认证、超时）\n");
        }
        sb.append("        HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()\n");
        sb.append("                .uri(targetUri)\n");
        sb.append("                .method(").append(quote(spec.method())).append(", ").append(bodyPublisherExpr).append(");\n");

        if (opts.maxTimeSeconds() != null) {
            sb.append("        reqBuilder.timeout(Duration.ofMillis(").append(Math.round(opts.maxTimeSeconds() * 1000)).append("L));\n");
        }

        // Headers
        if (hasHeaders) {
            if (useEncapsulation) {
                sb.append("        if (request.headers() != null) {\n");
                sb.append("            for (Map.Entry<String, String> entry : request.headers().entrySet()) {\n");
                sb.append("                if (!RESTRICTED_HEADERS.contains(entry.getKey().toLowerCase())) {\n");
                sb.append("                    reqBuilder.header(entry.getKey(), entry.getValue());\n");
                sb.append("                }\n");
                sb.append("            }\n");
                sb.append("        }\n");
            } else {
                for (KeyValue h : spec.headers()) {
                    if (JDK_RESTRICTED_HEADERS.contains(h.name().toLowerCase(Locale.ROOT))) {
                        sb.append("        // JDK HttpClient 限制头，已跳过手动设置: ").append(h.name()).append("\n");
                    } else {
                        sb.append("        reqBuilder.header(").append(quote(h.name())).append(", ").append(quote(h.value())).append(");\n");
                    }
                }
            }
        }

        // Implicit Content-Type if not present in headers
        if (multipartBoundaryVar != null) {
            sb.append("        reqBuilder.setHeader(\"Content-Type\", \"multipart/form-data; boundary=\" + ").append(multipartBoundaryVar).append(");\n");
        } else if (!hasContentTypeHeader && spec.body().type() != BodyType.NONE && spec.body().contentType() != null) {
            sb.append("        reqBuilder.header(\"Content-Type\", ").append(quote(spec.body().contentType())).append(");\n");
        }

        // Compressed
        if (opts.compressed() && spec.headers().stream().noneMatch(h -> h.name().equalsIgnoreCase("Accept-Encoding"))) {
            sb.append("        reqBuilder.header(\"Accept-Encoding\", \"gzip, deflate\");\n");
        }

        // Cookies
        if (hasCookies) {
            if (useEncapsulation) {
                sb.append("        if (request.cookies() != null && !request.cookies().isEmpty()) {\n");
                sb.append("            StringBuilder cookieHeader = new StringBuilder();\n");
                sb.append("            for (Map.Entry<String, String> c : request.cookies().entrySet()) {\n");
                sb.append("                if (!cookieHeader.isEmpty()) cookieHeader.append(\"; \");\n");
                sb.append("                cookieHeader.append(c.getKey()).append('=').append(c.getValue());\n");
                sb.append("            }\n");
                sb.append("            reqBuilder.header(\"Cookie\", cookieHeader.toString());\n");
                sb.append("        }\n");
            } else {
                sb.append("        reqBuilder.header(\"Cookie\", ").append(quote(joinCookies(spec.cookies()))).append(");\n");
            }
        }

        // Auth
        appendAuthCode(sb, spec.auth(), useEncapsulation, context.includeComments());

        // 4. Send request
        sb.append("\n");
        if (context.includeComments()) {
            sb.append("        // 4. 发送请求并读取响应\n");
        }
        sb.append("        HttpResponse<String> response = this.httpClient.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));\n");
        sb.append("        if (response.statusCode() >= 400) {\n");
        sb.append("            throw new IllegalStateException(\"HTTP 请求失败，状态码: \" + response.statusCode() + \", 响应体: \" + response.body());\n");
        sb.append("        }\n");
        sb.append("        return response.body();\n");
        sb.append("    }\n");

        // Helper methods
        if (hasQuery || hasForm) {
            sb.append("\n");
            sb.append("    private static String urlEncode(String value) {\n");
            sb.append("        return URLEncoder.encode(value == null ? \"\" : value, StandardCharsets.UTF_8);\n");
            sb.append("    }\n");
        }

        if (hasMultipart) {
            sb.append("\n");
            sb.append("    private static void writeMultipartText(ByteArrayOutputStream out, String boundary, String name, String value) throws IOException {\n");
            sb.append("        String part = \"--\" + boundary + \"\\r\\n\"\n");
            sb.append("                + \"Content-Disposition: form-data; name=\\\"\" + name + \"\\\"\\r\\n\\r\\n\"\n");
            sb.append("                + (value == null ? \"\" : value) + \"\\r\\n\";\n");
            sb.append("        out.write(part.getBytes(StandardCharsets.UTF_8));\n");
            sb.append("    }\n\n");
            sb.append("    private static void writeMultipartFile(ByteArrayOutputStream out, String boundary, String name, Path filePath, String contentType) throws IOException {\n");
            sb.append("        String header = \"--\" + boundary + \"\\r\\n\"\n");
            sb.append("                + \"Content-Disposition: form-data; name=\\\"\" + name + \"\\\"; filename=\\\"\" + filePath.getFileName() + \"\\\"\\r\\n\"\n");
            sb.append("                + \"Content-Type: \" + contentType + \"\\r\\n\\r\\n\";\n");
            sb.append("        out.write(header.getBytes(StandardCharsets.UTF_8));\n");
            sb.append("        out.write(Files.readAllBytes(filePath));\n");
            sb.append("        out.write(\"\\r\\n\".getBytes(StandardCharsets.UTF_8));\n");
            sb.append("    }\n");
        }

        if (opts.insecure()) {
            sb.append("\n");
            sb.append("    private static SSLContext createTrustAllSslContext() {\n");
            sb.append("        try {\n");
            sb.append("            TrustManager[] trustAll = new TrustManager[]{\n");
            sb.append("                new X509TrustManager() {\n");
            sb.append("                    @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }\n");
            sb.append("                    @Override public void checkClientTrusted(X509Certificate[] certs, String authType) {}\n");
            sb.append("                    @Override public void checkServerTrusted(X509Certificate[] certs, String authType) {}\n");
            sb.append("                }\n");
            sb.append("            };\n");
            sb.append("            SSLContext sc = SSLContext.getInstance(\"TLS\");\n");
            sb.append("            sc.init(null, trustAll, new SecureRandom());\n");
            sb.append("            return sc;\n");
            sb.append("        } catch (Exception e) {\n");
            sb.append("            throw new IllegalStateException(\"初始化自定义 SSLContext 失败\", e);\n");
            sb.append("        }\n");
            sb.append("    }\n");
        }

        sb.append("}\n");
        return sb.toString();
    }

    private void appendAuthCode(StringBuilder sb, AuthInfo auth, boolean useEncapsulation, boolean includeComments) {
        switch (auth.type()) {
            case BASIC -> {
                if (includeComments) {
                    sb.append("        // Basic 认证（Base64 编码 username:password）\n");
                }
                if (useEncapsulation) {
                    sb.append("        String basicToken = Base64.getEncoder().encodeToString((request.username() + \":\" + request.password()).getBytes(StandardCharsets.UTF_8));\n");
                } else {
                    sb.append("        String basicToken = Base64.getEncoder().encodeToString((")
                            .append(quote(auth.username() + ":" + auth.password()))
                            .append(").getBytes(StandardCharsets.UTF_8));\n");
                }
                sb.append("        reqBuilder.header(\"Authorization\", \"Basic \" + basicToken);\n");
            }
            case BEARER -> {
                if (includeComments) {
                    sb.append("        // Bearer Token 认证\n");
                }
                if (useEncapsulation) {
                    sb.append("        reqBuilder.header(\"Authorization\", \"Bearer \" + request.bearerToken());\n");
                } else {
                    sb.append("        reqBuilder.header(\"Authorization\", \"Bearer \" + ").append(quote(auth.token())).append(");\n");
                }
            }
            case API_KEY_HEADER -> {
                if (includeComments) {
                    sb.append("        // API Key 请求头认证\n");
                }
                if (useEncapsulation) {
                    sb.append("        reqBuilder.header(").append(quote(auth.headerName())).append(", request.apiKey());\n");
                } else {
                    sb.append("        reqBuilder.header(").append(quote(auth.headerName())).append(", ").append(quote(auth.token())).append(");\n");
                }
            }
            case CUSTOM_HEADER -> {
                if (useEncapsulation) {
                    sb.append("        reqBuilder.header(").append(quote(auth.headerName())).append(", request.authorizationValue());\n");
                } else {
                    sb.append("        reqBuilder.header(").append(quote(auth.headerName())).append(", ").append(quote(auth.rawHeaderValue())).append(");\n");
                }
            }
            case DIGEST, NTLM -> {
                sb.append("        // 注意：原命令指定了 ").append(auth.type()).append(" 认证，JDK HttpClient 默认不内置挑战握手，此处暂以 Basic 占位，生产请使用 Apache HttpClient 5\n");
                if (useEncapsulation) {
                    sb.append("        String fallbackToken = Base64.getEncoder().encodeToString((request.username() + \":\" + request.password()).getBytes(StandardCharsets.UTF_8));\n");
                } else {
                    sb.append("        String fallbackToken = Base64.getEncoder().encodeToString((")
                            .append(quote(auth.username() + ":" + auth.password()))
                            .append(").getBytes(StandardCharsets.UTF_8));\n");
                }
                sb.append("        reqBuilder.header(\"Authorization\", \"Basic \" + fallbackToken);\n");
            }
            case API_KEY_QUERY, NONE -> {
            }
        }
    }

    private String normalizeProxyUrl(String proxyUrl) {
        if (proxyUrl.contains("://")) {
            return proxyUrl;
        }
        return "http://" + proxyUrl;
    }
}
