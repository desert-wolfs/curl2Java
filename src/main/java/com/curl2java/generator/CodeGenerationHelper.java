package com.curl2java.generator;

import com.curl2java.model.AuthInfo;
import com.curl2java.model.AuthType;
import com.curl2java.model.BodyType;
import com.curl2java.model.CurlRequestSpec;
import com.curl2java.model.GeneratedFile;
import com.curl2java.model.KeyValue;
import com.curl2java.model.MultipartField;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 代码生成通用辅助工具：负责类名/方法名推导、字符串转义、JSON DTO 建模与参数封装文件生成。
 */
public final class CodeGenerationHelper {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final Set<String> JAVA_KEYWORDS = Set.of(
            "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class",
            "const", "continue", "default", "do", "double", "else", "enum", "extends", "final",
            "finally", "float", "for", "goto", "if", "implements", "import", "instanceof", "int",
            "interface", "long", "native", "new", "package", "private", "protected", "public",
            "return", "short", "static", "strictfp", "super", "switch", "synchronized", "this",
            "throw", "throws", "transient", "try", "void", "volatile", "while", "true", "false",
            "null", "var", "record", "sealed", "permits", "yield"
    );

    private CodeGenerationHelper() {
    }

    public static String deriveClassName(CurlRequestSpec spec) {
        List<String> meaningful = extractMeaningfulPathSegments(spec.path());
        if (meaningful.isEmpty()) {
            String hostPart = spec.host().split("\\.")[0];
            String clean = toPascalCase(hostPart);
            return (clean.isEmpty() ? "Http" : clean) + "ApiClient";
        }
        StringBuilder sb = new StringBuilder();
        int limit = Math.min(meaningful.size(), 2);
        for (int i = meaningful.size() - limit; i < meaningful.size(); i++) {
            sb.append(toPascalCase(meaningful.get(i)));
        }
        String candidate = sb.toString();
        if (candidate.isEmpty()) {
            candidate = "Http";
        }
        if (!Character.isJavaIdentifierStart(candidate.charAt(0))) {
            candidate = "Api" + candidate;
        }
        return candidate + "ApiClient";
    }

    public static String deriveMethodName(CurlRequestSpec spec) {
        String verb = switch (spec.method().toUpperCase(Locale.ROOT)) {
            case "GET" -> "get";
            case "POST" -> "create";
            case "PUT" -> "update";
            case "PATCH" -> "patch";
            case "DELETE" -> "delete";
            case "HEAD" -> "head";
            case "OPTIONS" -> "options";
            default -> "execute";
        };
        List<String> meaningful = extractMeaningfulPathSegments(spec.path());
        if (meaningful.isEmpty()) {
            return verb + "Resource";
        }
        String last = toPascalCase(meaningful.get(meaningful.size() - 1));
        if (last.isEmpty()) {
            return verb + "Resource";
        }
        return verb + last;
    }

    private static List<String> extractMeaningfulPathSegments(String path) {
        List<String> result = new ArrayList<>();
        if (path == null || path.isBlank() || "/".equals(path)) {
            return result;
        }
        for (String seg : path.split("/")) {
            if (seg.isBlank()) {
                continue;
            }
            // Skip version segments (v1, v2) and pure numeric/UUID IDs
            if (seg.matches("(?i)v\\d+(\\.\\d+)?")
                    || seg.matches("\\d+")
                    || seg.matches("[0-9a-fA-F]{8}-[0-9a-fA-F-]{27}")
                    || seg.equalsIgnoreCase("api")) {
                continue;
            }
            String cleaned = seg.replaceAll("\\.[a-zA-Z0-9]+$", "");
            if (!cleaned.isBlank()) {
                result.add(cleaned);
            }
        }
        return result;
    }

    public static String toPascalCase(String input) {
        if (input == null || input.isBlank()) {
            return "";
        }
        String[] parts = input.split("[^a-zA-Z0-9]+");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) {
                continue;
            }
            sb.append(Character.toUpperCase(p.charAt(0)));
            if (p.length() > 1) {
                sb.append(p.substring(1));
            }
        }
        String out = sb.toString();
        if (!out.isEmpty() && !Character.isJavaIdentifierStart(out.charAt(0))) {
            out = "N" + out;
        }
        return out;
    }

    public static String toCamelCase(String input) {
        String pascal = toPascalCase(input);
        if (pascal.isEmpty()) {
            return "field";
        }
        String camel = Character.toLowerCase(pascal.charAt(0)) + pascal.substring(1);
        if (JAVA_KEYWORDS.contains(camel)) {
            return camel + "Value";
        }
        return camel;
    }

    public static String escapeJava(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(raw.length() + 16);
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            switch (c) {
                case '\\' -> sb.append("\\\\");
                case '"' -> sb.append("\\\"");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }

    public static String quote(String raw) {
        return "\"" + escapeJava(raw) + "\"";
    }

    public static String prettyJson(String rawJson) {
        try {
            JsonNode tree = OBJECT_MAPPER.readTree(rawJson);
            return OBJECT_MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(tree);
        } catch (Exception e) {
            return rawJson;
        }
    }

    public static JsonNode parseJsonObjectOrNull(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return null;
        }
        try {
            JsonNode node = OBJECT_MAPPER.readTree(rawJson);
            return (node != null && node.isObject() && !node.isEmpty()) ? node : null;
        } catch (Exception e) {
            return null;
        }
    }

    public static String extractOrigin(CurlRequestSpec spec) {
        StringBuilder sb = new StringBuilder();
        sb.append(spec.scheme()).append("://").append(spec.host());
        if (spec.port() != null) {
            sb.append(':').append(spec.port());
        }
        return sb.toString();
    }

    public static String joinCookies(List<KeyValue> cookies) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cookies.size(); i++) {
            if (i > 0) {
                sb.append("; ");
            }
            sb.append(cookies.get(i).name()).append('=').append(cookies.get(i).value());
        }
        return sb.toString();
    }

    public static boolean hasEncapsulatedRequest(CurlRequestSpec spec) {
        return !spec.queryParams().isEmpty()
                || !spec.headers().isEmpty()
                || !spec.cookies().isEmpty()
                || spec.auth().type() != AuthType.NONE
                || spec.body().type() != BodyType.NONE;
    }

    /**
     * 当请求体为 JSON 对象且启用参数封装时，生成强类型 Java Record DTO 文件。
     *
     * @param zeroDependency 为 true 时（JDK HttpClient）不引入 Jackson 注解，自带纯标准库 toJson() 方法。
     */
    public static GeneratedFile generateJsonBodyDto(
            CurlRequestSpec spec,
            GenerationContext context,
            boolean zeroDependency
    ) {
        if (spec.body().type() != BodyType.JSON) {
            return null;
        }
        JsonNode root = parseJsonObjectOrNull(spec.body().rawContent());
        if (root == null) {
            return null;
        }

        String dtoClassName = context.className() + "Payload";
        StringBuilder sb = new StringBuilder();
        sb.append("package ").append(context.packageName()).append(";\n\n");

        Set<String> imports = new LinkedHashSet<>();
        if (!zeroDependency) {
            imports.add("com.fasterxml.jackson.annotation.JsonProperty");
        }
        collectJsonImports(root, imports);
        for (String imp : imports) {
            sb.append("import ").append(imp).append(";\n");
        }
        if (!imports.isEmpty()) {
            sb.append("\n");
        }

        if (context.includeComments()) {
            sb.append("/**\n");
            sb.append(" * 自动根据 cURL JSON 请求体推导的强类型请求载荷 DTO。\n");
            sb.append(" */\n");
        }

        List<String> nestedRecords = new ArrayList<>();
        appendRecordDefinition(sb, dtoClassName, root, zeroDependency, true, nestedRecords, "");

        return new GeneratedFile(dtoClassName + ".java", dtoClassName, "DTO", sb.toString());
    }

    /**
     * 生成统一的请求参数封装 DTO（封装查询参数、请求头、Cookie、认证信息及请求体）。
     */
    public static GeneratedFile generateRequestDto(
            CurlRequestSpec spec,
            GenerationContext context,
            String jsonPayloadClassName
    ) {
        String reqClassName = context.className() + "Request";
        StringBuilder sb = new StringBuilder();
        sb.append("package ").append(context.packageName()).append(";\n\n");

        Set<String> imports = new LinkedHashSet<>();
        boolean hasQuery = !spec.queryParams().isEmpty();
        boolean hasHeaders = !spec.headers().isEmpty();
        boolean hasCookies = !spec.cookies().isEmpty();
        boolean hasForm = spec.body().type() == BodyType.FORM_URLENCODED;
        boolean hasMultipart = spec.body().type() == BodyType.MULTIPART;
        boolean hasBinaryFile = spec.body().type() == BodyType.BINARY_FILE;

        if (hasQuery || hasHeaders || hasCookies || hasForm || hasMultipart) {
            imports.add("java.util.LinkedHashMap");
            imports.add("java.util.Map");
        }
        if (hasQuery || hasForm) {
            imports.add("java.util.List");
        }
        if (hasBinaryFile || (hasMultipart && spec.body().multipartFields().stream().anyMatch(MultipartField::isFile))) {
            imports.add("java.nio.file.Path");
        }

        for (String imp : imports) {
            sb.append("import ").append(imp).append(";\n");
        }
        if (!imports.isEmpty()) {
            sb.append("\n");
        }

        if (context.includeComments()) {
            sb.append("/**\n");
            sb.append(" * ").append(spec.method()).append(" ").append(spec.path()).append(" 请求参数封装对象。\n");
            sb.append(" * 可直接调用 {@link #defaults()} 使用 cURL 原始参数，也可按需构造新实例替换任意字段。\n");
            sb.append(" */\n");
        }

        List<String> fields = new ArrayList<>();
        if (hasQuery) {
            fields.add("Map<String, List<String>> queryParams");
        }
        if (hasHeaders) {
            fields.add("Map<String, String> headers");
        }
        if (hasCookies) {
            fields.add("Map<String, String> cookies");
        }

        AuthInfo auth = spec.auth();
        switch (auth.type()) {
            case BASIC, DIGEST, NTLM -> {
                fields.add("String username");
                fields.add("String password");
            }
            case BEARER -> fields.add("String bearerToken");
            case API_KEY_HEADER -> fields.add("String apiKey");
            case CUSTOM_HEADER -> fields.add("String authorizationValue");
            default -> {
            }
        }

        switch (spec.body().type()) {
            case JSON -> {
                if (jsonPayloadClassName != null) {
                    fields.add(jsonPayloadClassName + " body");
                } else {
                    fields.add("String body");
                }
            }
            case FORM_URLENCODED -> fields.add("Map<String, List<String>> formFields");
            case MULTIPART -> {
                fields.add("Map<String, String> formTextFields");
                if (spec.body().multipartFields().stream().anyMatch(MultipartField::isFile)) {
                    fields.add("Map<String, Path> formFileFields");
                }
            }
            case BINARY_FILE -> fields.add("Path bodyFile");
            case RAW -> fields.add("String body");
            case NONE -> {
            }
        }

        sb.append("public record ").append(reqClassName).append("(\n");
        for (int i = 0; i < fields.size(); i++) {
            sb.append("        ").append(fields.get(i));
            if (i < fields.size() - 1) {
                sb.append(",");
            }
            sb.append("\n");
        }
        sb.append(") {\n\n");

        if (context.includeComments()) {
            sb.append("    /**\n");
            sb.append("     * 返回与原始 cURL 命令完全一致的默认请求参数实例。\n");
            sb.append("     */\n");
        }
        sb.append("    public static ").append(reqClassName).append(" defaults() {\n");

        List<String> args = new ArrayList<>();
        if (hasQuery) {
            appendMultiMapBuilder(sb, "queryParams", spec.queryParams());
            args.add("queryParams");
        }
        if (hasHeaders) {
            appendSingleMapBuilder(sb, "headers", spec.headers());
            args.add("headers");
        }
        if (hasCookies) {
            appendSingleMapBuilder(sb, "cookies", spec.cookies());
            args.add("cookies");
        }

        switch (auth.type()) {
            case BASIC, DIGEST, NTLM -> {
                args.add(quote(auth.username()));
                args.add(quote(auth.password()));
            }
            case BEARER, API_KEY_HEADER -> args.add(quote(auth.token()));
            case CUSTOM_HEADER -> args.add(quote(auth.rawHeaderValue()));
            default -> {
            }
        }

        switch (spec.body().type()) {
            case JSON -> {
                if (jsonPayloadClassName != null) {
                    args.add(jsonPayloadClassName + ".defaults()");
                } else {
                    args.add(quote(spec.body().rawContent()));
                }
            }
            case FORM_URLENCODED -> {
                appendMultiMapBuilder(sb, "formFields", spec.body().formFields());
                args.add("formFields");
            }
            case MULTIPART -> {
                sb.append("        Map<String, String> formTextFields = new LinkedHashMap<>();\n");
                for (MultipartField mf : spec.body().multipartFields()) {
                    if (!mf.isFile()) {
                        sb.append("        formTextFields.put(").append(quote(mf.name())).append(", ").append(quote(mf.value())).append(");\n");
                    }
                }
                args.add("formTextFields");
                if (spec.body().multipartFields().stream().anyMatch(MultipartField::isFile)) {
                    sb.append("        Map<String, Path> formFileFields = new LinkedHashMap<>();\n");
                    for (MultipartField mf : spec.body().multipartFields()) {
                        if (mf.isFile()) {
                            sb.append("        formFileFields.put(").append(quote(mf.name())).append(", Path.of(").append(quote(mf.value())).append("));\n");
                        }
                    }
                    args.add("formFileFields");
                }
            }
            case BINARY_FILE -> args.add("Path.of(" + quote(spec.body().filePath()) + ")");
            case RAW -> args.add(quote(spec.body().rawContent()));
            case NONE -> {
            }
        }

        sb.append("        return new ").append(reqClassName).append("(\n");
        for (int i = 0; i < args.size(); i++) {
            sb.append("                ").append(args.get(i));
            if (i < args.size() - 1) {
                sb.append(",");
            }
            sb.append("\n");
        }
        sb.append("        );\n");
        sb.append("    }\n");
        sb.append("}\n");

        return new GeneratedFile(reqClassName + ".java", reqClassName, "DTO", sb.toString());
    }

    private static void appendMultiMapBuilder(StringBuilder sb, String varName, List<KeyValue> kvs) {
        Map<String, List<String>> grouped = new LinkedHashMap<>();
        for (KeyValue kv : kvs) {
            grouped.computeIfAbsent(kv.name(), k -> new ArrayList<>()).add(kv.value());
        }
        sb.append("        Map<String, List<String>> ").append(varName).append(" = new LinkedHashMap<>();\n");
        for (Map.Entry<String, List<String>> entry : grouped.entrySet()) {
            sb.append("        ").append(varName).append(".put(").append(quote(entry.getKey())).append(", List.of(");
            for (int i = 0; i < entry.getValue().size(); i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                sb.append(quote(entry.getValue().get(i)));
            }
            sb.append("));\n");
        }
    }

    private static void appendSingleMapBuilder(StringBuilder sb, String varName, List<KeyValue> kvs) {
        sb.append("        Map<String, String> ").append(varName).append(" = new LinkedHashMap<>();\n");
        for (KeyValue kv : kvs) {
            sb.append("        ").append(varName).append(".put(").append(quote(kv.name())).append(", ").append(quote(kv.value())).append(");\n");
        }
    }

    private static void collectJsonImports(JsonNode node, Set<String> imports) {
        if (node.isArray()) {
            imports.add("java.util.List");
            for (JsonNode elem : node) {
                collectJsonImports(elem, imports);
            }
        } else if (node.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> it = node.fields();
            while (it.hasNext()) {
                JsonNode val = it.next().getValue();
                if (val.isArray()) {
                    imports.add("java.util.List");
                }
                collectJsonImports(val, imports);
            }
        }
    }

    private static void appendRecordDefinition(
            StringBuilder sb,
            String recordName,
            JsonNode objectNode,
            boolean zeroDependency,
            boolean isTopLevel,
            List<String> nestedAccumulator,
            String indent
    ) {
        List<JsonFieldMeta> metas = new ArrayList<>();
        Set<String> usedNames = new LinkedHashSet<>();

        Iterator<Map.Entry<String, JsonNode>> it = objectNode.fields();
        while (it.hasNext()) {
            Map.Entry<String, JsonNode> entry = it.next();
            String jsonKey = entry.getKey();
            JsonNode val = entry.getValue();

            String javaName = toCamelCase(jsonKey);
            while (usedNames.contains(javaName)) {
                javaName = javaName + "Item";
            }
            usedNames.add(javaName);

            String nestedTypeBase = toPascalCase(jsonKey);
            if (nestedTypeBase.isEmpty() || nestedTypeBase.equals(recordName)) {
                nestedTypeBase = nestedTypeBase + "Obj";
            }

            String javaType = resolveJsonJavaType(val, nestedTypeBase, zeroDependency, nestedAccumulator);
            String defaultExpr = buildJsonDefaultExpr(val, javaType);
            metas.add(new JsonFieldMeta(jsonKey, javaName, javaType, defaultExpr));
        }

        sb.append(indent).append("public record ").append(recordName).append("(\n");
        for (int i = 0; i < metas.size(); i++) {
            JsonFieldMeta m = metas.get(i);
            if (!zeroDependency && !m.jsonKey().equals(m.javaName())) {
                sb.append(indent).append("        @JsonProperty(").append(quote(m.jsonKey())).append(") ");
            } else {
                sb.append(indent).append("        ");
            }
            sb.append(m.javaType()).append(" ").append(m.javaName());
            if (i < metas.size() - 1) {
                sb.append(",");
            }
            sb.append("\n");
        }
        sb.append(indent).append(") {\n");

        // defaults() factory on every generated record
        sb.append(indent).append("    public static ").append(recordName).append(" defaults() {\n");
        sb.append(indent).append("        return new ").append(recordName).append("(\n");
        for (int i = 0; i < metas.size(); i++) {
            sb.append(indent).append("                ").append(metas.get(i).defaultExpr());
            if (i < metas.size() - 1) {
                sb.append(",");
            }
            sb.append("\n");
        }
        sb.append(indent).append("        );\n");
        sb.append(indent).append("    }\n");

        // Zero-dependency JSON serializer for JDK HttpClient
        if (zeroDependency) {
            sb.append("\n");
            sb.append(indent).append("    public String toJson() {\n");
            sb.append(indent).append("        StringBuilder sb = new StringBuilder(\"{\");\n");
            for (int i = 0; i < metas.size(); i++) {
                JsonFieldMeta m = metas.get(i);
                if (i > 0) {
                    sb.append(indent).append("        sb.append(\",\");\n");
                }
                sb.append(indent).append("        sb.append(").append(quote("\"" + m.jsonKey() + "\":")).append(").append(serializeValue(").append(m.javaName()).append("));\n");
            }
            sb.append(indent).append("        sb.append(\"}\");\n");
            sb.append(indent).append("        return sb.toString();\n");
            sb.append(indent).append("    }\n");

            if (isTopLevel) {
                sb.append("\n");
                sb.append(indent).append("    static String serializeValue(Object value) {\n");
                sb.append(indent).append("        if (value == null) return \"null\";\n");
                sb.append(indent).append("        if (value instanceof String s) return \"\\\"\" + escapeJson(s) + \"\\\"\";\n");
                sb.append(indent).append("        if (value instanceof Number || value instanceof Boolean) return value.toString();\n");
                sb.append(indent).append("        if (value instanceof java.util.List<?> list) {\n");
                sb.append(indent).append("            StringBuilder sb = new StringBuilder(\"[\");\n");
                sb.append(indent).append("            for (int i = 0; i < list.size(); i++) {\n");
                sb.append(indent).append("                if (i > 0) sb.append(\",\");\n");
                sb.append(indent).append("                sb.append(serializeValue(list.get(i)));\n");
                sb.append(indent).append("            }\n");
                sb.append(indent).append("            return sb.append(\"]\").toString();\n");
                sb.append(indent).append("        }\n");
                sb.append(indent).append("        try {\n");
                sb.append(indent).append("            var method = value.getClass().getMethod(\"toJson\");\n");
                sb.append(indent).append("            return String.valueOf(method.invoke(value));\n");
                sb.append(indent).append("        } catch (Exception e) {\n");
                sb.append(indent).append("            return \"\\\"\" + escapeJson(String.valueOf(value)) + \"\\\"\";\n");
                sb.append(indent).append("        }\n");
                sb.append(indent).append("    }\n\n");
                sb.append(indent).append("    private static String escapeJson(String s) {\n");
                sb.append(indent).append("        return s.replace(\"\\\\\", \"\\\\\\\\\")\n");
                sb.append(indent).append("                .replace(\"\\\"\", \"\\\\\\\"\")\n");
                sb.append(indent).append("                .replace(\"\\n\", \"\\\\n\")\n");
                sb.append(indent).append("                .replace(\"\\r\", \"\\\\r\")\n");
                sb.append(indent).append("                .replace(\"\\t\", \"\\\\t\");\n");
                sb.append(indent).append("    }\n");
            }
        }

        if (isTopLevel && !nestedAccumulator.isEmpty()) {
            for (String nested : nestedAccumulator) {
                sb.append("\n").append(nested);
            }
        }

        sb.append(indent).append("}\n");
    }

    private static String resolveJsonJavaType(
            JsonNode node,
            String suggestedClassName,
            boolean zeroDependency,
            List<String> nestedAccumulator
    ) {
        if (node == null || node.isNull()) {
            return "Object";
        }
        if (node.isTextual()) {
            return "String";
        }
        if (node.isBoolean()) {
            return "Boolean";
        }
        if (node.isInt()) {
            return "Integer";
        }
        if (node.isLong() || node.isBigInteger()) {
            return "Long";
        }
        if (node.isFloatingPointNumber()) {
            return "Double";
        }
        if (node.isObject()) {
            if (node.isEmpty()) {
                return "Object";
            }
            String nestedName = suggestedClassName;
            StringBuilder nestedSb = new StringBuilder();
            appendRecordDefinition(nestedSb, nestedName, node, zeroDependency, false, nestedAccumulator, "    ");
            nestedAccumulator.add(nestedSb.toString());
            return nestedName;
        }
        if (node.isArray()) {
            if (node.isEmpty()) {
                return "List<Object>";
            }
            JsonNode first = node.get(0);
            boolean homogeneous = true;
            for (JsonNode elem : node) {
                if (elem.getNodeType() != first.getNodeType()) {
                    homogeneous = false;
                    break;
                }
            }
            if (!homogeneous) {
                return "List<Object>";
            }
            String elemType = resolveJsonJavaType(first, suggestedClassName + "Item", zeroDependency, nestedAccumulator);
            return "List<" + elemType + ">";
        }
        return "Object";
    }

    private static String buildJsonDefaultExpr(JsonNode node, String javaType) {
        if (node == null || node.isNull()) {
            return "null";
        }
        if (node.isTextual()) {
            return quote(node.asText());
        }
        if (node.isBoolean()) {
            return String.valueOf(node.asBoolean());
        }
        if (node.isInt()) {
            return String.valueOf(node.asInt());
        }
        if (node.isLong() || node.isBigInteger()) {
            return node.asLong() + "L";
        }
        if (node.isFloatingPointNumber()) {
            return String.valueOf(node.asDouble());
        }
        if (node.isObject()) {
            if ("Object".equals(javaType)) {
                return "null";
            }
            return javaType + ".defaults()";
        }
        if (node.isArray()) {
            if (node.isEmpty()) {
                return "List.of()";
            }
            String elemType = javaType.startsWith("List<") && javaType.endsWith(">")
                    ? javaType.substring(5, javaType.length() - 1)
                    : "Object";
            StringBuilder sb = new StringBuilder("List.of(");
            for (int i = 0; i < node.size(); i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                JsonNode elem = node.get(i);
                if (elem.isObject() && !"Object".equals(elemType)) {
                    sb.append(buildObjectCtorExpr(elem, elemType));
                } else {
                    sb.append(buildJsonDefaultExpr(elem, elemType));
                }
            }
            sb.append(")");
            return sb.toString();
        }
        return "null";
    }

    private static String buildObjectCtorExpr(JsonNode objNode, String typeName) {
        StringBuilder sb = new StringBuilder("new ").append(typeName).append("(");
        int idx = 0;
        Iterator<Map.Entry<String, JsonNode>> it = objNode.fields();
        while (it.hasNext()) {
            Map.Entry<String, JsonNode> e = it.next();
            if (idx++ > 0) {
                sb.append(", ");
            }
            JsonNode val = e.getValue();
            if (val.isTextual()) {
                sb.append(quote(val.asText()));
            } else if (val.isBoolean()) {
                sb.append(val.asBoolean());
            } else if (val.isInt()) {
                sb.append(val.asInt());
            } else if (val.isLong() || val.isBigInteger()) {
                sb.append(val.asLong()).append("L");
            } else if (val.isFloatingPointNumber()) {
                sb.append(val.asDouble());
            } else {
                sb.append("null");
            }
        }
        sb.append(")");
        return sb.toString();
    }

    private record JsonFieldMeta(String jsonKey, String javaName, String javaType, String defaultExpr) {
    }
}
