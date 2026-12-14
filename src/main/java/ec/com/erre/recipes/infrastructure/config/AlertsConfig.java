package ec.com.erre.recipes.infrastructure.config;

import ec.com.erre.recipes.application.AlertRules;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The alerts of the bell, per installation: {@code erre.alerts.*}. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AlertsConfig.AlertsProperties.class)
class AlertsConfig {

    /**
     * @param rejectedWindow how long a rejected batch stays in the bell
     * @param pendingAfter how long a batch may wait for inventory before it is an alert
     */
    @ConfigurationProperties("erre.alerts")
    record AlertsProperties(
            @DefaultValue("7d") Duration rejectedWindow,
            @DefaultValue("10m") Duration pendingAfter) {}

    @Bean
    AlertRules alertRules(AlertsProperties properties) {
        return new AlertRules(properties.rejectedWindow(), properties.pendingAfter());
    }
}
