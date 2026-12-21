package com.bountyquest.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "bounty.leveling")
@Getter @Setter
public class LevelingProperties {
    private int baseXp = 1350;
    private double growthFactor = 1.18;
}