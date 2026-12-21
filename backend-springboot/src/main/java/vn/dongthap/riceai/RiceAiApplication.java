package vn.dongthap.riceai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class RiceAiApplication {

    public static void main(String[] args) {
        SpringApplication.run(RiceAiApplication.class, args);
    }
}
