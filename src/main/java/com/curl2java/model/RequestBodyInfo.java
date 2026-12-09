package com.curl2java.model;

import java.util.List;

/**
 * 结构化请求体模型。
 *
 * @param type            请求体类型
 * @param contentType     请求体 Content-Type（若命令中未显式指定则自动推断）
 * @param rawContent      原始字符串内容（JSON、RAW 或拼接后的表单串）
 * @param formFields      application/x-www-form-urlencoded 表单字段列表
 * @param multipartFields multipart/form-data 表单字段列表
 * @param filePath        通过 @file 或 --data-binary @file 指定的本地文件路径
 */
public record RequestBodyInfo(
        BodyType type,
        String contentType,
        String rawContent,
        List<KeyValue> formFields,
        List<MultipartField> multipartFields,
        String filePath
) {
    public static RequestBodyInfo none() {
        return new RequestBodyInfo(BodyType.NONE, null, null, List.of(), List.of(), null);
    }
}
