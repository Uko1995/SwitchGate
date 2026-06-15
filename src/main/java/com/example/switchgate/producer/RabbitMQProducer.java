package com.example.switchgate.producer;

import com.example.switchgate.dto.AuditLogDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class RabbitMQProducer {

    @Value("${rabbitmq.exchange.name}")
    String exchange;

    @Value("${rabbitmq.routing.key}")
    String routingKey;

    private final RabbitTemplate  rabbitTemplate;

    public void log(AuditLogDto event) {
        log.info("Sending log event to RabbitMQ: {}", event.toString());
        rabbitTemplate.convertAndSend(exchange,  routingKey, event);


    }

}
