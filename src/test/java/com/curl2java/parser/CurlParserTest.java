package com.curl2java.parser;

import com.curl2java.model.AuthType;
import com.curl2java.model.BodyType;
import com.curl2java.model.CurlRequestSpec;
import com.curl2java.model.KeyValue;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CurlParserTest {

    private final CurlParser parser = new CurlParser();

    @Test
    void shouldParseComplexPostJsonWithBearerCookiesAndOptions() {
        String cmd = """
                curl -sSL -k --compressed --connect-timeout 3.5 -m 12 --http2 \\
                  -XPOST 'https://api.example.com:8443/v1/orders?env=prod&tag=a&tag=b' \\
                  -H 'Content-Type: application/json' \\
                  -H 'Authorization: Bearer tok_abc123' \\
                  -H 'X-Trace: tr-1' \\
                  -b 'sid=s1; theme=dark' \\
                  -d '{"id":101,"active":true}'""";

        CurlRequestSpec spec = parser.parse(cmd);

        assertThat(spec.method()).isEqualTo("POST");
        assertThat(spec.scheme()).isEqualTo("https");
        assertThat(spec.host()).isEqualTo("api.example.com");
        assertThat(spec.port()).isEqualTo(8443);
        assertThat(spec.path()).isEqualTo("/v1/orders");
        assertThat(spec.baseUrl()).isEqualTo("https://api.example.com:8443/v1/orders");
        assertThat(spec.queryParams()).containsExactly(
                new KeyValue("env", "prod"),
                new KeyValue("tag", "a"),
                new KeyValue("tag", "b")
        );
        assertThat(spec.auth().type()).isEqualTo(AuthType.BEARER);
        assertThat(spec.auth().token()).isEqualTo("tok_abc123");
        // Authorization header extracted into auth, not duplicated in headers
        assertThat(spec.headers()).containsExactly(
                new KeyValue("Content-Type", "application/json"),
                new KeyValue("X-Trace", "tr-1")
        );
        assertThat(spec.cookies()).containsExactly(
                new KeyValue("sid", "s1"),
                new KeyValue("theme", "dark")
        );
        assertThat(spec.body().type()).isEqualTo(BodyType.JSON);
        assertThat(spec.body().rawContent()).isEqualTo("{\"id\":101,\"active\":true}");
        assertThat(spec.options().insecure()).isTrue();
        assertThat(spec.options().followRedirects()).isTrue();
        assertThat(spec.options().compressed()).isTrue();
        assertThat(spec.options().connectTimeoutSeconds()).isEqualTo(3.5);
        assertThat(spec.options().maxTimeSeconds()).isEqualTo(12.0);
        assertThat(spec.options().httpVersion()).isEqualTo("HTTP/2");
        assertThat(spec.ignoredFlags()).contains("-s", "-S");
    }

    @Test
    void shouldMoveDataToQueryParamsWhenGetFlagUsed() {
        String cmd = """
                curl -G 'https://api.example.com/search' \\
                  -u 'alice:secret' \\
                  --data-urlencode 'q=java 25' \\
                  -d 'limit=10'""";

        CurlRequestSpec spec = parser.parse(cmd);

        assertThat(spec.method()).isEqualTo("GET");
        assertThat(spec.body().type()).isEqualTo(BodyType.NONE);
        assertThat(spec.auth().type()).isEqualTo(AuthType.BASIC);
        assertThat(spec.auth().username()).isEqualTo("alice");
        assertThat(spec.auth().password()).isEqualTo("secret");
        assertThat(spec.queryParams()).containsExactly(
                new KeyValue("q", "java 25"),
                new KeyValue("limit", "10")
        );
    }

    @Test
    void shouldParseJsonShortcutFlag() {
        String cmd = "curl --json '{\"hello\":\"world\"}' https://api.example.com/ping";

        CurlRequestSpec spec = parser.parse(cmd);

        assertThat(spec.method()).isEqualTo("POST");
        assertThat(spec.body().type()).isEqualTo(BodyType.JSON);
        assertThat(spec.headers()).contains(
                new KeyValue("Content-Type", "application/json"),
                new KeyValue("Accept", "application/json")
        );
    }

    @Test
    void shouldParseMultipartFormWithFileAndMimeType() {
        String cmd = """
                curl -X POST https://upload.example.com/files \\
                  -H 'X-API-Key: key-777' \\
                  -F 'title=report' \\
                  -F 'doc=@/data/report.pdf;type=application/pdf;filename=q4.pdf'""";

        CurlRequestSpec spec = parser.parse(cmd);

        assertThat(spec.auth().type()).isEqualTo(AuthType.API_KEY_HEADER);
        assertThat(spec.auth().headerName()).isEqualTo("X-API-Key");
        assertThat(spec.auth().token()).isEqualTo("key-777");
        assertThat(spec.body().type()).isEqualTo(BodyType.MULTIPART);
        assertThat(spec.body().multipartFields()).hasSize(2);
        assertThat(spec.body().multipartFields().get(1).isFile()).isTrue();
        assertThat(spec.body().multipartFields().get(1).fileName()).isEqualTo("q4.pdf");
        assertThat(spec.body().multipartFields().get(1).contentType()).isEqualTo("application/pdf");
    }

    @Test
    void shouldParseBinaryFileBody() {
        String cmd = "curl -X PUT --data-binary @/tmp/payload.bin https://storage.example.com/obj/1";
        CurlRequestSpec spec = parser.parse(cmd);

        assertThat(spec.method()).isEqualTo("PUT");
        assertThat(spec.body().type()).isEqualTo(BodyType.BINARY_FILE);
        assertThat(spec.body().filePath()).isEqualTo("/tmp/payload.bin");
    }

    @Test
    void shouldRejectCommandWithoutUrl() {
        assertThatThrownBy(() -> parser.parse("curl -X POST -H 'Accept: application/json'"))
                .isInstanceOf(CurlParseException.class)
                .hasMessageContaining("URL");
    }
}
