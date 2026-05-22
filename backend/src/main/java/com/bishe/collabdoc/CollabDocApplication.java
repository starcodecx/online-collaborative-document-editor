package com.bishe.collabdoc;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.bishe.collabdoc.mapper")
public class CollabDocApplication {
    public static void main(String[] args) {
        SpringApplication.run(CollabDocApplication.class, args);
    }
}
