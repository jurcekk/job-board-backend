package com.jobboard;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
// Finds @ConfigurationProperties classes (like AppProperties) and fills them from application*.yaml.
@ConfigurationPropertiesScan
// Runs the @Scheduled methods: deleting old logins (LoginSessionService), forgetting old wrong passwords (LoginThrottle).
@EnableScheduling
public class JobBoardBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(JobBoardBackendApplication.class, args);
    }

}
