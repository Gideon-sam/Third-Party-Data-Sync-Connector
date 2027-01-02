package com.growfin.datasync;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.scheduling.annotation.EnableAsync;

// We check the login ourselves, so Spring must not create its own default user
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@EnableAsync // AlertMailer sends its mail in the background
public class DataSyncApplication {

    public static void main(String[] args) {
        SpringApplication.run(DataSyncApplication.class, args);
    }
}
