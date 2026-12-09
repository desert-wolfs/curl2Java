package com.curl2java.parser;

/**
 * cURL 命令词法或语法解析异常。
 */
public class CurlParseException extends RuntimeException {

    public CurlParseException(String message) {
        super(message);
    }

    public CurlParseException(String message, Throwable cause) {
        super(message, cause);
    }
}
