package com.curl2java.parser;

import java.util.ArrayList;
import java.util.List;

/**
 * 兼容 POSIX Shell（Bash/Zsh）、ANSI-C 引用（$'...'）以及 Windows CMD（^ 续行与转义）的 cURL 词法分析器。
 * <p>
 * 支持：
 * <ul>
 *   <li>多行续行符：{@code \ + 换行}（Linux/macOS）与 {@code ^ + 换行}（Windows CMD）</li>
 *   <li>单引号字面量：{@code '...'}</li>
 *   <li>双引号转义：{@code "..."}（支持 {@code \"}, {@code \\}, {@code \$}, {@code \`}, 以及 CMD 风格 {@code ^"}）</li>
 *   <li>ANSI-C 引号：{@code $'...'}（支持 {@code \n}, {@code \r}, {@code \t}, {@code \'}, {@code \\}, {@code \xHH}, Unicode 转义）</li>
 *   <li>相邻引用片段自动拼接（如 {@code 'foo'"bar"} 合并为单个 token {@code foobar}）</li>
 * </ul>
 */
public class ShellTokenizer {

    public List<String> tokenize(String rawInput) {
        if (rawInput == null || rawInput.isBlank()) {
            throw new CurlParseException("cURL 命令不能为空");
        }

        String normalized = normalizeLineContinuations(rawInput);
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean tokenStarted = false;

        int i = 0;
        int len = normalized.length();
        while (i < len) {
            char c = normalized.charAt(i);

            if (Character.isWhitespace(c)) {
                if (tokenStarted) {
                    tokens.add(current.toString());
                    current.setLength(0);
                    tokenStarted = false;
                }
                i++;
                continue;
            }

            // ANSI-C quoting: $'...'
            if (c == '$' && i + 1 < len && normalized.charAt(i + 1) == '\'') {
                tokenStarted = true;
                i += 2;
                boolean closed = false;
                while (i < len) {
                    char sc = normalized.charAt(i);
                    if (sc == '\'') {
                        closed = true;
                        i++;
                        break;
                    }
                    if (sc == '\\' && i + 1 < len) {
                        i = appendAnsiCEscape(normalized, i + 1, current);
                    } else {
                        current.append(sc);
                        i++;
                    }
                }
                if (!closed) {
                    throw new CurlParseException("ANSI-C 单引号未闭合（$'...'）");
                }
                continue;
            }

            // Single quotes: '...'
            if (c == '\'') {
                tokenStarted = true;
                i++;
                boolean closed = false;
                while (i < len) {
                    char sc = normalized.charAt(i);
                    if (sc == '\'') {
                        closed = true;
                        i++;
                        break;
                    }
                    current.append(sc);
                    i++;
                }
                if (!closed) {
                    throw new CurlParseException("单引号未闭合（'...'）");
                }
                continue;
            }

            // Double quotes: "..."
            if (c == '"') {
                tokenStarted = true;
                i++;
                boolean closed = false;
                while (i < len) {
                    char dc = normalized.charAt(i);
                    if (dc == '"') {
                        closed = true;
                        i++;
                        break;
                    }
                    if (dc == '\\' && i + 1 < len) {
                        char next = normalized.charAt(i + 1);
                        if (next == '"' || next == '\\' || next == '$' || next == '`') {
                            current.append(next);
                            i += 2;
                            continue;
                        }
                        if (next == '\n') {
                            i += 2;
                            continue;
                        }
                    }
                    // Windows Chrome DevTools "Copy as cURL (cmd)" uses ^" inside or outside quotes
                    if (dc == '^' && i + 1 < len) {
                        char next = normalized.charAt(i + 1);
                        if (next == '"' || next == '^' || next == '&' || next == '%' || next == '{' || next == '}') {
                            current.append(next);
                            i += 2;
                            continue;
                        }
                    }
                    current.append(dc);
                    i++;
                }
                if (!closed) {
                    throw new CurlParseException("双引号未闭合（\"...\"）");
                }
                continue;
            }

            // Backslash escape outside quotes
            if (c == '\\' && i + 1 < len) {
                tokenStarted = true;
                char next = normalized.charAt(i + 1);
                current.append(next);
                i += 2;
                continue;
            }

            // Windows CMD quoted token: ^"...^" (from Chrome DevTools "Copy as cURL (cmd)")
            if (c == '^' && i + 1 < len && normalized.charAt(i + 1) == '"') {
                tokenStarted = true;
                i += 2;
                boolean closed = false;
                while (i < len) {
                    char dc = normalized.charAt(i);
                    if (dc == '\\' && i + 2 < len && normalized.charAt(i + 1) == '^' && normalized.charAt(i + 2) == '"') {
                        current.append('"');
                        i += 3;
                        continue;
                    }
                    if (dc == '\\' && i + 1 < len) {
                        char next = normalized.charAt(i + 1);
                        if (next == '"' || next == '\\') {
                            current.append(next);
                            i += 2;
                            continue;
                        }
                    }
                    if (dc == '^' && i + 1 < len) {
                        char next = normalized.charAt(i + 1);
                        if (next == '"') {
                            closed = true;
                            i += 2;
                            break;
                        }
                        if (next == '^' || next == '&' || next == '%' || next == '{' || next == '}'
                                || next == '|' || next == '<' || next == '>') {
                            current.append(next);
                            i += 2;
                            continue;
                        }
                    }
                    if (dc == '"') {
                        closed = true;
                        i++;
                        break;
                    }
                    current.append(dc);
                    i++;
                }
                if (!closed) {
                    throw new CurlParseException("Windows CMD 双引号未闭合（^\"...^\"）");
                }
                continue;
            }

            // Windows CMD caret escape outside quotes
            if (c == '^' && i + 1 < len) {
                char next = normalized.charAt(i + 1);
                if (next == '^' || next == '&' || next == '|' || next == '<' || next == '>'
                        || next == '{' || next == '}' || next == '%') {
                    tokenStarted = true;
                    current.append(next);
                    i += 2;
                    continue;
                }
            }

            tokenStarted = true;
            current.append(c);
            i++;
        }

        if (tokenStarted) {
            tokens.add(current.toString());
        }

        return tokens;
    }

    private String normalizeLineContinuations(String input) {
        String unified = input.replace("\r\n", "\n").replace("\r", "\n");
        StringBuilder sb = new StringBuilder(unified.length());
        boolean inSingle = false;
        boolean inDouble = false;

        int i = 0;
        int len = unified.length();
        while (i < len) {
            char c = unified.charAt(i);
            if (c == '\'' && !inDouble) {
                inSingle = !inSingle;
                sb.append(c);
                i++;
                continue;
            }
            if (c == '"' && !inSingle) {
                // Check if escaped by backslash
                boolean escaped = i > 0 && unified.charAt(i - 1) == '\\';
                if (!escaped) {
                    inDouble = !inDouble;
                }
                sb.append(c);
                i++;
                continue;
            }

            // POSIX line continuation: \ + optional spaces + \n (outside single quotes)
            if (!inSingle && c == '\\') {
                int j = i + 1;
                while (j < len && (unified.charAt(j) == ' ' || unified.charAt(j) == '\t')) {
                    j++;
                }
                if (j < len && unified.charAt(j) == '\n') {
                    i = j + 1;
                    continue;
                }
            }

            // Windows CMD line continuation: ^ + optional spaces + \n (outside quotes)
            if (!inSingle && !inDouble && c == '^') {
                int j = i + 1;
                while (j < len && (unified.charAt(j) == ' ' || unified.charAt(j) == '\t')) {
                    j++;
                }
                if (j < len && unified.charAt(j) == '\n') {
                    i = j + 1;
                    continue;
                }
            }

            sb.append(c);
            i++;
        }
        return sb.toString();
    }

    private int appendAnsiCEscape(String s, int index, StringBuilder out) {
        char esc = s.charAt(index);
        return switch (esc) {
            case 'n' -> {
                out.append('\n');
                yield index + 1;
            }
            case 'r' -> {
                out.append('\r');
                yield index + 1;
            }
            case 't' -> {
                out.append('\t');
                yield index + 1;
            }
            case 'b' -> {
                out.append('\b');
                yield index + 1;
            }
            case 'f' -> {
                out.append('\f');
                yield index + 1;
            }
            case '\\', '\'', '"' -> {
                out.append(esc);
                yield index + 1;
            }
            case 'x' -> {
                if (index + 2 < s.length()) {
                    String hex = s.substring(index + 1, index + 3);
                    try {
                        out.append((char) Integer.parseInt(hex, 16));
                        yield index + 3;
                    } catch (NumberFormatException ignored) {
                        // Fall through
                    }
                }
                out.append("\\x");
                yield index + 1;
            }
            case 'u' -> {
                if (index + 4 < s.length()) {
                    String hex = s.substring(index + 1, index + 5);
                    try {
                        out.append((char) Integer.parseInt(hex, 16));
                        yield index + 5;
                    } catch (NumberFormatException ignored) {
                        // Fall through
                    }
                }
                out.append("\\u");
                yield index + 1;
            }
            default -> {
                out.append(esc);
                yield index + 1;
            }
        };
    }
}
