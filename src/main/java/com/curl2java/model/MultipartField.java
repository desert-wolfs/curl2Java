package com.curl2java.model;

/**
 * multipart/form-data 表单项定义。
 *
 * @param name        表单字段名
 * @param value       文本值或文件路径（当 isFile=true 时为文件路径）
 * @param isFile      是否为文件上传字段（如 -F "file=@/path/to/a.png"）
 * @param fileName    显式指定或推断的上传文件名
 * @param contentType 显式指定的 MIME 类型（如 ;type=image/png）
 */
public record MultipartField(
        String name,
        String value,
        boolean isFile,
        String fileName,
        String contentType
) {
}
