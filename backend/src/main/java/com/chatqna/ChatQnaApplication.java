package com.chatqna;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ChatQnaApplication {
    public static void main(String[] args) {
        SpringApplication.run(ChatQnaApplication.class, args);
    }
}
