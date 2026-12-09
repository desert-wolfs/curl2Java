package com.curl2java.model;

/**
 * 单个生成的 Java 源文件描述（当支持声明式接口或独立 DTO 时可包含多个文件）。
 *
 * @param fileName  文件名（如 OrderApiClient.java）
 * @param className 类或接口名
 * @param role      文件职责说明（如 CLIENT / INTERFACE / CONFIG / DTO）
 * @param content   完整的 Java 源码内容
 */
public record GeneratedFile(
        String fileName,
        String className,
        String role,
        String content
) {
}
