package com.curl2java.generator;

import com.curl2java.model.AuthInfo;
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
 * Square OkHttp3 客户端代码生成器。
 */
@Component
public class OkHttp3Generator implements CodeGenerator {

    @Override
    public ClientType supportedType() {
        return ClientType.OKHTTP3;
    }

    @Override
    public List<String> requiredDependencies(CurlRequestSpec spec) {
        List<String> deps = new ArrayList<>();
        deps.add("implementation 'com.squareup.okhttp3:okhttp:4.12.0'");
        if (spec.body().type() == BodyType.JSON) {
            deps.add("implementation 'com.fasterxml.jackson.core:jackson-databind:2.18.3'");
        }
        return deps;
    }

    @Override
    public List<GeneratedFile> generate(CurlRequestSpec spec, GenerationContext context) {
        List<GeneratedFile> files = new ArrayList<>();

        boolean useEncapsulation = context.encapsulateParams() && hasEncapsulatedRequest(spec);
        GeneratedFile payloadFile = null;
        GeneratedFile requestFile = null;
        if (useEncapsulation) {
            payloadFile = generateJsonBodyDto(spec, context, false);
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
        boolean usesJackson = useEncapsulation && payloadClassName != null;
        boolean hasBasic = spec.auth().type() == com.curl2java.model.AuthType.BASIC
                || spec.auth().type() == com.curl2java.model.AuthType.DIGEST
                || spec.auth().type() == com.curl2java.model.AuthType.NTLM;

        Set<String> imports = new LinkedHashSet<>();
        imports.add("okhttp3.HttpUrl");
        imports.add("okhttp3.OkHttpClient");
        imports.add("okhttp3.Request");
        imports.add("okhttp3.Response");
        imports.add("java.io.IOException");

        if (spec.body().type() != BodyType.NONE || requiresNonNullBody(spec.method())) {
            imports.add("okhttp3.RequestBody");
        }
        if (spec.body().type() == BodyType.JSON || spec.body().type() == BodyType.RAW
                || hasBinaryFile || hasMultipart) {
            imports.add("okhttp3.MediaType");
        }
        if (hasForm) {
            imports.add("okhttp3.FormBody");
        }
        if (hasMultipart) {
            imports.add("okhttp3.MultipartBody");
        }
        if (hasBinaryFile || (hasMultipart && spec.body().multipartFields().stream().anyMatch(MultipartField::isFile))) {
            imports.add("java.io.File");
            if (useEncapsulation) {
                imports.add("java.nio.file.Path");
            }
        }
        if (hasBasic) {
            imports.add("okhttp3.Credentials");
        }
        if (usesJackson) {
            imports.add("com.fasterxml.jackson.databind.ObjectMapper");
        }
        if (opts.connectTimeoutSeconds() != null || opts.maxTimeSeconds() != null) {
            imports.add("java.time.Duration");
        }
        if (opts.proxyUrl() != null && !opts.proxyUrl().isBlank()) {
            imports.add("java.net.InetSocketAddress");
            imports.add("java.net.Proxy");
            imports.add("java.net.URI");
        }
        if (opts.insecure()) {
            imports.add("javax.net.ssl.SSLContext");
            imports.add("javax.net.ssl.TrustManager");
            imports.add("javax.net.ssl.X509TrustManager");
            imports.add("java.security.SecureRandom");
            imports.add("java.security.cert.X509Certificate");
        }
        if (useEncapsulation && (hasQuery || hasForm)) {
            imports.add("java.util.List");
            imports.add("java.util.Map");
        } else if (useEncapsulation && (hasHeaders || hasCookies || hasMultipart)) {
            imports.add("java.util.Map");
        }

        for (String imp : imports) {
            sb.append("import ").append(imp).append(";\n");
        }
        sb.append("\n");

        if (context.includeComments()) {
            sb.append("/**\n");
            sb.append(" * 由 cURL 自动转换生成的 OkHttp3 接口调用类。\n");
            sb.append(" * <p>\n");
            sb.append(" * 目标接口：").append(spec.method()).append(" ").append(spec.baseUrl()).append("\n");
            sb.append(" */\n");
        }

        sb.append("public class ").append(context.className()).append(" {\n\n");
        sb.append("    public static final String DEFAULT_BASE_URL = ").append(quote(spec.baseUrl())).append(";\n");
        if (usesJackson) {
            sb.append("    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();\n");
        }
        sb.append("\n");
        sb.append("    private final String baseUrl;\n");
        sb.append("    private final OkHttpClient client;\n\n");

        sb.append("    public ").append(context.className()).append("() {\n");
        sb.append("        this(DEFAULT_BASE_URL);\n");
        sb.append("    }\n\n");

        sb.append("    public ").append(context.className()).append("(String baseUrl) {\n");
        sb.append("        this.baseUrl = baseUrl;\n");
        sb.append("        this.client = buildClient();\n");
        sb.append("    }\n\n");

        sb.append("    private static OkHttpClient buildClient() {\n");
        sb.append("        OkHttpClient.Builder builder = new OkHttpClient.Builder();\n");
        sb.append("        builder.followRedirects(").append(opts.followRedirects()).append(");\n");
        if (opts.connectTimeoutSeconds() != null) {
            sb.append("        builder.connectTimeout(Duration.ofMillis(").append(Math.round(opts.connectTimeoutSeconds() * 1000)).append("L));\n");
        }
        if (opts.maxTimeSeconds() != null) {
            long ms = Math.round(opts.maxTimeSeconds() * 1000);
            sb.append("        builder.callTimeout(Duration.ofMillis(").append(ms).append("L));\n");
            sb.append("        builder.readTimeout(Duration.ofMillis(").append(ms).append("L));\n");
        }
        if (opts.proxyUrl() != null && !opts.proxyUrl().isBlank()) {
            sb.append("        URI proxyUri = URI.create(").append(quote(opts.proxyUrl().contains("://") ? opts.proxyUrl() : "http://" + opts.proxyUrl())).append(");\n");
            sb.append("        int proxyPort = proxyUri.getPort() > 0 ? proxyUri.getPort() : 80;\n");
            sb.append("        builder.proxy(new Proxy(Proxy.Type.HTTP, new InetSocketAddress(proxyUri.getHost(), proxyPort)));\n");
        }
        if (opts.insecure()) {
            sb.append("        configureTrustAllSsl(builder);\n");
        }
        sb.append("        return builder.build();\n");
        sb.append("    }\n\n");

        if (useEncapsulation) {
            sb.append("    public String ").append(context.methodName()).append("() throws IOException {\n");
            sb.append("        return ").append(context.methodName()).append("(").append(requestClassName).append(".defaults());\n");
            sb.append("    }\n\n");
        }

        if (context.includeComments()) {
            sb.append("    /**\n");
            sb.append("     * 执行 ").append(spec.method()).append(" ").append(spec.path()).append(" 请求并返回响应正文。\n");
            sb.append("     */\n");
        }
        if (useEncapsulation) {
            sb.append("    public String ").append(context.methodName()).append("(").append(requestClassName).append(" request) throws IOException {\n");
        } else {
            sb.append("    public String ").append(context.methodName()).append("() throws IOException {\n");
        }

        // 1. Build HttpUrl
        sb.append("        HttpUrl parsed = HttpUrl.parse(this.baseUrl);\n");
        sb.append("        if (parsed == null) {\n");
        sb.append("            throw new IllegalArgumentException(\"无效的目标 URL: \" + this.baseUrl);\n");
        sb.append("        }\n");
        sb.append("        HttpUrl.Builder urlBuilder = parsed.newBuilder();\n");
        if (hasQuery) {
            if (useEncapsulation) {
                sb.append("        if (request.queryParams() != null) {\n");
                sb.append("            for (Map.Entry<String, List<String>> entry : request.queryParams().entrySet()) {\n");
                sb.append("                for (String value : entry.getValue()) {\n");
                sb.append("                    urlBuilder.addQueryParameter(entry.getKey(), value);\n");
                sb.append("                }\n");
                sb.append("            }\n");
                sb.append("        }\n");
            } else {
                for (KeyValue qp : spec.queryParams()) {
                    sb.append("        urlBuilder.addQueryParameter(").append(quote(qp.name())).append(", ").append(quote(qp.value())).append(");\n");
                }
            }
        }
        sb.append("        HttpUrl finalUrl = urlBuilder.build();\n\n");

        // 2. Build RequestBody
        String bodyVar = "null";
        if (spec.body().type() != BodyType.NONE) {
            bodyVar = "requestBody";
            switch (spec.body().type()) {
                case JSON -> {
                    String ct = spec.body().contentType() != null ? spec.body().contentType() : "application/json";
                    if (usesJackson) {
                        sb.append("        String jsonBody = OBJECT_MAPPER.writeValueAsString(request.body());\n");
                    } else if (useEncapsulation) {
                        sb.append("        String jsonBody = request.body() != null ? request.body() : \"\";\n");
                    } else {
                        sb.append("        String jsonBody = ").append(quote(spec.body().rawContent())).append(";\n");
                    }
                    sb.append("        RequestBody requestBody = RequestBody.create(jsonBody, MediaType.parse(").append(quote(ct)).append("));\n");
                }
                case FORM_URLENCODED -> {
                    sb.append("        FormBody.Builder formBuilder = new FormBody.Builder();\n");
                    if (useEncapsulation) {
                        sb.append("        if (request.formFields() != null) {\n");
                        sb.append("            for (Map.Entry<String, List<String>> entry : request.formFields().entrySet()) {\n");
                        sb.append("                for (String value : entry.getValue()) {\n");
                        sb.append("                    formBuilder.add(entry.getKey(), value);\n");
                        sb.append("                }\n");
                        sb.append("            }\n");
                        sb.append("        }\n");
                    } else {
                        for (KeyValue kv : spec.body().formFields()) {
                            sb.append("        formBuilder.add(").append(quote(kv.name())).append(", ").append(quote(kv.value())).append(");\n");
                        }
                    }
                    sb.append("        RequestBody requestBody = formBuilder.build();\n");
                }
                case MULTIPART -> {
                    sb.append("        MultipartBody.Builder multipartBuilder = new MultipartBody.Builder().setType(MultipartBody.FORM);\n");
                    if (useEncapsulation) {
                        sb.append("        if (request.formTextFields() != null) {\n");
                        sb.append("            request.formTextFields().forEach(multipartBuilder::addFormDataPart);\n");
                        sb.append("        }\n");
                        if (spec.body().multipartFields().stream().anyMatch(MultipartField::isFile)) {
                            sb.append("        if (request.formFileFields() != null) {\n");
                            sb.append("            for (Map.Entry<String, Path> entry : request.formFileFields().entrySet()) {\n");
                            sb.append("                File file = entry.getValue().toFile();\n");
                            sb.append("                multipartBuilder.addFormDataPart(entry.getKey(), file.getName(), RequestBody.create(file, MediaType.parse(\"application/octet-stream\")));\n");
                            sb.append("            }\n");
                            sb.append("        }\n");
                        }
                    } else {
                        for (MultipartField mf : spec.body().multipartFields()) {
                            if (mf.isFile()) {
                                String ct = mf.contentType() != null ? mf.contentType() : "application/octet-stream";
                                sb.append("        File ").append(toCamelCase(mf.name())).append("File = new File(").append(quote(mf.value())).append(");\n");
                                sb.append("        multipartBuilder.addFormDataPart(").append(quote(mf.name())).append(", ")
                                        .append(quote(mf.fileName())).append(", RequestBody.create(")
                                        .append(toCamelCase(mf.name())).append("File, MediaType.parse(").append(quote(ct)).append(")));\n");
                            } else {
                                sb.append("        multipartBuilder.addFormDataPart(").append(quote(mf.name())).append(", ").append(quote(mf.value())).append(");\n");
                            }
                        }
                    }
                    sb.append("        RequestBody requestBody = multipartBuilder.build();\n");
                }
                case BINARY_FILE -> {
                    String ct = spec.body().contentType() != null ? spec.body().contentType() : "application/octet-stream";
                    if (useEncapsulation) {
                        sb.append("        RequestBody requestBody = RequestBody.create(request.bodyFile().toFile(), MediaType.parse(").append(quote(ct)).append("));\n");
                    } else {
                        sb.append("        RequestBody requestBody = RequestBody.create(new File(").append(quote(spec.body().filePath())).append("), MediaType.parse(").append(quote(ct)).append("));\n");
                    }
                }
                case RAW -> {
                    String ct = spec.body().contentType() != null ? spec.body().contentType() : "text/plain; charset=UTF-8";
                    if (useEncapsulation) {
                        sb.append("        RequestBody requestBody = RequestBody.create(request.body() != null ? request.body() : \"\", MediaType.parse(").append(quote(ct)).append("));\n");
                    } else {
                        sb.append("        RequestBody requestBody = RequestBody.create(").append(quote(spec.body().rawContent())).append(", MediaType.parse(").append(quote(ct)).append("));\n");
                    }
                }
                case NONE -> {
                }
            }
            sb.append("\n");
        } else if (requiresNonNullBody(spec.method())) {
            bodyVar = "RequestBody.create(new byte[0])";
        }

        // 3. Build Request
        sb.append("        Request.Builder reqBuilder = new Request.Builder()\n");
        sb.append("                .url(finalUrl)\n");
        sb.append("                .method(").append(quote(spec.method())).append(", ").append(bodyVar).append(");\n");

        if (hasHeaders) {
            if (useEncapsulation) {
                sb.append("        if (request.headers() != null) {\n");
                sb.append("            request.headers().forEach(reqBuilder::header);\n");
                sb.append("        }\n");
            } else {
                for (KeyValue h : spec.headers()) {
                    sb.append("        reqBuilder.header(").append(quote(h.name())).append(", ").append(quote(h.value())).append(");\n");
                }
            }
        }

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

        appendAuth(sb, spec.auth(), useEncapsulation);

        sb.append("\n        try (Response response = this.client.newCall(reqBuilder.build()).execute()) {\n");
        sb.append("            String responseBody = response.body() != null ? response.body().string() : \"\";\n");
        sb.append("            if (!response.isSuccessful()) {\n");
        sb.append("                throw new IOException(\"HTTP 请求失败，状态码: \" + response.code() + \", 响应体: \" + responseBody);\n");
        sb.append("            }\n");
        sb.append("            return responseBody;\n");
        sb.append("        }\n");
        sb.append("    }\n");

        if (opts.insecure()) {
            sb.append("\n    private static void configureTrustAllSsl(OkHttpClient.Builder builder) {\n");
            sb.append("        try {\n");
            sb.append("            X509TrustManager trustManager = new X509TrustManager() {\n");
            sb.append("                @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }\n");
            sb.append("                @Override public void checkClientTrusted(X509Certificate[] certs, String authType) {}\n");
            sb.append("                @Override public void checkServerTrusted(X509Certificate[] certs, String authType) {}\n");
            sb.append("            };\n");
            sb.append("            SSLContext sc = SSLContext.getInstance(\"TLS\");\n");
            sb.append("            sc.init(null, new TrustManager[]{trustManager}, new SecureRandom());\n");
            sb.append("            builder.sslSocketFactory(sc.getSocketFactory(), trustManager);\n");
            sb.append("            builder.hostnameVerifier((hostname, session) -> true);\n");
            sb.append("        } catch (Exception e) {\n");
            sb.append("            throw new IllegalStateException(\"配置信任所有证书 SSL 失败\", e);\n");
            sb.append("        }\n");
            sb.append("    }\n");
        }

        sb.append("}\n");
        return sb.toString();
    }

    private void appendAuth(StringBuilder sb, AuthInfo auth, boolean useEncapsulation) {
        switch (auth.type()) {
            case BASIC, DIGEST, NTLM -> {
                if (useEncapsulation) {
                    sb.append("        reqBuilder.header(\"Authorization\", Credentials.basic(request.username(), request.password()));\n");
                } else {
                    sb.append("        reqBuilder.header(\"Authorization\", Credentials.basic(").append(quote(auth.username())).append(", ").append(quote(auth.password())).append("));\n");
                }
            }
            case BEARER -> {
                if (useEncapsulation) {
                    sb.append("        reqBuilder.header(\"Authorization\", \"Bearer \" + request.bearerToken());\n");
                } else {
                    sb.append("        reqBuilder.header(\"Authorization\", \"Bearer \" + ").append(quote(auth.token())).append(");\n");
                }
            }
            case API_KEY_HEADER -> {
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
            case API_KEY_QUERY, NONE -> {
            }
        }
    }

    private boolean requiresNonNullBody(String method) {
        String m = method.toUpperCase(Locale.ROOT);
        return m.equals("POST") || m.equals("PUT") || m.equals("PATCH") || m.equals("PROPPATCH") || m.equals("REPORT");
    }
}
