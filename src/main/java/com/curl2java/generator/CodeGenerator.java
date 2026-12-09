package com.curl2java.generator;

import com.curl2java.model.ClientType;
import com.curl2java.model.CurlRequestSpec;
import com.curl2java.model.GeneratedFile;

import java.util.List;

/**
 * 目标 Java HTTP 客户端代码生成器统一接口。
 */
public interface CodeGenerator {

    ClientType supportedType();

    List<GeneratedFile> generate(CurlRequestSpec spec, GenerationContext context);

    List<String> requiredDependencies(CurlRequestSpec spec);
}
