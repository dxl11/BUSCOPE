package com.buscope.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication(scanBasePackages = "com.buscope")
@EntityScan("com.buscope.storage.model")
@EnableJpaRepositories("com.buscope.storage.repository")
public class BuscopeApplication {

    public static void main(String[] args) {
        SpringApplication.run(BuscopeApplication.class, args);
    }
}
