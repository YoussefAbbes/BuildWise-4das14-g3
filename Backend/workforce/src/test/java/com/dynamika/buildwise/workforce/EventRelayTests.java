package com.dynamika.buildwise.workforce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doThrow;

import com.dynamika.buildwise.workforce.events.EventRelay;
import com.dynamika.buildwise.workforce.events.HoursLogged;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

class EventRelayTests {
    @Test
    void publishesWithContractRoutingKeyAndMessageId() {
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        EventRelay relay = new EventRelay(rabbit);
        HoursLogged event = new HoursLogged(null, UUID.randomUUID(), UUID.randomUUID(),
                new BigDecimal("7.5"), new BigDecimal("42.00"), null);

        relay.relay(event);

        var processor = org.mockito.ArgumentCaptor.forClass(MessagePostProcessor.class);
        verify(rabbit).convertAndSend(eq("buildwise.events"), eq("hours.logged"), eq(event), processor.capture());
        Message message = processor.getValue().postProcessMessage(new Message(new byte[0]));
        assertThat(UUID.fromString(message.getMessageProperties().getMessageId())).isNotNull();
    }

    @Test
    void brokerFailureDoesNotFailTheRequest() {
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        doThrow(new IllegalStateException("broker unavailable")).when(rabbit).convertAndSend(
                eq("buildwise.events"), eq("hours.logged"), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(MessagePostProcessor.class));

        EventRelay relay = new EventRelay(rabbit);
        HoursLogged event = new HoursLogged(null, UUID.randomUUID(), UUID.randomUUID(),
                BigDecimal.ONE, BigDecimal.TEN, null);

        org.assertj.core.api.Assertions.assertThatCode(() -> relay.relay(event)).doesNotThrowAnyException();
    }
}
