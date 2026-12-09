package com.curl2java.verifier;

import com.curl2java.model.ClientType;
import com.curl2java.model.CurlRequestSpec;
import com.curl2java.model.GeneratedFile;
import com.curl2java.model.VerificationCheck;
import com.curl2java.model.VerificationReport;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 转换结果三层准确性综合校验协调器：
 * <ol>
 *   <li>STATIC_COMPILE：调用 JDK 内置 javac 对生成代码进行内存编译校验</li>
 *   <li>SEMANTIC_DIFF：逐项比对生成代码与 cURL 解析 IR 的语义覆盖度</li>
 *   <li>LIVE_LOOPBACK：启动本地随机端口回环 Mock Server，实际执行编译后的生成代码并抓包比对真实 HTTP 报文</li>
 * </ol>
 */
@Component
public class ConversionVerifier {

    private final InMemoryJavaCompiler compiler;
    private final SemanticConsistencyChecker semanticChecker;
    private final LiveLoopbackVerifier loopbackVerifier;

    public ConversionVerifier(
            InMemoryJavaCompiler compiler,
            SemanticConsistencyChecker semanticChecker,
            LiveLoopbackVerifier loopbackVerifier
    ) {
        this.compiler = compiler;
        this.semanticChecker = semanticChecker;
        this.loopbackVerifier = loopbackVerifier;
    }

    public VerificationReport verify(
            CurlRequestSpec spec,
            ClientType clientType,
            String packageName,
            String className,
            String methodName,
            List<GeneratedFile> files
    ) {
        List<VerificationCheck> allChecks = new ArrayList<>();

        // Layer 1: Static in-memory compilation
        InMemoryJavaCompiler.CompileResult compileResult = compiler.compile(packageName, files);
        allChecks.add(new VerificationCheck(
                "JDK 25 内存编译校验（javac）",
                "STATIC_COMPILE",
                compileResult.success(),
                compileResult.success()
                        ? "全部 " + files.size() + " 个生成文件一次性编译通过，产出 " + compileResult.compiledClasses().size() + " 个字节码类"
                        : "生成代码存在编译错误，请查看诊断信息",
                compileResult.diagnostics().isEmpty() ? null : String.join("\n", compileResult.diagnostics())
        ));

        // Layer 2: Semantic consistency diff
        List<VerificationCheck> semanticChecks = semanticChecker.check(spec, clientType, files);
        allChecks.addAll(semanticChecks);
        boolean semanticPassed = semanticChecks.stream().allMatch(VerificationCheck::passed);

        // Layer 3: Live loopback HTTP verification (only when compilation succeeded)
        Boolean loopbackPassed = null;
        if (compileResult.success()) {
            LiveLoopbackVerifier.LoopbackResult loopbackResult = loopbackVerifier.verify(
                    spec, clientType, packageName, className, methodName, compileResult.compiledClasses()
            );
            loopbackPassed = loopbackResult.passed();
            allChecks.addAll(loopbackResult.checks());
        } else {
            allChecks.add(new VerificationCheck(
                    "本地回环实发校验",
                    "LIVE_LOOPBACK",
                    false,
                    "由于静态编译未通过，跳过本地回环实发校验",
                    null
            ));
        }

        boolean overallPassed = compileResult.success()
                && semanticPassed
                && (loopbackPassed == null || loopbackPassed);

        return new VerificationReport(
                overallPassed,
                compileResult.success(),
                semanticPassed,
                loopbackPassed,
                List.copyOf(allChecks)
        );
    }
}
