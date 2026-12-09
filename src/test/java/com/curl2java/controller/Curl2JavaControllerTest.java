package com.curl2java.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class Curl2JavaControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldConvertCurlViaRestApi() throws Exception {
        String body = """
                {
                  "curl": "curl -X POST 'https://api.example.com/v1/demo?k=v' -H 'Content-Type: application/json' -H 'Authorization: Bearer abc' -d '{\\"name\\":\\"test\\"}'",
                  "clientType": "JDK_HTTP_CLIENT",
                  "packageName": "com.demo.client",
                  "includeComments": true,
                  "encapsulateParams": true,
                  "verify": true
                }
                """;

        mockMvc.perform(post("/api/v1/convert")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientType").value("JDK_HTTP_CLIENT"))
                .andExpect(jsonPath("$.packageName").value("com.demo.client"))
                .andExpect(jsonPath("$.files.length()").value(3))
                .andExpect(jsonPath("$.verification.overallPassed").value(true))
                .andExpect(jsonPath("$.verification.compilePassed").value(true))
                .andExpect(jsonPath("$.verification.semanticPassed").value(true))
                .andExpect(jsonPath("$.verification.loopbackPassed").value(true));
    }

    @Test
    void shouldReturn400WhenCurlIsBlank() throws Exception {
        mockMvc.perform(post("/api/v1/convert")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"curl\": \"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void shouldExposeMetadataEndpointsAndWebUi() throws Exception {
        mockMvc.perform(get("/api/v1/clients"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4));

        mockMvc.perform(get("/api/v1/samples"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5));

        mockMvc.perform(get("/api/v1/capabilities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationLayers.length()").value(3));

        mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk());
    }
}
