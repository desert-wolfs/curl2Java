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
import java.util.Set;

import static com.curl2java.generator.CodeGenerationHelper.*;

/**
 * Spring Framework 6.1+ / Spring Boot 3.2+ {@code RestClient} 代码生成器。
 */
@Component
public class SpringRestClientGenerator implements CodeGenerator {

    @Override
    public ClientType supportedType() {
        return ClientType.SPRING_REST_CLIENT;
    }

    @Override
    public List<String> requiredDependencies(CurlRequestSpec spec) {
        return List.of("implementation 'org.springframework.boot:spring-boot-starter-web'");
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
        boolean hasContentTypeHeader = spec.headers().stream().anyMatch(h -> h.name().equalsIgnoreCase("Content-Type"));
        boolean needsRequestFactory = opts.connectTimeoutSeconds() != null
                || opts.maxTimeSeconds() != null
                || (opts.proxyUrl() != null && !opts.proxyUrl().isBlank());

        Set<String> imports = new LinkedHashSet<>();
        imports.add("org.springframework.http.HttpMethod");
        imports.add("org.springframework.web.client.RestClient");
        imports.add("org.springframework.web.util.UriComponentsBuilder");
        imports.add("java.net.URI");

        if (spec.body().type() != BodyType.NONE) {
            imports.add("org.springframework.http.MediaType");
        }
        if (hasForm || hasMultipart) {
            imports.add("org.springframework.util.LinkedMultiValueMap");
            imports.add("org.springframework.util.MultiValueMap");
        }
        if (hasBinaryFile || (hasMultipart && spec.body().multipartFields().stream().anyMatch(MultipartField::isFile))) {
            imports.add("org.springframework.core.io.FileSystemResource");
            imports.add("java.nio.file.Path");
        }
        if (needsRequestFactory) {
            imports.add("org.springframework.http.client.SimpleClientHttpRequestFactory");
            if (opts.connectTimeoutSeconds() != null || opts.maxTimeSeconds() != null) {
                imports.add("java.time.Duration");
            }
            if (opts.proxyUrl() != null && !opts.proxyUrl().isBlank()) {
                imports.add("java.net.InetSocketAddress");
                imports.add("java.net.Proxy");
            }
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
            sb.append(" * 由 cURL 自动转换生成的 Spring RestClient 接口调用类。\n");
            sb.append(" * <p>\n");
            sb.append(" * 目标接口：").append(spec.method()).append(" ").append(spec.baseUrl()).append("\n");
            sb.append(" */\n");
        }

        sb.append("public class ").append(context.className()).append(" {\n\n");
        sb.append("    public static final String DEFAULT_BASE_URL = ").append(quote(spec.baseUrl())).append(";\n\n");
        sb.append("    private final String baseUrl;\n");
        sb.append("    private final RestClient restClient;\n\n");

        if (context.includeComments()) {
            sb.append("    /** 使用 cURL 中的原始 URL 构造客户端。 */\n");
        }
        sb.append("    public ").append(context.className()).append("() {\n");
        sb.append("        this(DEFAULT_BASE_URL);\n");
        sb.append("    }\n\n");

        if (context.includeComments()) {
            sb.append("    /** 指定自定义基础 URL（便于切换环境或本地 Mock 校验）。 */\n");
        }
        sb.append("    public ").append(context.className()).append("(String baseUrl) {\n");
        sb.append("        this.baseUrl = baseUrl;\n");
        sb.append("        this.restClient = buildRestClient();\n");
        sb.append("    }\n\n");

        sb.append("    private static RestClient buildRestClient() {\n");
        sb.append("        RestClient.Builder builder = RestClient.builder();\n");
        if (needsRequestFactory) {
            sb.append("        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();\n");
            if (opts.connectTimeoutSeconds() != null) {
                sb.append("        factory.setConnectTimeout(Duration.ofMillis(").append(Math.round(opts.connectTimeoutSeconds() * 1000)).append("L));\n");
            }
            if (opts.maxTimeSeconds() != null) {
                sb.append("        factory.setReadTimeout(Duration.ofMillis(").append(Math.round(opts.maxTimeSeconds() * 1000)).append("L));\n");
            }
            if (opts.proxyUrl() != null && !opts.proxyUrl().isBlank()) {
                sb.append("        URI proxyUri = URI.create(").append(quote(opts.proxyUrl().contains("://") ? opts.proxyUrl() : "http://" + opts.proxyUrl())).append(");\n");
                sb.append("        int proxyPort = proxyUri.getPort() > 0 ? proxyUri.getPort() : 80;\n");
                sb.append("        factory.setProxy(new Proxy(Proxy.Type.HTTP, new InetSocketAddress(proxyUri.getHost(), proxyPort)));\n");
            }
            sb.append("        builder.requestFactory(factory);\n");
        }
        if (opts.insecure()) {
            sb.append("        // 提示：原命令包含 -k/--insecure，如需跳过 TLS 校验请注入自定义 SSLContext 的 HttpClient RequestFactory\n");
        }
        sb.append("        return builder.build();\n");
        sb.append("    }\n\n");

        if (useEncapsulation) {
            if (context.includeComments()) {
                sb.append("    /** 使用 cURL 原始默认参数发起请求。 */\n");
            }
            sb.append("    public String ").append(context.methodName()).append("() {\n");
            sb.append("        return ").append(context.methodName()).append("(").append(requestClassName).append(".defaults());\n");
            sb.append("    }\n\n");
        }

        if (context.includeComments()) {
            sb.append("    /**\n");
            sb.append("     * 执行 ").append(spec.method()).append(" ").append(spec.path()).append(" 接口调用。\n");
            sb.append("     */\n");
        }
        if (useEncapsulation) {
            sb.append("    public String ").append(context.methodName()).append("(").append(requestClassName).append(" request) {\n");
        } else {
            sb.append("    public String ").append(context.methodName()).append("() {\n");
        }

        // Build URI
        sb.append("        UriComponentsBuilder uriBuilder = UriComponentsBuilder.fromUriString(this.baseUrl);\n");
        if (hasQuery) {
            if (useEncapsulation) {
                sb.append("        if (request.queryParams() != null) {\n");
                sb.append("            for (Map.Entry<String, List<String>> entry : request.queryParams().entrySet()) {\n");
                sb.append("                for (String value : entry.getValue()) {\n");
                sb.append("                    uriBuilder.queryParam(entry.getKey(), value);\n");
                sb.append("                }\n");
                sb.append("            }\n");
                sb.append("        }\n");
            } else {
                for (KeyValue qp : spec.queryParams()) {
                    sb.append("        uriBuilder.queryParam(").append(quote(qp.name())).append(", ").append(quote(qp.value())).append(");\n");
                }
            }
        }
        sb.append("        URI targetUri = uriBuilder.build().encode().toUri();\n\n");

        // Build RequestBodySpec
        sb.append("        RestClient.RequestBodySpec spec = this.restClient\n");
        sb.append("                .method(HttpMethod.valueOf(").append(quote(spec.method())).append("))\n");
        sb.append("                .uri(targetUri);\n");

        // Headers
        if (hasHeaders) {
            if (useEncapsulation) {
                sb.append("        if (request.headers() != null) {\n");
                sb.append("            request.headers().forEach(spec::header);\n");
                sb.append("        }\n");
            } else {
                for (KeyValue h : spec.headers()) {
                    sb.append("        spec.header(").append(quote(h.name())).append(", ").append(quote(h.value())).append(");\n");
                }
            }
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
                sb.append("            spec.header(\"Cookie\", cookieHeader.toString());\n");
                sb.append("        }\n");
            } else {
                sb.append("        spec.header(\"Cookie\", ").append(quote(joinCookies(spec.cookies()))).append(");\n");
            }
        }

        // Compressed
        if (opts.compressed() && spec.headers().stream().noneMatch(h -> h.name().equalsIgnoreCase("Accept-Encoding"))) {
            sb.append("        spec.header(\"Accept-Encoding\", \"gzip, deflate\");\n");
        }

        // Auth
        appendAuth(sb, spec.auth(), useEncapsulation);

        // Body
        switch (spec.body().type()) {
            case JSON -> {
                if (!hasContentTypeHeader) {
                    sb.append("        spec.contentType(MediaType.APPLICATION_JSON);\n");
                }
                if (useEncapsulation) {
                    sb.append("        spec.body(request.body());\n");
                } else {
                    sb.append("        spec.body(").append(quote(spec.body().rawContent())).append(");\n");
                }
            }
            case FORM_URLENCODED -> {
                if (!hasContentTypeHeader) {
                    sb.append("        spec.contentType(MediaType.APPLICATION_FORM_URLENCODED);\n");
                }
                sb.append("        MultiValueMap<String, String> formData = new LinkedMultiValueMap<>();\n");
                if (useEncapsulation) {
                    sb.append("        if (request.formFields() != null) {\n");
                    sb.append("            request.formFields().forEach((k, vals) -> vals.forEach(v -> formData.add(k, v)));\n");
                    sb.append("        }\n");
                } else {
                    for (KeyValue kv : spec.body().formFields()) {
                        sb.append("        formData.add(").append(quote(kv.name())).append(", ").append(quote(kv.value())).append(");\n");
                    }
                }
                sb.append("        spec.body(formData);\n");
            }
            case MULTIPART -> {
                sb.append("        spec.contentType(MediaType.MULTIPART_FORM_DATA);\n");
                sb.append("        MultiValueMap<String, Object> multipart = new LinkedMultiValueMap<>();\n");
                if (useEncapsulation) {
                    sb.append("        if (request.formTextFields() != null) {\n");
                    sb.append("            request.formTextFields().forEach(multipart::add);\n");
                    sb.append("        }\n");
                    if (spec.body().multipartFields().stream().anyMatch(MultipartField::isFile)) {
                        sb.append("        if (request.formFileFields() != null) {\n");
                        sb.append("            request.formFileFields().forEach((k, path) -> multipart.add(k, new FileSystemResource(path)));\n");
                        sb.append("        }\n");
                    }
                } else {
                    for (MultipartField mf : spec.body().multipartFields()) {
                        if (mf.isFile()) {
                            sb.append("        multipart.add(").append(quote(mf.name())).append(", new FileSystemResource(Path.of(").append(quote(mf.value())).append(")));\n");
                        } else {
                            sb.append("        multipart.add(").append(quote(mf.name())).append(", ").append(quote(mf.value())).append(");\n");
                        }
                    }
                }
                sb.append("        spec.body(multipart);\n");
            }
            case BINARY_FILE -> {
                if (!hasContentTypeHeader && spec.body().contentType() != null) {
                    sb.append("        spec.contentType(MediaType.parseMediaType(").append(quote(spec.body().contentType())).append("));\n");
                }
                if (useEncapsulation) {
                    sb.append("        spec.body(new FileSystemResource(request.bodyFile()));\n");
                } else {
                    sb.append("        spec.body(new FileSystemResource(Path.of(").append(quote(spec.body().filePath())).append(")));\n");
                }
            }
            case RAW -> {
                if (!hasContentTypeHeader && spec.body().contentType() != null) {
                    sb.append("        spec.contentType(MediaType.parseMediaType(").append(quote(spec.body().contentType())).append("));\n");
                }
                if (useEncapsulation) {
                    sb.append("        spec.body(request.body());\n");
                } else {
                    sb.append("        spec.body(").append(quote(spec.body().rawContent())).append(");\n");
                }
            }
            case NONE -> {
            }
        }

        sb.append("\n        return spec.retrieve().body(String.class);\n");
        sb.append("    }\n");
        sb.append("}\n");
        return sb.toString();
    }

    private void appendAuth(StringBuilder sb, AuthInfo auth, boolean useEncapsulation) {
        switch (auth.type()) {
            case BASIC, DIGEST, NTLM -> {
                if (useEncapsulation) {
                    sb.append("        spec.headers(h -> h.setBasicAuth(request.username(), request.password()));\n");
                } else {
                    sb.append("        spec.headers(h -> h.setBasicAuth(").append(quote(auth.username())).append(", ").append(quote(auth.password())).append("));\n");
                }
            }
            case BEARER -> {
                if (useEncapsulation) {
                    sb.append("        spec.headers(h -> h.setBearerAuth(request.bearerToken()));\n");
                } else {
                    sb.append("        spec.headers(h -> h.setBearerAuth(").append(quote(auth.token())).append("));\n");
                }
            }
            case API_KEY_HEADER -> {
                if (useEncapsulation) {
                    sb.append("        spec.header(").append(quote(auth.headerName())).append(", request.apiKey());\n");
                } else {
                    sb.append("        spec.header(").append(quote(auth.headerName())).append(", ").append(quote(auth.token())).append(");\n");
                }
            }
            case CUSTOM_HEADER -> {
                if (useEncapsulation) {
                    sb.append("        spec.header(").append(quote(auth.headerName())).append(", request.authorizationValue());\n");
                } else {
                    sb.append("        spec.header(").append(quote(auth.headerName())).append(", ").append(quote(auth.rawHeaderValue())).append(");\n");
                }
            }
            case API_KEY_QUERY, NONE -> {
            }
        }
    }
}
