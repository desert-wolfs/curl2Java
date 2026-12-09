package com.curl2java.model;

/**
 * 保留顺序且允许重复键的键值对结构（用于查询参数、请求头、Cookie、表单字段）。
 *
 * @param name  键名
 * @param value 键值
 */
public record KeyValue(String name, String value) {
}
