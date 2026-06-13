package com.gaurav.dixit.distributedratelimitter;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class DistributedRateLimitterApplication {

	public static void main(String[] args) {
		SpringApplication.run(DistributedRateLimitterApplication.class, args);
	}

}
