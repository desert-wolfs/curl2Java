package com.curl2java.model;

/**
 * 从 cURL 解析出的网络传输与客户端行为控制选项。
 *
 * @param insecure              是否跳过 TLS 证书校验（-k / --insecure）
 * @param followRedirects       是否自动跟随重定向（-L / --location）
 * @param compressed            是否请求压缩响应（--compressed）
 * @param connectTimeoutSeconds 连接超时时间（秒，--connect-timeout）
 * @param maxTimeSeconds        请求总超时时间（秒，-m / --max-time）
 * @param proxyUrl              代理地址（-x / --proxy）
 * @param proxyUser             代理认证（-U / --proxy-user）
 * @param httpVersion           显式指定的 HTTP 协议版本（如 HTTP/1.1、HTTP/2）
 */
public record RequestOptions(
        boolean insecure,
        boolean followRedirects,
        boolean compressed,
        Double connectTimeoutSeconds,
        Double maxTimeSeconds,
        String proxyUrl,
        String proxyUser,
        String httpVersion
) {
    public static RequestOptions defaults() {
        return new RequestOptions(false, false, false, null, null, null, null, null);
    }
}
