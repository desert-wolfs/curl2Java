package com.curl2java.model;

/**
 * 支持生成的目标 Java HTTP 客户端类型。
 */
public enum ClientType {
    /**
     * JDK 标准库 java.net.http.HttpClient（零第三方依赖，支持 JDK 11+ / JDK 25）。
     */
    JDK_HTTP_CLIENT("JDK HttpClient", "零外部依赖，基于 java.net.http.HttpClient"),

    /**
     * Spring Boot 3.2+ 推荐的同步流畅 API 客户端。
     */
    SPRING_REST_CLIENT("Spring RestClient", "基于 Spring Framework 6.1+ RestClient"),

    /**
     * 广泛使用的 OkHttp3 客户端。
     */
    OKHTTP3("OkHttp3", "基于 Square OkHttp3"),

    /**
     * Spring 6 声明式 HTTP 接口（@HttpExchange + HttpServiceProxyFactory）。
     */
    SPRING_HTTP_EXCHANGE("Spring @HttpExchange", "Spring 声明式 HTTP 接口与代理配置");

    private final String displayName;
    private final String description;

    ClientType(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDescription() {
        return description;
    }
}
