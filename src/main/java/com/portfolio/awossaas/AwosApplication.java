package com.portfolio.awossaas;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class AwosApplication {

	public static void main(String[] args) {
		SpringApplication.run(AwosApplication.class, args);
	}

}
