package com.anupam.streamforge;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.kafka.annotation.EnableKafka;

@EnableKafka
@SpringBootApplication(scanBasePackages = {"com.anupam.streamforge", "com.anupam.claimsai", "com.anupam.rag"})
@ConfigurationPropertiesScan(basePackages = {"com.anupam.streamforge", "com.anupam.claimsai"})
public class StreamForgeApplication {

    public static void main(String[] args) {
        SpringApplication.run(StreamForgeApplication.class, args);
    }

}
