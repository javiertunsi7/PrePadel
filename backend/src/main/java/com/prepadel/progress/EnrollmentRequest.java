package com.prepadel.progress;

import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;

/**
 * @param id        generado en el móvil: reenviar la misma alta (un reintento, otra pestaña con la
 *                  misma cola) no la repite. Falta en las colas guardadas antes de que existiera.
 * @param startedAt opcional; hora del móvil si se apuntó sin cobertura
 */
public record EnrollmentRequest(UUID id, @NotBlank String programSlug, Instant startedAt) {

}
