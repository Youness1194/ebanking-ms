package com.ebanking.credit_service.events;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class CreditEventPublisher {

    public static final String TOPIC = "credit-events";

    private static final Logger log = LoggerFactory.getLogger(CreditEventPublisher.class);

    private final KafkaTemplate<String, CreditEvent> kafka;

    public CreditEventPublisher(KafkaTemplate<String, CreditEvent> kafka) {
        this.kafka = kafka;
    }

    // Only after the database commit: a rolled-back request never produces an event.
    // ponytail: if the service or Kafka dies right after the commit the event is lost; a transactional outbox fixes it.
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publish(CreditEvent event) {
        // The reference is the key, so events of one request stay in order.
        kafka.send(TOPIC, event.reference(), event).whenComplete((result, error) -> {
            if (error != null) {
                log.error("Could not publish {} for {}", event.type(), event.reference(), error);
            }
        });
    }
}
