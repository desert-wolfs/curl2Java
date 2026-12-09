package com.curl2java.model;

/**
 * 单项校验检查结果。
 *
 * @param name    检查项名称
 * @param layer   所属校验层级（STATIC_COMPILE / SEMANTIC_DIFF / LIVE_LOOPBACK）
 * @param passed  是否通过
 * @param message 简要说明
 * @param detail  详细信息或诊断输出
 */
public record VerificationCheck(
        String name,
        String layer,
        boolean passed,
        String message,
        String detail
) {
}
