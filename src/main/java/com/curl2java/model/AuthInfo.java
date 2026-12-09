package com.curl2java.model;

/**
 * 结构化认证信息。
 *
 * @param type           认证类型
 * @param username       用户名（Basic/Digest/NTLM）
 * @param password       密码（Basic/Digest/NTLM）
 * @param token          令牌或 API Key 值
 * @param headerName     认证请求头名（如 Authorization、X-API-Key）
 * @param queryParamName 当采用 Query 传递 API Key 时的参数名
 * @param rawHeaderValue 原始认证头值（便于回环对比与兼容自定义 Scheme）
 */
public record AuthInfo(
        AuthType type,
        String username,
        String password,
        String token,
        String headerName,
        String queryParamName,
        String rawHeaderValue
) {
    public static AuthInfo none() {
        return new AuthInfo(AuthType.NONE, null, null, null, null, null, null);
    }
}
