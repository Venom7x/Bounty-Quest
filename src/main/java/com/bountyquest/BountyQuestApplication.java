package com.bountyquest;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class BountyQuestApplication {
	public static void main(String[] args) {
		SpringApplication.run(BountyQuestApplication.class, args);
	}
}