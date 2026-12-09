package com.curl2java.generator;

import com.curl2java.model.ClientType;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 代码生成器注册中心，按 {@link ClientType} 路由到对应的实现。
 */
@Component
public class CodeGeneratorRegistry {

    private final Map<ClientType, CodeGenerator> generators = new EnumMap<>(ClientType.class);

    public CodeGeneratorRegistry(List<CodeGenerator> generatorList) {
        for (CodeGenerator generator : generatorList) {
            generators.put(generator.supportedType(), generator);
        }
    }

    public CodeGenerator get(ClientType clientType) {
        CodeGenerator generator = generators.get(clientType);
        if (generator == null) {
            throw new IllegalArgumentException("暂不支持的客户端类型: " + clientType);
        }
        return generator;
    }
}
