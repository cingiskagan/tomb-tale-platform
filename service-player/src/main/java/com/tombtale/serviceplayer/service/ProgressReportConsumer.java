package com.tombtale.serviceplayer.service;

import com.tombtale.commons.audit.SystemActor;
import com.tombtale.commons.event.EventEnvelope;
import com.tombtale.serviceplayer.config.RabbitMQConfig;
import com.tombtale.serviceplayer.dto.event.ProgressReportedPayload;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Applies the game server's {@code character.progress-reported}, which the broker keeps for it while
 * service-player is down (ADR 0044).
 */
@Component
@RequiredArgsConstructor
public class ProgressReportConsumer {

    /** The listener's id, which a test uses to find its invocations. */
    public static final String LISTENER_ID = "player.progress-reported";

    private final CharacterService characterService;

    /**
     * Applies the report as {@link SystemActor#PLAYER_PROGRESS_REPORT_CONSUMER}, because no person is behind it.
     *
     * @param event the delivered {@code character.progress-reported}
     */
    @RabbitListener(id = LISTENER_ID, queues = RabbitMQConfig.PROGRESS_REPORTED_QUEUE)
    public void onProgressReported(EventEnvelope<ProgressReportedPayload> event) {
        SystemActor.PLAYER_PROGRESS_REPORT_CONSUMER.run(() -> {
            characterService.applyProgressReport(event.data());
            return null;
        });
    }
}
