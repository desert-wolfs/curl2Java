package com.curl2java.controller;

import com.curl2java.model.ConvertRequest;
import com.curl2java.model.ConvertResponse;
import com.curl2java.model.CurlRequestSpec;
import com.curl2java.service.Curl2JavaService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * cURL 转 Java REST API 控制器。
 */
@RestController
@RequestMapping("/api/v1")
public class Curl2JavaController {

    private final Curl2JavaService service;

    public Curl2JavaController(Curl2JavaService service) {
        this.service = service;
    }

    /**
     * 将 cURL 命令转换为 Java 接口调用代码，并可选执行三层准确性校验。
     */
    @PostMapping("/convert")
    public ConvertResponse convert(@Valid @RequestBody ConvertRequest request) {
        return service.convert(request);
    }

    /**
     * 仅解析 cURL 命令，返回结构化中间表示 {@link CurlRequestSpec}。
     */
    @PostMapping("/parse")
    public CurlRequestSpec parse(@Valid @RequestBody ParseOnlyRequest request) {
        return service.parseOnly(request.curl());
    }

    /**
     * 查询支持的 Java HTTP 客户端类型列表。
     */
    @GetMapping("/clients")
    public List<Map<String, String>> clients() {
        return service.getClientTypes();
    }

    /**
     * 获取内置示例 cURL 命令列表。
     */
    @GetMapping("/samples")
    public List<Map<String, String>> samples() {
        return service.getSamples();
    }

    /**
     * 查询工具能力、支持的 cURL 语法范围与校验体系说明。
     */
    @GetMapping("/capabilities")
    public Map<String, Object> capabilities() {
        return service.getCapabilities();
    }

    public record ParseOnlyRequest(@NotBlank(message = "cURL 命令不能为空") String curl) {
    }
}
