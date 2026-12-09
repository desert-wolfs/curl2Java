package com.curl2java;

import com.curl2java.model.ClientType;
import com.curl2java.model.ConvertRequest;
import com.curl2java.model.ConvertResponse;
import com.curl2java.service.Curl2JavaService;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class CodeGenerationAndVerificationTest {

    @Autowired
    private Curl2JavaService service;

    @ParameterizedTest
    @EnumSource(ClientType.class)
    void shouldCompileAndPassLoopbackForPostJsonWithBearerAndCookies(ClientType clientType) {
        String curl = """
                curl -X POST 'https://api.example.com/v1/orders?source=web&tag=vip&tag=fast' \\
                  -H 'Content-Type: application/json' \\
                  -H 'Accept: application/json' \\
                  -H 'Authorization: Bearer token-xyz-999' \\
                  -H 'X-Request-Id: req-001' \\
                  -b 'sid=abc; lang=zh' \\
                  -d '{"orderNo":"ORD-001","amount":88.5,"paid":true,"buyer":{"name":"Alice","level":2},"tags":["a","b"]}'""";

        ConvertResponse resp = service.convert(new ConvertRequest(
                curl, clientType, "com.example.generated", null, null, true, true, true
        ));

        assertThat(resp.files()).isNotEmpty();
        assertThat(resp.verification()).isNotNull();
        assertThat(resp.verification().compilePassed())
                .as("Compile checks for %s: %s", clientType, resp.verification().checks())
                .isTrue();
        assertThat(resp.verification().semanticPassed())
                .as("Semantic checks for %s: %s", clientType, resp.verification().checks())
                .isTrue();
        assertThat(resp.verification().loopbackPassed())
                .as("Loopback checks for %s: %s", clientType, resp.verification().checks())
                .isTrue();
        assertThat(resp.verification().overallPassed()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(ClientType.class)
    void shouldCompileAndPassLoopbackForGetWithBasicAuthAndQueryParams(ClientType clientType) {
        String curl = """
                curl -G 'https://api.example.com/v2/users/search' \\
                  -u 'admin:p@ss123' \\
                  -H 'Accept: application/json' \\
                  --data-urlencode 'q=hello world' \\
                  -d 'page=2'""";

        ConvertResponse resp = service.convert(new ConvertRequest(
                curl, clientType, "com.example.users", "UserSearchClient", "searchUsers", true, true, true
        ));

        assertThat(resp.className()).isEqualTo("UserSearchClient");
        assertThat(resp.methodName()).isEqualTo("searchUsers");
        assertThat(resp.verification().overallPassed())
                .as("Verification checks for %s: %s", clientType, resp.verification().checks())
                .isTrue();
        assertThat(resp.verification().loopbackPassed()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(ClientType.class)
    void shouldCompileAndPassLoopbackForFormUrlEncodedWithApiKey(ClientType clientType) {
        String curl = """
                curl -X POST 'https://auth.example.com/oauth/token' \\
                  -H 'X-API-Key: sk_test_123456' \\
                  -H 'Content-Type: application/x-www-form-urlencoded' \\
                  -d 'grant_type=client_credentials' \\
                  -d 'scope=read write'""";

        ConvertResponse resp = service.convert(new ConvertRequest(
                curl, clientType, "com.example.auth", null, null, true, true, true
        ));

        assertThat(resp.verification().overallPassed())
                .as("Verification checks for %s: %s", clientType, resp.verification().checks())
                .isTrue();
        assertThat(resp.verification().loopbackPassed()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(ClientType.class)
    void shouldCompileAndPassLoopbackWithoutEncapsulation(ClientType clientType) {
        String curl = """
                curl -X PUT 'https://api.example.com/v1/items/42' \\
                  -H 'Content-Type: text/plain' \\
                  -H 'X-Custom: val1' \\
                  -d 'plain-text-body'""";

        ConvertResponse resp = service.convert(new ConvertRequest(
                curl, clientType, "com.example.plain", null, null, false, false, true
        ));

        assertThat(resp.verification().overallPassed())
                .as("Verification checks for %s: %s", clientType, resp.verification().checks())
                .isTrue();
        assertThat(resp.verification().loopbackPassed()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(ClientType.class)
    void shouldCompileMultipartWithNonExistentFileAndSkipLoopbackGracefully(ClientType clientType) {
        String curl = """
                curl -X POST 'https://upload.example.com/v1/files' \\
                  -H 'Authorization: Bearer tok-upload' \\
                  -F 'category=avatar' \\
                  -F 'file=@/nonexistent/path/avatar.png;type=image/png'""";

        ConvertResponse resp = service.convert(new ConvertRequest(
                curl, clientType, "com.example.upload", null, null, true, true, true
        ));

        assertThat(resp.verification().compilePassed())
                .as("Compile checks for %s: %s", clientType, resp.verification().checks())
                .isTrue();
        assertThat(resp.verification().semanticPassed()).isTrue();
        assertThat(resp.verification().loopbackPassed()).isNull();
        assertThat(resp.verification().overallPassed()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(ClientType.class)
    void shouldPassLoopbackForBrowserCurlWithConnectionKeepAlive(ClientType clientType) {
        String curl = """
                curl --url 'https://api.example.com/admin/app/floating-screen/pageConfig?configType=2&page=1&limit=10' \\
                  -H 'Accept: application/json, text/plain, */*' \\
                  -H 'Accept-Language: zh-CN,zh;q=0.9' \\
                  -H 'Connection: keep-alive' \\
                  -b 'JSESSIONID=test-session-123' \\
                  -H 'Referer: https://api.example.com/' \\
                  -H 'Sec-Fetch-Mode: cors' \\
                  -H 'User-Agent: Mozilla/5.0 Chrome/158.0.0.0' \\
                  -H 'token: demo-token-xyz'""";

        ConvertResponse resp = service.convert(new ConvertRequest(
                curl, clientType, "com.example.browser", null, null, true, true, true
        ));

        assertThat(resp.verification().overallPassed())
                .as("Verification checks for %s: %s", clientType, resp.verification().checks())
                .isTrue();
        assertThat(resp.verification().compilePassed()).isTrue();
        assertThat(resp.verification().semanticPassed()).isTrue();
        assertThat(resp.verification().loopbackPassed()).isTrue();
    }
}
