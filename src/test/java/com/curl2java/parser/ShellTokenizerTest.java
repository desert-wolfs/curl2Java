package com.curl2java.parser;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ShellTokenizerTest {

    private final ShellTokenizer tokenizer = new ShellTokenizer();

    @Test
    void shouldTokenizePosixLineContinuationsAndQuotes() {
        String cmd = """
                curl -X POST 'https://api.example.com/v1/items?a=1&b=2' \\
                  -H "Content-Type: application/json" \\
                  -d '{"name":"hello world","escaped":"a\\"b"}'""";

        List<String> tokens = tokenizer.tokenize(cmd);

        assertThat(tokens).containsExactly(
                "curl", "-X", "POST", "https://api.example.com/v1/items?a=1&b=2",
                "-H", "Content-Type: application/json",
                "-d", "{\"name\":\"hello world\",\"escaped\":\"a\\\"b\"}"
        );
    }

    @Test
    void shouldSupportAnsiCQuoting() {
        String cmd = "curl https://example.com -d $'line1\\nline2\\t\\u4e2d'";
        List<String> tokens = tokenizer.tokenize(cmd);

        assertThat(tokens).containsExactly("curl", "https://example.com", "-d", "line1\nline2\t中");
    }

    @Test
    void shouldSupportWindowsCmdCaretContinuationsAndEscapes() {
        String cmd = """
                curl ^"https://api.example.com/v1/hooks^" ^
                  -H ^"X-Test: a^&b^" ^
                  --data-raw ^"{\\"ok\\":true}^" """;

        List<String> tokens = tokenizer.tokenize(cmd);

        assertThat(tokens).containsExactly(
                "curl", "https://api.example.com/v1/hooks",
                "-H", "X-Test: a&b",
                "--data-raw", "{\"ok\":true}"
        );
    }

    @Test
    void shouldThrowOnUnclosedQuotes() {
        assertThatThrownBy(() -> tokenizer.tokenize("curl 'https://example.com"))
                .isInstanceOf(CurlParseException.class)
                .hasMessageContaining("单引号未闭合");

        assertThatThrownBy(() -> tokenizer.tokenize("curl \"https://example.com"))
                .isInstanceOf(CurlParseException.class)
                .hasMessageContaining("双引号未闭合");
    }
}
