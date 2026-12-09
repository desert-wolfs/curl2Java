package com.curl2java.generator;

import com.curl2java.model.AuthInfo;
import com.curl2java.model.AuthType;
import com.curl2java.model.BodyType;
import com.curl2java.model.ClientType;
import com.curl2java.model.CurlRequestSpec;
import com.curl2java.model.GeneratedFile;
import com.curl2java.model.KeyValue;
import com.curl2java.model.MultipartField;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static com.curl2java.generator.CodeGenerationHelper.*;

/**
 * Spring Framework 6 声明式 HTTP 接口（{@code @HttpExchange} + {@code HttpServiceProxyFactory}）代码生成器。
 */
@Component
public class SpringHttpExchangeGenerator implements CodeGenerator {

    @Override
    public ClientType supportedType() {
        return ClientType.SPRING_HTTP_EXCHANGE;
    }

    @Override
    public List<String> requiredDependencies(CurlRequestSpec spec) {
        return List.of("implementation 'org.springframework.boot:spring-boot-starter-web'");
    }

    @Override
    public List<GeneratedFile> generate(CurlRequestSpec spec, GenerationContext context) {
        List<GeneratedFile> files = new ArrayList<>();

        GeneratedFile payloadFile = null;
        if (context.encapsulateParams()) {
            payloadFile = generateJsonBodyDto(spec, context, false);
        }

        String payloadClassName = payloadFile != null ? payloadFile.className() : null;
        String interfaceSource = buildInterfaceSource(spec, context, payloadClassName);
        String configClassName = context.className() + "Config";
        String configSource = buildConfigSource(spec, context, configClassName, payloadClassName);

        files.add(new GeneratedFile(context.className() + ".java", context.className(), "INTERFACE", interfaceSource));
        files.add(new GeneratedFile(configClassName + ".java", configClassName, "CONFIG", configSource));
        if (payloadFile != null) {
            files.add(payloadFile);
        }
        return files;
    }

    private String buildInterfaceSource(
            CurlRequestSpec spec,
            GenerationContext context,
            String payloadClassName
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append("package ").append(context.packageName()).append(";\n\n");

        boolean hasQuery = !spec.queryParams().isEmpty();
        boolean hasAnyHeader = !spec.headers().isEmpty()
                || !spec.cookies().isEmpty()
                || hasHeaderAuth(spec.auth())
                || spec.options().compressed();
        BodyType bodyType = spec.body().type();

        String exchangeAnn = resolveExchangeAnnotation(spec.method());

        Set<String> imports = new LinkedHashSet<>();
        imports.add("org.springframework.web.service.annotation.HttpExchange");
        if (!"HttpExchange".equals(exchangeAnn)) {
            imports.add("org.springframework.web.service.annotation." + exchangeAnn);
        }
        if (hasQuery) {
            imports.add("org.springframework.util.MultiValueMap");
            imports.add("org.springframework.web.bind.annotation.RequestParam");
        }
        if (hasAnyHeader) {
            imports.add("org.springframework.http.HttpHeaders");
            imports.add("org.springframework.web.bind.annotation.RequestHeader");
        }
        if (bodyType != BodyType.NONE) {
            imports.add("org.springframework.web.bind.annotation.RequestBody");
            if (bodyType == BodyType.FORM_URLENCODED || bodyType == BodyType.MULTIPART) {
                imports.add("org.springframework.util.MultiValueMap");
            }
            if (bodyType == BodyType.BINARY_FILE) {
                imports.add("org.springframework.core.io.Resource");
            }
        }

        for (String imp : imports) {
            sb.append("import ").append(imp).append(";\n");
        }
        sb.append("\n");

        if (context.includeComments()) {
            sb.append("/**\n");
            sb.append(" * 由 cURL 自动转换生成的 Spring 声明式 HTTP 接口。\n");
            sb.append(" * 配合 {@link ").append(context.className()).append("Config} 注入 Spring 容器或直接构造代理调用。\n");
            sb.append(" */\n");
        }

        sb.append("@HttpExchange\n");
        sb.append("public interface ").append(context.className()).append(" {\n\n");

        if (context.includeComments()) {
            sb.append("    /**\n");
            sb.append("     * ").append(spec.method()).append(" ").append(spec.path()).append("\n");
            sb.append("     */\n");
        }

        // Method annotation
        String contentTypeAttr = resolveContentTypeAttribute(spec);
        if ("HttpExchange".equals(exchangeAnn)) {
            sb.append("    @HttpExchange(method = ").append(quote(spec.method()))
                    .append(", url = ").append(quote(spec.path())).append(contentTypeAttr).append(")\n");
        } else {
            sb.append("    @").append(exchangeAnn).append("(url = ").append(quote(spec.path())).append(contentTypeAttr).append(")\n");
        }

        // Method signature
        List<String> params = new ArrayList<>();
        if (hasQuery) {
            params.add("@RequestParam MultiValueMap<String, String> queryParams");
        }
        if (hasAnyHeader) {
            params.add("@RequestHeader HttpHeaders headers");
        }
        switch (bodyType) {
            case JSON -> {
                if (payloadClassName != null) {
                    params.add("@RequestBody " + payloadClassName + " body");
                } else {
                    params.add("@RequestBody String body");
                }
            }
            case FORM_URLENCODED -> params.add("@RequestBody MultiValueMap<String, String> formFields");
            case MULTIPART -> params.add("@RequestBody MultiValueMap<String, Object> multipartBody");
            case BINARY_FILE -> params.add("@RequestBody Resource bodyFile");
            case RAW -> params.add("@RequestBody String body");
            case NONE -> {
            }
        }

        sb.append("    String ").append(context.methodName()).append("(");
        if (params.size() <= 1) {
            if (!params.isEmpty()) {
                sb.append(params.get(0));
            }
            sb.append(");\n");
        } else {
            sb.append("\n");
            for (int i = 0; i < params.size(); i++) {
                sb.append("            ").append(params.get(i));
                if (i < params.size() - 1) {
                    sb.append(",");
                }
                sb.append("\n");
            }
            sb.append("    );\n");
        }

        sb.append("}\n");
        return sb.toString();
    }

    private String buildConfigSource(
            CurlRequestSpec spec,
            GenerationContext context,
            String configClassName,
            String payloadClassName
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append("package ").append(context.packageName()).append(";\n\n");

        boolean hasQuery = !spec.queryParams().isEmpty();
        boolean hasAnyHeader = !spec.headers().isEmpty()
                || !spec.cookies().isEmpty()
                || hasHeaderAuth(spec.auth())
                || spec.options().compressed();
        BodyType bodyType = spec.body().type();

        Set<String> imports = new LinkedHashSet<>();
        imports.add("org.springframework.context.annotation.Bean");
        imports.add("org.springframework.context.annotation.Configuration");
        imports.add("org.springframework.web.client.RestClient");
        imports.add("org.springframework.web.client.support.RestClientAdapter");
        imports.add("org.springframework.web.service.invoker.HttpServiceProxyFactory");

        if (hasQuery || bodyType == BodyType.FORM_URLENCODED || bodyType == BodyType.MULTIPART) {
            imports.add("org.springframework.util.LinkedMultiValueMap");
            imports.add("org.springframework.util.MultiValueMap");
        }
        if (hasAnyHeader) {
            imports.add("org.springframework.http.HttpHeaders");
        }
        if (bodyType == BodyType.BINARY_FILE
                || (bodyType == BodyType.MULTIPART && spec.body().multipartFields().stream().anyMatch(MultipartField::isFile))) {
            imports.add("org.springframework.core.io.FileSystemResource");
            imports.add("java.nio.file.Path");
        }

        for (String imp : imports) {
            sb.append("import ").append(imp).append(";\n");
        }
        sb.append("\n");

        if (context.includeComments()) {
            sb.append("/**\n");
            sb.append(" * {@link ").append(context.className()).append("} 的 Spring Bean 代理配置与便捷调用入口。\n");
            sb.append(" */\n");
        }

        sb.append("@Configuration\n");
        sb.append("public class ").append(configClassName).append(" {\n\n");
        sb.append("    public static final String DEFAULT_ORIGIN = ").append(quote(extractOrigin(spec))).append(";\n\n");

        sb.append("    @Bean\n");
        sb.append("    public ").append(context.className()).append(" ").append(toCamelCase(context.className())).append("() {\n");
        sb.append("        return createClient(DEFAULT_ORIGIN);\n");
        sb.append("    }\n\n");

        if (context.includeComments()) {
            sb.append("    /** 根据指定 origin（scheme://host[:port]）创建声明式 HTTP 代理客户端。 */\n");
        }
        sb.append("    public static ").append(context.className()).append(" createClient(String origin) {\n");
        sb.append("        RestClient restClient = RestClient.builder().baseUrl(origin).build();\n");
        sb.append("        HttpServiceProxyFactory factory = HttpServiceProxyFactory\n");
        sb.append("                .builderFor(RestClientAdapter.create(restClient))\n");
        sb.append("                .build();\n");
        sb.append("        return factory.createClient(").append(context.className()).append(".class);\n");
        sb.append("    }\n\n");

        if (context.includeComments()) {
            sb.append("    /** 使用 cURL 原始参数调用声明式接口（可用于快速调试或本地回环验证）。 */\n");
        }
        sb.append("    public static String invokeDefault(String origin) {\n");
        sb.append("        ").append(context.className()).append(" client = createClient(origin);\n");

        List<String> callArgs = new ArrayList<>();
        if (hasQuery) {
            sb.append("        MultiValueMap<String, String> queryParams = new LinkedMultiValueMap<>();\n");
            for (KeyValue qp : spec.queryParams()) {
                sb.append("        queryParams.add(").append(quote(qp.name())).append(", ").append(quote(qp.value())).append(");\n");
            }
            callArgs.add("queryParams");
        }

        if (hasAnyHeader) {
            sb.append("        HttpHeaders headers = new HttpHeaders();\n");
            for (KeyValue h : spec.headers()) {
                if (h.name().equalsIgnoreCase("Content-Type") && bodyType != BodyType.NONE) {
                    continue; // Avoid conflict with @HttpExchange contentType
                }
                sb.append("        headers.add(").append(quote(h.name())).append(", ").append(quote(h.value())).append(");\n");
            }
            if (!spec.cookies().isEmpty()) {
                sb.append("        headers.add(\"Cookie\", ").append(quote(joinCookies(spec.cookies()))).append(");\n");
            }
            if (spec.options().compressed()
                    && spec.headers().stream().noneMatch(h -> h.name().equalsIgnoreCase("Accept-Encoding"))) {
                sb.append("        headers.add(\"Accept-Encoding\", \"gzip, deflate\");\n");
            }
            appendHeaderAuth(sb, spec.auth());
            callArgs.add("headers");
        }

        switch (bodyType) {
            case JSON -> {
                if (payloadClassName != null) {
                    callArgs.add(payloadClassName + ".defaults()");
                } else {
                    callArgs.add(quote(spec.body().rawContent()));
                }
            }
            case FORM_URLENCODED -> {
                sb.append("        MultiValueMap<String, String> formFields = new LinkedMultiValueMap<>();\n");
                for (KeyValue kv : spec.body().formFields()) {
                    sb.append("        formFields.add(").append(quote(kv.name())).append(", ").append(quote(kv.value())).append(");\n");
                }
                callArgs.add("formFields");
            }
            case MULTIPART -> {
                sb.append("        MultiValueMap<String, Object> multipart = new LinkedMultiValueMap<>();\n");
                for (MultipartField mf : spec.body().multipartFields()) {
                    if (mf.isFile()) {
                        sb.append("        multipart.add(").append(quote(mf.name())).append(", new FileSystemResource(Path.of(").append(quote(mf.value())).append(")));\n");
                    } else {
                        sb.append("        multipart.add(").append(quote(mf.name())).append(", ").append(quote(mf.value())).append(");\n");
                    }
                }
                callArgs.add("multipart");
            }
            case BINARY_FILE -> callArgs.add("new FileSystemResource(Path.of(" + quote(spec.body().filePath()) + "))");
            case RAW -> callArgs.add(quote(spec.body().rawContent()));
            case NONE -> {
            }
        }

        sb.append("        return client.").append(context.methodName()).append("(").append(String.join(", ", callArgs)).append(");\n");
        sb.append("    }\n");
        sb.append("}\n");
        return sb.toString();
    }

    private void appendHeaderAuth(StringBuilder sb, AuthInfo auth) {
        switch (auth.type()) {
            case BASIC, DIGEST, NTLM ->
                    sb.append("        headers.setBasicAuth(").append(quote(auth.username())).append(", ").append(quote(auth.password())).append(");\n");
            case BEARER ->
                    sb.append("        headers.setBearerAuth(").append(quote(auth.token())).append(");\n");
            case API_KEY_HEADER ->
                    sb.append("        headers.add(").append(quote(auth.headerName())).append(", ").append(quote(auth.token())).append(");\n");
            case CUSTOM_HEADER ->
                    sb.append("        headers.add(").append(quote(auth.headerName())).append(", ").append(quote(auth.rawHeaderValue())).append(");\n");
            case API_KEY_QUERY, NONE -> {
            }
        }
    }

    private boolean hasHeaderAuth(AuthInfo auth) {
        return auth.type() == AuthType.BASIC
                || auth.type() == AuthType.BEARER
                || auth.type() == AuthType.API_KEY_HEADER
                || auth.type() == AuthType.CUSTOM_HEADER
                || auth.type() == AuthType.DIGEST
                || auth.type() == AuthType.NTLM;
    }

    private String resolveExchangeAnnotation(String method) {
        return switch (method.toUpperCase(Locale.ROOT)) {
            case "GET" -> "GetExchange";
            case "POST" -> "PostExchange";
            case "PUT" -> "PutExchange";
            case "DELETE" -> "DeleteExchange";
            case "PATCH" -> "PatchExchange";
            default -> "HttpExchange";
        };
    }

    private String resolveContentTypeAttribute(CurlRequestSpec spec) {
        if (spec.body().type() == BodyType.NONE) {
            return "";
        }
        String ct = spec.body().contentType();
        if (ct == null || ct.isBlank()) {
            return "";
        }
        return ", contentType = " + quote(ct);
    }
}
