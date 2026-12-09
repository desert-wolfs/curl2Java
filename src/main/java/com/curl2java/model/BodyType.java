package com.curl2java.model;

/**
 * 请求体内容类型分类。
 */
public enum BodyType {
    NONE,
    JSON,
    FORM_URLENCODED,
    MULTIPART,
    RAW,
    BINARY_FILE
}
