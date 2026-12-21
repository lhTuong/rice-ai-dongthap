package vn.dongthap.riceai.protocol;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import vn.dongthap.riceai.common.GlobalExceptionHandler;
import vn.dongthap.riceai.config.SecurityConfig;
import vn.dongthap.riceai.security.CustomUserDetailsService;
import vn.dongthap.riceai.security.JwtAuthenticationFilter;
import vn.dongthap.riceai.security.JwtService;
import vn.dongthap.riceai.security.RedisTokenService;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProtocolController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, JwtAuthenticationFilter.class})
class ProtocolSecurityMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProtocolService protocolService;
    @MockitoBean
    private JwtService jwtService;
    @MockitoBean
    private RedisTokenService redisTokenService;
    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void coopAdmin_cannotCreateProtocol_returns403() throws Exception {
        String body = """
                {
                  "diseaseClassId": 1,
                  "severityLevel": "HEAVY",
                  "summary": "Thử nghiệm",
                  "recommendedActions": "Hành động",
                  "fourRightsGuidance": "4 đúng",
                  "disclaimer": "Tham khảo",
                  "changeReason": "Không hợp lệ"
                }
                """;
        mockMvc.perform(post("/api/v1/protocols")
                        .with(user("0901000001").roles("COOP_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void systemAdmin_missingChangeReason_returns400ValidationError() throws Exception {
        String body = """
                {
                  "diseaseClassId": 1,
                  "severityLevel": "HEAVY",
                  "summary": "Thử nghiệm",
                  "recommendedActions": "Hành động",
                  "fourRightsGuidance": "4 đúng",
                  "disclaimer": "Tham khảo",
                  "changeReason": ""
                }
                """;
        mockMvc.perform(post("/api/v1/protocols")
                        .with(user("0900000001").roles("SYSTEM_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.data.changeReason").exists());
    }
}
