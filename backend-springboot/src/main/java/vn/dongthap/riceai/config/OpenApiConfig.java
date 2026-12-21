package vn.dongthap.riceai.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    public static final String BEARER_AUTH_SCHEME = "BearerAuth";

    @Bean
    public OpenAPI riceAiOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Rice AI Đồng Tháp — Backend Core API")
                        .version("v1.0 (Chặng 1A)")
                        .description("Hệ thống dự báo, chẩn đoán sâu bệnh lúa ứng dụng Trí tuệ nhân tạo tại tỉnh Đồng Tháp. "
                                + "Hỗ trợ đa Hợp tác xã (Multi-Tenant Isolation), JWT + Redis Rotation/Blacklist, "
                                + "3 chế độ tạo thửa ruộng, mùa vụ NSS và phác đồ khuyến nông 4 đúng có Audit Log.")
                        .contact(new Contact()
                                .name("Lê Hữu Tường (HUTECH)")
                                .email("lehuutuong06072005@gmail.com")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH_SCHEME))
                .components(new Components()
                        .addSecuritySchemes(BEARER_AUTH_SCHEME, new SecurityScheme()
                                .name(BEARER_AUTH_SCHEME)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Nhập Access Token nhận được từ /api/v1/auth/login (không cần gõ chữ 'Bearer ')")));
    }
}
