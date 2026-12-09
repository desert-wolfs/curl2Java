package com.curl2java.generator;

/**
 * 代码生成上下文配置。
 *
 * @param packageName       目标 Java 包名
 * @param className         主类名或接口名
 * @param methodName        主方法名
 * @param includeComments   是否生成详细中文注释
 * @param encapsulateParams 是否生成独立的参数/请求体封装 DTO
 */
public record GenerationContext(
        String packageName,
        String className,
        String methodName,
        boolean includeComments,
        boolean encapsulateParams
) {
}
