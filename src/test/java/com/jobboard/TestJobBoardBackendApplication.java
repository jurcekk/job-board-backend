package com.jobboard;

import org.springframework.boot.SpringApplication;

public class TestJobBoardBackendApplication {

    public static void main(String[] args) {
        SpringApplication.from(JobBoardBackendApplication::main).with(TestcontainersConfiguration.class).run(args);
    }

}
