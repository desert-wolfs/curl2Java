package com.curl2java.verifier;

import com.curl2java.model.GeneratedFile;
import org.springframework.stereotype.Component;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.FileObject;
import javax.tools.ForwardingJavaFileManager;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * 第 1 层校验器（STATIC_COMPILE）：使用 JDK 内置 {@link JavaCompiler} 对生成的全部 Java 文件进行内存编译。
 * <p>
 * 同时兼容 Gradle 直接运行/测试与 Spring Boot 打包后的 executable fat JAR（自动提取 BOOT-INF/lib 依赖作为 javac classpath）。
 */
@Component
public class InMemoryJavaCompiler {

    private volatile String cachedClasspath;

    public CompileResult compile(String packageName, List<GeneratedFile> files) {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            return new CompileResult(false, List.of("当前运行时未提供 JDK JavaCompiler（请确认使用 JDK 而非 JRE 运行）"), Map.of());
        }

        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        List<JavaFileObject> compilationUnits = new ArrayList<>();
        for (GeneratedFile gf : files) {
            String fullName = packageName + "." + gf.className();
            compilationUnits.add(new InMemorySourceFile(fullName, gf.content()));
        }

        Map<String, byte[]> compiledClasses = new LinkedHashMap<>();

        try (StandardJavaFileManager stdManager = compiler.getStandardFileManager(diagnostics, Locale.ROOT, StandardCharsets.UTF_8);
             InMemoryClassFileManager memManager = new InMemoryClassFileManager(stdManager, compiledClasses)) {

            List<String> options = new ArrayList<>();
            options.add("-encoding");
            options.add("UTF-8");
            options.add("-parameters");
            options.add("-proc:none");
            String cp = resolveCompilerClasspath();
            if (!cp.isBlank()) {
                options.add("-classpath");
                options.add(cp);
            }

            JavaCompiler.CompilationTask task = compiler.getTask(
                    null, memManager, diagnostics, options, null, compilationUnits
            );
            boolean success = Boolean.TRUE.equals(task.call());

            List<String> messages = new ArrayList<>();
            for (Diagnostic<? extends JavaFileObject> d : diagnostics.getDiagnostics()) {
                if (d.getKind() == Diagnostic.Kind.ERROR || d.getKind() == Diagnostic.Kind.WARNING) {
                    String srcName = d.getSource() != null ? d.getSource().getName() : "<unknown>";
                    messages.add(String.format("[%s] %s:%d - %s",
                            d.getKind(), srcName, d.getLineNumber(), d.getMessage(Locale.ROOT)));
                }
            }

            return new CompileResult(success, List.copyOf(messages), Map.copyOf(compiledClasses));
        } catch (IOException e) {
            return new CompileResult(false, List.of("内存编译异常: " + e.getMessage()), Map.of());
        }
    }

    private String resolveCompilerClasspath() {
        if (cachedClasspath != null) {
            return cachedClasspath;
        }
        synchronized (this) {
            if (cachedClasspath != null) {
                return cachedClasspath;
            }
            Set<String> entries = new LinkedHashSet<>();
            String sysCp = System.getProperty("java.class.path", "");
            for (String item : sysCp.split(File.pathSeparator)) {
                if (!item.isBlank()) {
                    entries.add(item);
                }
            }

            // If running from a Spring Boot fat jar (single jar on classpath containing BOOT-INF/lib/),
            // extract nested dependency jars into a temporary cache directory so javac can read them.
            if (entries.size() == 1) {
                String only = entries.iterator().next();
                if (only.endsWith(".jar") && Files.isRegularFile(Path.of(only))) {
                    extractBootInfLibsIfPresent(Path.of(only), entries);
                }
            } else {
                // Also ensure key classes' code sources are present if resolved via custom classloader
                addCodeSourceIfFile(org.springframework.web.client.RestClient.class, entries);
                addCodeSourceIfFile(okhttp3.OkHttpClient.class, entries);
                addCodeSourceIfFile(com.fasterxml.jackson.databind.ObjectMapper.class, entries);
            }

            cachedClasspath = String.join(File.pathSeparator, entries);
            return cachedClasspath;
        }
    }

    private void addCodeSourceIfFile(Class<?> clazz, Set<String> entries) {
        try {
            CodeSource cs = clazz.getProtectionDomain().getCodeSource();
            if (cs != null && cs.getLocation() != null) {
                URL url = cs.getLocation();
                if ("file".equals(url.getProtocol())) {
                    entries.add(Path.of(url.toURI()).toString());
                }
            }
        } catch (Exception ignored) {
            // Best effort
        }
    }

    private void extractBootInfLibsIfPresent(Path fatJarPath, Set<String> entries) {
        try (JarFile jarFile = new JarFile(fatJarPath.toFile())) {
            boolean hasBootInf = jarFile.getEntry("BOOT-INF/lib/") != null;
            if (!hasBootInf) {
                return;
            }
            Path tempDir = Files.createTempDirectory("curl2java-javac-cp-");
            tempDir.toFile().deleteOnExit();

            Enumeration<JarEntry> en = jarFile.entries();
            while (en.hasMoreElements()) {
                JarEntry entry = en.nextElement();
                String name = entry.getName();
                if (name.startsWith("BOOT-INF/lib/") && name.endsWith(".jar") && !entry.isDirectory()) {
                    String fileName = name.substring("BOOT-INF/lib/".length());
                    Path out = tempDir.resolve(fileName);
                    try (InputStream is = jarFile.getInputStream(entry)) {
                        Files.copy(is, out);
                    }
                    out.toFile().deleteOnExit();
                    entries.add(out.toString());
                }
            }
        } catch (IOException ignored) {
            // Fall back to default classpath
        }
    }

    public record CompileResult(
            boolean success,
            List<String> diagnostics,
            Map<String, byte[]> compiledClasses
    ) {
    }

    private static final class InMemorySourceFile extends SimpleJavaFileObject {
        private final String code;

        InMemorySourceFile(String className, String code) {
            super(URI.create("string:///" + className.replace('.', '/') + Kind.SOURCE.extension), Kind.SOURCE);
            this.code = code;
        }

        @Override
        public CharSequence getCharContent(boolean ignoreEncodingErrors) {
            return code;
        }
    }

    private static final class InMemoryClassFile extends SimpleJavaFileObject {
        private final String className;
        private final Map<String, byte[]> store;

        InMemoryClassFile(String className, Kind kind, Map<String, byte[]> store) {
            super(URI.create("mem:///" + className.replace('.', '/') + kind.extension), kind);
            this.className = className;
            this.store = store;
        }

        @Override
        public OutputStream openOutputStream() {
            return new ByteArrayOutputStream() {
                @Override
                public void close() throws IOException {
                    super.close();
                    store.put(className, toByteArray());
                }
            };
        }
    }

    private static final class InMemoryClassFileManager extends ForwardingJavaFileManager<StandardJavaFileManager> {
        private final Map<String, byte[]> compiledClasses;

        InMemoryClassFileManager(StandardJavaFileManager fileManager, Map<String, byte[]> compiledClasses) {
            super(fileManager);
            this.compiledClasses = compiledClasses;
        }

        @Override
        public JavaFileObject getJavaFileForOutput(Location location, String className, JavaFileObject.Kind kind, FileObject sibling) {
            return new InMemoryClassFile(className, kind, compiledClasses);
        }
    }
}
