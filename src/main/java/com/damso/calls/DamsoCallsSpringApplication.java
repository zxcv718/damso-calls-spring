package com.damso.calls;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@EnableAsync
@SpringBootApplication
public class DamsoCallsSpringApplication {

	public static void main(String[] args) {
		SpringApplication.run(DamsoCallsSpringApplication.class, args);
	}

}
