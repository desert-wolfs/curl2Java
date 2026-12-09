package com.curl2java.parser;

import com.curl2java.model.AuthInfo;
import com.curl2java.model.AuthType;
import com.curl2java.model.BodyType;
import com.curl2java.model.CurlRequestSpec;
import com.curl2java.model.KeyValue;
import com.curl2java.model.MultipartField;
import com.curl2java.model.RequestBodyInfo;
import com.curl2java.model.RequestOptions;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * cURL 命令语法解析器：将原始 cURL 文本解析为标准化的 {@link CurlRequestSpec} 中间表示（IR）。
 */
@Component
public class CurlParser {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final Set<String> API_KEY_HEADER_NAMES = Set.of(
            "x-api-key", "api-key", "apikey", "x-api-token", "x-auth-token", "x-access-token"
    );

    private static final Set<String> API_KEY_QUERY_NAMES = Set.of(
            "api_key", "apikey", "access_token", "token", "key"
    );

    private static final Set<String> IGNORED_NO_ARG_FLAGS = Set.of(
            "-s", "--silent",
            "-S", "--show-error",
            "-v", "--verbose",
            "-i", "--include",
            "-f", "--fail",
            "--fail-with-body",
            "-O", "--remote-name",
            "-g", "--globoff",
            "-N", "--no-buffer",
            "-#", "--progress-bar",
            "--location-trusted",
            "--raw",
            "--tr-encoding",
            "--tcp-nodelay",
            "--no-keepalive"
    );

    private static final Set<String> IGNORED_WITH_ARG_FLAGS = Set.of(
            "-o", "--output",
            "-w", "--write-out",
            "-c", "--cookie-jar",
            "-D", "--dump-header",
            "--trace", "--trace-ascii",
            "--retry", "--retry-delay", "--retry-max-time",
            "--cacert", "--capath", "--cert", "--key",
            "--resolve", "--interface"
    );

    private final ShellTokenizer tokenizer = new ShellTokenizer();

    public CurlRequestSpec parse(String rawCurl) {
        List<String> tokens = tokenizer.tokenize(rawCurl);
        if (tokens.isEmpty()) {
            throw new CurlParseException("cURL 命令不能为空");
        }

        int startIdx = 0;
        // Skip leading shell prompt like "$" if user copied it accidentally
        if ("$".equals(tokens.get(0)) && tokens.size() > 1) {
            startIdx = 1;
        }

        String first = tokens.get(startIdx);
        String firstLower = first.toLowerCase(Locale.ROOT);
        if (firstLower.equals("curl") || firstLower.equals("curl.exe")
                || firstLower.endsWith("/curl") || firstLower.endsWith("\\curl.exe")) {
            startIdx++;
        } else if (!first.startsWith("-") && !looksLikeUrl(first)) {
            throw new CurlParseException("命令必须以 curl 开头，当前首词为: " + first);
        }

        String explicitMethod = null;
        boolean headRequest = false;
        boolean forceGet = false;
        boolean jsonMode = false;
        String rawUrl = null;

        List<KeyValue> rawHeaders = new ArrayList<>();
        List<KeyValue> cookies = new ArrayList<>();
        List<DataItem> dataItems = new ArrayList<>();
        List<MultipartField> multipartFields = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        Set<String> ignoredFlags = new LinkedHashSet<>();

        String userCred = null;
        AuthType explicitUserAuthType = null;

        boolean insecure = false;
        boolean followRedirects = false;
        boolean compressed = false;
        Double connectTimeout = null;
        Double maxTime = null;
        String proxyUrl = null;
        String proxyUser = null;
        String httpVersion = null;

        List<String> expanded = expandTokens(tokens.subList(startIdx, tokens.size()));

        for (int i = 0; i < expanded.size(); i++) {
            String token = expanded.get(i);

            if ("--".equals(token)) {
                if (i + 1 < expanded.size() && rawUrl == null) {
                    rawUrl = expanded.get(++i);
                }
                continue;
            }

            switch (token) {
                case "-X", "--request" -> explicitMethod = requireNext(expanded, ++i, token).toUpperCase(Locale.ROOT);
                case "-I", "--head" -> headRequest = true;
                case "-G", "--get" -> forceGet = true;
                case "--url" -> rawUrl = requireNext(expanded, ++i, token);

                case "-H", "--header" -> parseHeaderToken(requireNext(expanded, ++i, token), rawHeaders, cookies, warnings);
                case "-A", "--user-agent" -> rawHeaders.add(new KeyValue("User-Agent", requireNext(expanded, ++i, token)));
                case "-e", "--referer" -> rawHeaders.add(new KeyValue("Referer", requireNext(expanded, ++i, token)));
                case "-b", "--cookie" -> parseCookieToken(requireNext(expanded, ++i, token), cookies, warnings);

                case "-u", "--user" -> userCred = requireNext(expanded, ++i, token);
                case "--basic" -> explicitUserAuthType = AuthType.BASIC;
                case "--digest" -> explicitUserAuthType = AuthType.DIGEST;
                case "--ntlm" -> explicitUserAuthType = AuthType.NTLM;

                case "-d", "--data", "--data-ascii" ->
                        dataItems.add(new DataItem(requireNext(expanded, ++i, token), DataKind.STANDARD));
                case "--data-raw" ->
                        dataItems.add(new DataItem(requireNext(expanded, ++i, token), DataKind.RAW));
                case "--data-binary" ->
                        dataItems.add(new DataItem(requireNext(expanded, ++i, token), DataKind.BINARY));
                case "--data-urlencode" ->
                        dataItems.add(new DataItem(requireNext(expanded, ++i, token), DataKind.URLENCODE));
                case "--json" -> {
                    jsonMode = true;
                    dataItems.add(new DataItem(requireNext(expanded, ++i, token), DataKind.JSON));
                }

                case "-F", "--form" ->
                        multipartFields.add(parseMultipartField(requireNext(expanded, ++i, token), false));
                case "--form-string" ->
                        multipartFields.add(parseMultipartField(requireNext(expanded, ++i, token), true));

                case "-k", "--insecure" -> insecure = true;
                case "-L", "--location" -> followRedirects = true;
                case "--compressed" -> compressed = true;
                case "--connect-timeout" -> connectTimeout = parsePositiveDouble(requireNext(expanded, ++i, token), token);
                case "-m", "--max-time" -> maxTime = parsePositiveDouble(requireNext(expanded, ++i, token), token);
                case "-x", "--proxy" -> proxyUrl = requireNext(expanded, ++i, token);
                case "-U", "--proxy-user" -> proxyUser = requireNext(expanded, ++i, token);

                case "--http1.0" -> httpVersion = "HTTP/1.0";
                case "--http1.1" -> httpVersion = "HTTP/1.1";
                case "--http2", "--http2-prior-knowledge" -> httpVersion = "HTTP/2";
                case "--http3" -> httpVersion = "HTTP/3";

                default -> {
                    if (IGNORED_NO_ARG_FLAGS.contains(token)) {
                        ignoredFlags.add(token);
                    } else if (IGNORED_WITH_ARG_FLAGS.contains(token)) {
                        ignoredFlags.add(token);
                        if (i + 1 < expanded.size()) {
                            i++;
                        }
                    } else if (token.startsWith("-")) {
                        warnings.add("未完全支持的 cURL 选项已忽略: " + token);
                        ignoredFlags.add(token);
                    } else if (rawUrl == null) {
                        rawUrl = token;
                    } else {
                        warnings.add("发现多余的位置参数已忽略: " + token);
                    }
                }
            }
        }

        if (rawUrl == null || rawUrl.isBlank()) {
            throw new CurlParseException("未在 cURL 命令中找到有效的目标 URL");
        }

        ParsedUrl parsedUrl = parseUrl(rawUrl);

        // Build query params from URL first
        List<KeyValue> queryParams = new ArrayList<>(parsedUrl.queryParams());

        // Handle -G / --get: move data items into query parameters
        if (forceGet && !dataItems.isEmpty()) {
            for (DataItem item : dataItems) {
                if (item.kind() == DataKind.URLENCODE) {
                    queryParams.add(parseUrlEncodeParam(item.value()));
                } else {
                    parseQueryString(item.value(), queryParams);
                }
            }
            dataItems.clear();
        }

        // Handle --json implicit headers if not already present
        if (jsonMode) {
            if (!hasHeader(rawHeaders, "Content-Type")) {
                rawHeaders.add(new KeyValue("Content-Type", "application/json"));
            }
            if (!hasHeader(rawHeaders, "Accept")) {
                rawHeaders.add(new KeyValue("Accept", "application/json"));
            }
        }

        // Resolve Authentication & deduplicate extracted auth headers
        List<KeyValue> cleanedHeaders = new ArrayList<>();
        AuthInfo auth = extractAuth(userCred, explicitUserAuthType, parsedUrl.userInfo(), rawHeaders, queryParams, cleanedHeaders, warnings);

        // Determine Request Body
        RequestBodyInfo body = buildRequestBody(dataItems, multipartFields, cleanedHeaders, jsonMode, warnings);

        // Determine final HTTP method
        String method = resolveMethod(explicitMethod, headRequest, forceGet, body.type() != BodyType.NONE);

        // Reconstruct fullUrl with any appended -G query params
        String fullUrl = buildFullUrl(parsedUrl.baseUrl(), queryParams);

        RequestOptions options = new RequestOptions(
                insecure,
                followRedirects,
                compressed,
                connectTimeout,
                maxTime,
                proxyUrl,
                proxyUser,
                httpVersion
        );

        return new CurlRequestSpec(
                rawCurl.trim(),
                method,
                fullUrl,
                parsedUrl.baseUrl(),
                parsedUrl.scheme(),
                parsedUrl.host(),
                parsedUrl.port(),
                parsedUrl.path(),
                List.copyOf(queryParams),
                List.copyOf(cleanedHeaders),
                List.copyOf(cookies),
                auth,
                body,
                options,
                List.copyOf(warnings),
                List.copyOf(ignoredFlags)
        );
    }

    /**
     * 展开长选项 `=` 形式（如 --header=Foo:Bar）及组合短选项（如 -sSL、-XPOST、-uuser:pass）。
     */
    private List<String> expandTokens(List<String> rawTokens) {
        List<String> result = new ArrayList<>();
        Set<String> shortWithArg = Set.of("X", "H", "A", "e", "b", "u", "d", "F", "m", "x", "U", "o", "w", "c", "D");
        Set<String> shortNoArg = Set.of("I", "G", "k", "L", "s", "S", "v", "i", "f", "O", "g", "N", "#");

        boolean afterDoubleDash = false;
        for (String token : rawTokens) {
            if (afterDoubleDash) {
                result.add(token);
                continue;
            }
            if ("--".equals(token)) {
                afterDoubleDash = true;
                result.add(token);
                continue;
            }
            if (token.startsWith("--") && token.contains("=")) {
                int eq = token.indexOf('=');
                String opt = token.substring(0, eq);
                String val = token.substring(eq + 1);
                result.add(opt);
                result.add(val);
                continue;
            }
            if (token.startsWith("-") && !token.startsWith("--") && token.length() > 2) {
                // Expand combined short flags, e.g. -sSL or -XPOST or -kHAccept:json
                boolean expanded = true;
                List<String> parts = new ArrayList<>();
                for (int i = 1; i < token.length(); i++) {
                    String ch = String.valueOf(token.charAt(i));
                    if (shortNoArg.contains(ch)) {
                        parts.add("-" + ch);
                    } else if (shortWithArg.contains(ch)) {
                        parts.add("-" + ch);
                        if (i + 1 < token.length()) {
                            parts.add(token.substring(i + 1));
                        }
                        break;
                    } else {
                        expanded = false;
                        break;
                    }
                }
                if (expanded && !parts.isEmpty()) {
                    result.addAll(parts);
                    continue;
                }
            }
            result.add(token);
        }
        return result;
    }

    private String requireNext(List<String> tokens, int idx, String flag) {
        if (idx >= tokens.size()) {
            throw new CurlParseException("选项 " + flag + " 缺少参数值");
        }
        return tokens.get(idx);
    }

    private void parseHeaderToken(String headerText, List<KeyValue> headers, List<KeyValue> cookies, List<String> warnings) {
        int colon = headerText.indexOf(':');
        if (colon > 0) {
            String name = headerText.substring(0, colon).trim();
            String value = headerText.substring(colon + 1).trim();
            if (name.equalsIgnoreCase("Cookie")) {
                parseCookieToken(value, cookies, warnings);
            } else {
                headers.add(new KeyValue(name, value));
            }
            return;
        }
        // cURL syntax "Header;" sends an empty header
        if (headerText.endsWith(";") && headerText.length() > 1) {
            String name = headerText.substring(0, headerText.length() - 1).trim();
            headers.add(new KeyValue(name, ""));
            return;
        }
        warnings.add("忽略格式异常的请求头: " + headerText);
    }

    private void parseCookieToken(String cookieText, List<KeyValue> cookies, List<String> warnings) {
        if (cookieText == null || cookieText.isBlank()) {
            return;
        }
        if (!cookieText.contains("=")) {
            warnings.add("Cookie 参数似乎指向文件路径而非键值对，已忽略: " + cookieText);
            return;
        }
        String[] pairs = cookieText.split(";");
        for (String pair : pairs) {
            String trimmed = pair.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            int eq = trimmed.indexOf('=');
            if (eq > 0) {
                cookies.add(new KeyValue(trimmed.substring(0, eq).trim(), trimmed.substring(eq + 1).trim()));
            }
        }
    }

    private MultipartField parseMultipartField(String expr, boolean forceString) {
        int eq = expr.indexOf('=');
        if (eq <= 0) {
            throw new CurlParseException("multipart 表单参数格式错误（应为 key=value）: " + expr);
        }
        String name = expr.substring(0, eq).trim();
        String rest = expr.substring(eq + 1);

        String contentType = null;
        String fileName = null;

        // Parse optional directives like ;type=image/png;filename=avatar.png
        String[] segments = rest.split(";");
        String mainVal = segments[0];
        for (int i = 1; i < segments.length; i++) {
            String seg = segments[i].trim();
            if (seg.toLowerCase(Locale.ROOT).startsWith("type=")) {
                contentType = seg.substring(5).trim();
            } else if (seg.toLowerCase(Locale.ROOT).startsWith("filename=")) {
                fileName = unquote(seg.substring(9).trim());
            }
        }

        boolean isFile = !forceString && (mainVal.startsWith("@") || mainVal.startsWith("<"));
        if (isFile) {
            String filePath = unquote(mainVal.substring(1).trim());
            if (fileName == null || fileName.isBlank()) {
                try {
                    fileName = Paths.get(filePath).getFileName().toString();
                } catch (Exception e) {
                    int slash = Math.max(filePath.lastIndexOf('/'), filePath.lastIndexOf('\\'));
                    fileName = slash >= 0 ? filePath.substring(slash + 1) : filePath;
                }
            }
            return new MultipartField(name, filePath, true, fileName, contentType);
        }

        return new MultipartField(name, unquote(mainVal), false, null, contentType);
    }

    private AuthInfo extractAuth(
            String userCred,
            AuthType explicitUserAuthType,
            String urlUserInfo,
            List<KeyValue> rawHeaders,
            List<KeyValue> queryParams,
            List<KeyValue> cleanedHeaders,
            List<String> warnings
    ) {
        AuthInfo auth = null;

        // 1. Explicit -u / --user or URL userinfo
        String credSource = userCred != null ? userCred : urlUserInfo;
        if (credSource != null) {
            int colon = credSource.indexOf(':');
            String username = colon >= 0 ? credSource.substring(0, colon) : credSource;
            String password = colon >= 0 ? credSource.substring(colon + 1) : "";
            AuthType type = explicitUserAuthType != null ? explicitUserAuthType : AuthType.BASIC;
            if (type == AuthType.DIGEST || type == AuthType.NTLM) {
                warnings.add("检测到 " + type + " 认证，生成的客户端代码将保留凭据并附带适配说明");
            }
            String rawVal = type == AuthType.BASIC
                    ? "Basic " + Base64.getEncoder().encodeToString((username + ":" + password).getBytes(StandardCharsets.UTF_8))
                    : null;
            auth = new AuthInfo(type, username, password, null, "Authorization", null, rawVal);
        }

        // 2. Inspect headers for Authorization / API-Key
        for (KeyValue header : rawHeaders) {
            String lowerName = header.name().toLowerCase(Locale.ROOT);
            if ("authorization".equals(lowerName)) {
                if (auth != null) {
                    // Explicit -u already set; prefer Authorization header if -u wasn't explicit
                    cleanedHeaders.add(header);
                    continue;
                }
                auth = parseAuthorizationHeader(header.name(), header.value());
                continue;
            }
            if (auth == null && API_KEY_HEADER_NAMES.contains(lowerName)) {
                auth = new AuthInfo(
                        AuthType.API_KEY_HEADER,
                        null,
                        null,
                        header.value(),
                        header.name(),
                        null,
                        header.value()
                );
                continue;
            }
            cleanedHeaders.add(header);
        }

        // 3. Fallback: inspect query parameters for API Key (keep param in queryParams so URL stays exact)
        if (auth == null) {
            for (KeyValue qp : queryParams) {
                if (API_KEY_QUERY_NAMES.contains(qp.name().toLowerCase(Locale.ROOT))) {
                    auth = new AuthInfo(
                            AuthType.API_KEY_QUERY,
                            null,
                            null,
                            qp.value(),
                            null,
                            qp.name(),
                            null
                    );
                    break;
                }
            }
        }

        return auth != null ? auth : AuthInfo.none();
    }

    private AuthInfo parseAuthorizationHeader(String headerName, String value) {
        String trimmed = value == null ? "" : value.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.startsWith("bearer ")) {
            String token = trimmed.substring(7).trim();
            return new AuthInfo(AuthType.BEARER, null, null, token, headerName, null, trimmed);
        }
        if (lower.startsWith("basic ")) {
            String encoded = trimmed.substring(6).trim();
            try {
                String decoded = new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8);
                int colon = decoded.indexOf(':');
                String username = colon >= 0 ? decoded.substring(0, colon) : decoded;
                String password = colon >= 0 ? decoded.substring(colon + 1) : "";
                return new AuthInfo(AuthType.BASIC, username, password, null, headerName, null, trimmed);
            } catch (IllegalArgumentException e) {
                return new AuthInfo(AuthType.CUSTOM_HEADER, null, null, trimmed, headerName, null, trimmed);
            }
        }
        return new AuthInfo(AuthType.CUSTOM_HEADER, null, null, trimmed, headerName, null, trimmed);
    }

    private RequestBodyInfo buildRequestBody(
            List<DataItem> dataItems,
            List<MultipartField> multipartFields,
            List<KeyValue> headers,
            boolean jsonMode,
            List<String> warnings
    ) {
        String explicitContentType = findHeaderValue(headers, "Content-Type");

        if (!multipartFields.isEmpty()) {
            String ct = explicitContentType != null ? explicitContentType : "multipart/form-data";
            return new RequestBodyInfo(BodyType.MULTIPART, ct, null, List.of(), List.copyOf(multipartFields), null);
        }

        if (dataItems.isEmpty()) {
            return RequestBodyInfo.none();
        }

        // Single file reference via -d @file or --data-binary @file (not --data-raw)
        if (dataItems.size() == 1) {
            DataItem only = dataItems.get(0);
            if ((only.kind() == DataKind.STANDARD || only.kind() == DataKind.BINARY || only.kind() == DataKind.JSON)
                    && only.value().startsWith("@") && only.value().length() > 1) {
                String filePath = only.value().substring(1);
                String ct = explicitContentType != null
                        ? explicitContentType
                        : (only.kind() == DataKind.JSON ? "application/json" : "application/octet-stream");
                return new RequestBodyInfo(BodyType.BINARY_FILE, ct, null, List.of(), List.of(), filePath);
            }
        }

        boolean hasUrlencode = dataItems.stream().anyMatch(d -> d.kind() == DataKind.URLENCODE);
        String combined;
        if (hasUrlencode) {
            List<String> encodedParts = new ArrayList<>();
            for (DataItem item : dataItems) {
                if (item.kind() == DataKind.URLENCODE) {
                    KeyValue kv = parseUrlEncodeParam(item.value());
                    if (kv.name().isEmpty()) {
                        encodedParts.add(urlEncode(kv.value()));
                    } else {
                        encodedParts.add(urlEncode(kv.name()) + "=" + urlEncode(kv.value()));
                    }
                } else {
                    encodedParts.add(item.value());
                }
            }
            combined = String.join("&", encodedParts);
        } else {
            List<String> rawParts = dataItems.stream().map(DataItem::value).toList();
            combined = String.join("&", rawParts);
        }

        String lowerCt = explicitContentType != null ? explicitContentType.toLowerCase(Locale.ROOT) : "";

        // JSON detection
        if (jsonMode || lowerCt.contains("json") || (lowerCt.isEmpty() && isValidJson(combined))) {
            String ct = explicitContentType != null ? explicitContentType : "application/json";
            if (!isValidJson(combined)) {
                warnings.add("Content-Type 为 JSON，但请求体未能解析为标准 JSON，将作为原始 JSON 字符串保留");
            }
            return new RequestBodyInfo(BodyType.JSON, ct, combined, List.of(), List.of(), null);
        }

        // Form URL-encoded detection
        if (hasUrlencode || lowerCt.contains("application/x-www-form-urlencoded")
                || (lowerCt.isEmpty() && looksLikeFormUrlEncoded(combined))) {
            List<KeyValue> formFields = new ArrayList<>();
            parseQueryString(combined, formFields);
            String ct = explicitContentType != null ? explicitContentType : "application/x-www-form-urlencoded";
            return new RequestBodyInfo(BodyType.FORM_URLENCODED, ct, combined, List.copyOf(formFields), List.of(), null);
        }

        // Raw body fallback
        String ct = explicitContentType != null ? explicitContentType : "text/plain; charset=UTF-8";
        return new RequestBodyInfo(BodyType.RAW, ct, combined, List.of(), List.of(), null);
    }

    private String resolveMethod(String explicitMethod, boolean headRequest, boolean forceGet, boolean hasBody) {
        if (explicitMethod != null && !explicitMethod.isBlank()) {
            return explicitMethod;
        }
        if (headRequest) {
            return "HEAD";
        }
        if (forceGet) {
            return "GET";
        }
        return hasBody ? "POST" : "GET";
    }

    private ParsedUrl parseUrl(String rawUrl) {
        String candidate = rawUrl.trim();
        if (!candidate.matches("^[a-zA-Z][a-zA-Z0-9+.-]*://.*")) {
            candidate = "http://" + candidate;
        }

        // Separate query string manually first to preserve unencoded characters gracefully
        String withoutFragment = candidate;
        int hashIdx = withoutFragment.indexOf('#');
        if (hashIdx >= 0) {
            withoutFragment = withoutFragment.substring(0, hashIdx);
        }

        String basePart = withoutFragment;
        String rawQuery = null;
        int qIdx = withoutFragment.indexOf('?');
        if (qIdx >= 0) {
            basePart = withoutFragment.substring(0, qIdx);
            rawQuery = withoutFragment.substring(qIdx + 1);
        }

        URI uri;
        try {
            uri = URI.create(encodeUnsafeUriChars(basePart));
        } catch (IllegalArgumentException e) {
            throw new CurlParseException("URL 格式不合法: " + rawUrl, e);
        }

        String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase(Locale.ROOT) : "http";
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new CurlParseException("无法从 URL 中解析主机名: " + rawUrl);
        }
        int rawPort = uri.getPort();
        Integer port = rawPort > 0 ? rawPort : null;
        String path = (uri.getRawPath() == null || uri.getRawPath().isEmpty()) ? "/" : uri.getRawPath();
        String userInfo = uri.getUserInfo();

        StringBuilder baseUrlBuilder = new StringBuilder();
        baseUrlBuilder.append(scheme).append("://").append(host);
        if (port != null) {
            baseUrlBuilder.append(':').append(port);
        }
        baseUrlBuilder.append(path);

        List<KeyValue> queryParams = new ArrayList<>();
        if (rawQuery != null && !rawQuery.isEmpty()) {
            parseQueryString(rawQuery, queryParams);
        }

        return new ParsedUrl(scheme, host, port, path, baseUrlBuilder.toString(), userInfo, queryParams);
    }

    private void parseQueryString(String query, List<KeyValue> target) {
        if (query == null || query.isEmpty()) {
            return;
        }
        String[] pairs = query.split("&");
        for (String pair : pairs) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            if (eq >= 0) {
                String k = urlDecode(pair.substring(0, eq));
                String v = urlDecode(pair.substring(eq + 1));
                target.add(new KeyValue(k, v));
            } else {
                target.add(new KeyValue(urlDecode(pair), ""));
            }
        }
    }

    private KeyValue parseUrlEncodeParam(String expr) {
        int eq = expr.indexOf('=');
        if (eq >= 0) {
            return new KeyValue(expr.substring(0, eq), expr.substring(eq + 1));
        }
        return new KeyValue("", expr);
    }

    private String buildFullUrl(String baseUrl, List<KeyValue> queryParams) {
        if (queryParams.isEmpty()) {
            return baseUrl;
        }
        StringBuilder sb = new StringBuilder(baseUrl);
        sb.append('?');
        for (int i = 0; i < queryParams.size(); i++) {
            if (i > 0) {
                sb.append('&');
            }
            KeyValue kv = queryParams.get(i);
            sb.append(urlEncode(kv.name())).append('=').append(urlEncode(kv.value()));
        }
        return sb.toString();
    }

    private boolean isValidJson(String content) {
        if (content == null) {
            return false;
        }
        String trimmed = content.trim();
        if (!(trimmed.startsWith("{") && trimmed.endsWith("}"))
                && !(trimmed.startsWith("[") && trimmed.endsWith("]"))) {
            return false;
        }
        try {
            JsonNode node = OBJECT_MAPPER.readTree(trimmed);
            return node != null && (node.isObject() || node.isArray());
        } catch (Exception e) {
            return false;
        }
    }

    private boolean looksLikeFormUrlEncoded(String content) {
        if (content == null || content.isBlank()) {
            return false;
        }
        String trimmed = content.trim();
        if (trimmed.startsWith("{") || trimmed.startsWith("[") || trimmed.startsWith("<")) {
            return false;
        }
        return trimmed.contains("=") && !trimmed.contains("\n");
    }

    private boolean looksLikeUrl(String token) {
        return token.startsWith("http://") || token.startsWith("https://") || token.startsWith("localhost");
    }

    private boolean hasHeader(List<KeyValue> headers, String name) {
        return headers.stream().anyMatch(h -> h.name().equalsIgnoreCase(name));
    }

    private String findHeaderValue(List<KeyValue> headers, String name) {
        return headers.stream()
                .filter(h -> h.name().equalsIgnoreCase(name))
                .map(KeyValue::value)
                .reduce((first, second) -> second)
                .orElse(null);
    }

    private Double parsePositiveDouble(String raw, String flag) {
        try {
            double val = Double.parseDouble(raw.trim());
            if (val <= 0) {
                throw new CurlParseException("选项 " + flag + " 的数值必须大于 0: " + raw);
            }
            return val;
        } catch (NumberFormatException e) {
            throw new CurlParseException("选项 " + flag + " 的数值格式无效: " + raw, e);
        }
    }

    private String encodeUnsafeUriChars(String uri) {
        return uri.replace(" ", "%20")
                .replace("{", "%7B")
                .replace("}", "%7D")
                .replace("|", "%7C")
                .replace("^", "%5E")
                .replace("[", "%5B")
                .replace("]", "%5D");
    }

    private String urlDecode(String s) {
        try {
            return URLDecoder.decode(s, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return s;
        }
    }

    private String urlEncode(String s) {
        return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8);
    }

    private String unquote(String s) {
        if (s.length() >= 2 && ((s.startsWith("\"") && s.endsWith("\"")) || (s.startsWith("'") && s.endsWith("'")))) {
            return s.substring(1, s.length() - 1);
        }
        return s;
    }

    private enum DataKind {
        STANDARD, RAW, BINARY, URLENCODE, JSON
    }

    private record DataItem(String value, DataKind kind) {
    }

    private record ParsedUrl(
            String scheme,
            String host,
            Integer port,
            String path,
            String baseUrl,
            String userInfo,
            List<KeyValue> queryParams
    ) {
    }
}
