package com.curl2java.model;

import java.util.List;

/**
 * 解析 cURL 命令后的标准化中间表示（IR：Intermediate Representation）。
 * 所有代码生成器与校验器均围绕该核心数据结构运作。
 *
 * @param rawCurl       原始 cURL 命令文本
 * @param method        规范化后的 HTTP 方法（GET/POST/PUT/DELETE/PATCH/HEAD/OPTIONS 等）
 * @param fullUrl       完整请求 URL（包含 query 参数）
 * @param baseUrl       剥离 query 后的基础 URL（scheme + host + port + path）
 * @param scheme        协议（http / https）
 * @param host          主机名
 * @param port          端口（默认端口时为 null）
 * @param path          请求路径（默认 "/"）
 * @param queryParams   按出现顺序保存的查询参数列表（允许同名多值）
 * @param headers       解析后的请求头列表（已排除认证器单独提取且重复冗余前的原始头信息）
 * @param cookies       通过 -b / --cookie 或 Cookie 请求头解析出的 Cookie 列表
 * @param auth          结构化认证信息
 * @param body          结构化请求体信息
 * @param options       网络与客户端控制选项
 * @param warnings      解析过程中发现的告警或忽略项（如不支持的终端展示类参数）
 * @param ignoredFlags  被安全忽略但不影响接口语义的 cURL 选项（如 -s, -v, -i）
 */
public record CurlRequestSpec(
        String rawCurl,
        String method,
        String fullUrl,
        String baseUrl,
        String scheme,
        String host,
        Integer port,
        String path,
        List<KeyValue> queryParams,
        List<KeyValue> headers,
        List<KeyValue> cookies,
        AuthInfo auth,
        RequestBodyInfo body,
        RequestOptions options,
        List<String> warnings,
        List<String> ignoredFlags
) {
}
