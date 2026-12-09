package com.curl2java.model;

import java.util.List;

/**
 * 转换准确性综合校验报告。
 *
 * @param overallPassed  是否全部必选校验项通过
 * @param compilePassed  内存 javac 编译校验是否通过
 * @param semanticPassed 语义一致性比对是否通过
 * @param loopbackPassed 本地回环（Mock Server 实发请求）校验是否通过（未执行时为 null）
 * @param checks         所有校验项明细列表
 */
public record VerificationReport(
        boolean overallPassed,
        boolean compilePassed,
        boolean semanticPassed,
        Boolean loopbackPassed,
        List<VerificationCheck> checks
) {
}
