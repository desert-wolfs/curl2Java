package com.curl2java.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * 转换接口输入数据结构。
 *
 * @param curl              待转换的 cURL 命令字符串（必填）
 * @param clientType        目标 HTTP 客户端类型（默认 JDK_HTTP_CLIENT）
 * @param packageName       生成代码所属包名（默认 com.example.client）
 * @param className         生成类名（为空时根据 URL 路径自动推导）
 * @param methodName        生成接口方法名（为空时根据 HTTP 方法 + 路径自动推导）
 * @param includeComments   是否生成详细中文 Javadoc 与行内注释（默认 true）
 * @param encapsulateParams 是否将请求头、查询参数、请求体封装为独立的 Record/DTO 参数对象（默认 true）
 * @param verify            是否执行转换准确性校验（语法编译 + 语义回环校验，默认 true）
 */
public record ConvertRequest(
        @NotBlank(message = "cURL 命令不能为空")
        String curl,

        ClientType clientType,

        @Pattern(
                regexp = "^$|^[a-zA-Z_][a-zA-Z0-9_]*(\\.[a-zA-Z_][a-zA-Z0-9_]*)*$",
                message = "包名格式不合法"
        )
        String packageName,

        @Pattern(
                regexp = "^$|^[A-Z][a-zA-Z0-9_]*$",
                message = "类名必须为大驼峰合法 Java 标识符"
        )
        String className,

        @Pattern(
                regexp = "^$|^[a-z][a-zA-Z0-9_]*$",
                message = "方法名必须为小驼峰合法 Java 标识符"
        )
        String methodName,

        Boolean includeComments,
        Boolean encapsulateParams,
        Boolean verify
) {
    public ClientType resolvedClientType() {
        return clientType != null ? clientType : ClientType.JDK_HTTP_CLIENT;
    }

    public String resolvedPackageName() {
        return (packageName == null || packageName.isBlank()) ? "com.example.client" : packageName.trim();
    }

    public boolean resolvedIncludeComments() {
        return includeComments == null || includeComments;
    }

    public boolean resolvedEncapsulateParams() {
        return encapsulateParams == null || encapsulateParams;
    }

    public boolean resolvedVerify() {
        return verify == null || verify;
    }
}
