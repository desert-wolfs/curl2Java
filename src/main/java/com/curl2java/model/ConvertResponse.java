package com.curl2java.model;

import java.util.List;

/**
 * 转换接口输出数据结构。
 *
 * @param clientType           使用的目标 HTTP 客户端类型
 * @param packageName          生成代码的包名
 * @param className            主类名
 * @param methodName           主方法名
 * @param primaryCode          主 Java 源代码（直接复制即可使用）
 * @param files                生成的全部 Java 文件列表
 * @param requiredDependencies 使用该代码所需的 Gradle/Maven 依赖提示
 * @param parsedSpec           解析后的 cURL 结构化中间表示
 * @param verification         转换结果准确性校验报告（verify=false 时为 null）
 */
public record ConvertResponse(
        ClientType clientType,
        String packageName,
        String className,
        String methodName,
        String primaryCode,
        List<GeneratedFile> files,
        List<String> requiredDependencies,
        CurlRequestSpec parsedSpec,
        VerificationReport verification
) {
}
