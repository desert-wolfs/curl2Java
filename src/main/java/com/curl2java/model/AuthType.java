package com.curl2java.model;

/**
 * 从 cURL 命令中识别的认证方式。
 */
public enum AuthType {
    NONE,
    BASIC,
    BEARER,
    API_KEY_HEADER,
    API_KEY_QUERY,
    DIGEST,
    NTLM,
    CUSTOM_HEADER
}
