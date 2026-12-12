package com.ebanking.credit_service.config;

import com.ebanking.credit_service.events.CreditEventPublisher;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfig {

    @Bean
    NewTopic creditEventsTopic() {
        return TopicBuilder.name(CreditEventPublisher.TOPIC).partitions(1).replicas(1).build();
    }
}
