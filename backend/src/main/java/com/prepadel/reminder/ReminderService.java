package com.prepadel.reminder;

import java.time.Clock;
import java.time.Duration;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

/** Aviso de calentamiento 30 minutos antes de cada partido, aunque la app esté cerrada. */
@Service
public class ReminderService {

	static final Duration LEAD = Duration.ofMinutes(30);

	/** Partidos con aviso por jugador, de sobra para quien juega varios días por semana. La app tiene el mismo. */
	static final int MAX_MATCHES = 4;

	/**
	 * El partido de cuando solo cabía uno por jugador. La migración V8 le dio este id, la app
	 * lo conoce igual al actualizarse y es el que usa la ruta antigua (POST /api/me/reminder).
	 */
	static final UUID LEGACY_MATCH = new UUID(0, 0);

	/** Pasado este tiempo desde el partido, la suscripción guardada ya no hace falta y se borra. */
	private static final Duration KEEP_AFTER_MATCH = Duration.ofHours(24);

	/**
	 * Nadie marca un partido a más de una semana vista: la app deja elegir entre los próximos siete
	 * días. El día de margen cubre la semana del cambio de hora, que dura una hora más (un semanal
	 * puesto el sábado a las 19:45 para las 19:30 cae a 168 h 45 min), y un móvil con el reloj adelantado.
	 */
	private static final Duration MAX_AHEAD = Duration.ofDays(8);

	private static final ZoneId DEFAULT_ZONE = ZoneId.of("Europe/Madrid");

	private final MatchReminderRepository repository;
	private final PushGateway gateway;
	private final TransactionTemplate transaction;
	private final Clock clock;

	public ReminderService(MatchReminderRepository repository, PushGateway gateway,
			PlatformTransactionManager transactionManager, Clock clock) {
		this.repository = repository;
		this.gateway = gateway;
		this.transaction = new TransactionTemplate(transactionManager);
		this.clock = clock;
	}

	/** Guarda un partido del jugador o, si ya lo tenía, le cambia la hora. Su aviso queda pendiente. */
	@Transactional
	public void save(UUID playerId, MatchRequest request) {
		ReminderRequest.Subscription subscription = request.subscription();
		if (!WebPushGateway.isPushService(subscription.endpoint())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Suscripción de notificaciones no admitida");
		}
		if (request.matchAt().isAfter(clock.instant().plus(MAX_AHEAD))) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El partido queda demasiado lejos");
		}
		boolean weekly = Boolean.TRUE.equals(request.weekly());
		ZoneId zone = zoneOf(request.timeZone());
		Optional<MatchReminder> existing = repository.findById(new MatchReminder.Key(playerId, request.id()));
		if (existing.isPresent()) {
			existing.get()
				.schedule(subscription.endpoint(), subscription.p256dh(), subscription.auth(), request.matchAt(),
						weekly, zone);
			return;
		}
		if (repository.countByPlayerId(playerId) >= MAX_MATCHES) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"Como mucho " + MAX_MATCHES + " partidos con aviso");
		}
		repository.save(new MatchReminder(playerId, request.id(), subscription.endpoint(), subscription.p256dh(),
				subscription.auth(), request.matchAt(), weekly, zone));
	}

	/** Quita un partido del jugador y su aviso. Si ya no estaba, no hace nada. */
	@Transactional
	public void remove(UUID playerId, UUID matchId) {
		repository.deleteById(new MatchReminder.Key(playerId, matchId));
	}

	/** Ruta antigua, de un solo partido: guarda {@link #LEGACY_MATCH}, o lo quita si no trae hora o suscripción. */
	@Transactional
	public void setLegacyMatch(UUID playerId, ReminderRequest request) {
		if (request.matchAt() == null || request.subscription() == null) {
			remove(playerId, LEGACY_MATCH);
		} else {
			save(playerId, new MatchRequest(LEGACY_MATCH, request.matchAt(), request.subscription(), request.weekly(),
					request.timeZone()));
		}
	}

	@Scheduled(fixedDelayString = "${prepadel.push.check-every:PT30S}", initialDelayString = "PT30S")
	public void sendDueOnSchedule() {
		if (gateway.enabled()) {
			sendDue();
		}
	}

	/**
	 * Envía los avisos de los partidos que empiezan en media hora o menos. Devuelve cuántos ha entregado.
	 *
	 * Los envíos van fuera de toda transacción: cada uno es una llamada a internet de hasta unos 25 s, y
	 * dentro de una tendría ocupada una conexión de la base de datos todo ese tiempo. Cada aviso se marca
	 * como enviado justo antes de mandarlo, solo si sigue pendiente y a la misma hora: si el jugador lo
	 * quita o le cambia la hora mientras salen los demás, ese se salta y los ya enviados no se repiten.
	 */
	public int sendDue() {
		Instant now = clock.instant();
		List<MatchReminder> due = transaction.execute(status -> {
			repository.findByWeeklyTrueAndMatchAtLessThanEqual(now)
				.forEach(reminder -> reminder.rollToNextWeekAfter(now));
			repository.deleteByWeeklyFalseAndMatchAtLessThan(now.minus(KEEP_AFTER_MATCH));
			return repository.findBySentAtIsNullAndMatchAtGreaterThanAndMatchAtLessThanEqual(now, now.plus(LEAD));
		});
		int delivered = 0;
		for (MatchReminder reminder : due) {
			if (repository.markSentIfPending(reminder.getPlayerId(), reminder.getId(), reminder.getMatchAt(),
					now) == 0) {
				continue;
			}
			switch (gateway.send(reminder, payload(reminder.getMatchAt(), now))) {
				case DELIVERED -> delivered++;
				case GONE -> repository.deleteSubscription(reminder.getPlayerId(), reminder.getId(),
						reminder.getEndpoint());
				// Un fallo no se reintenta (ya está marcado): un aviso que llega tarde o repetido molesta más que ayuda.
				case FAILED -> {
				}
			}
		}
		return delivered;
	}

	private static ZoneId zoneOf(String timeZone) {
		if (timeZone == null || timeZone.isBlank()) {
			return DEFAULT_ZONE;
		}
		try {
			return ZoneId.of(timeZone);
		} catch (DateTimeException unknown) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Zona horaria desconocida: " + timeZone);
		}
	}

	/** Lo que el móvil enseña. Sin datos del jugador: solo que toca calentar. */
	static String payload(Instant matchAt, Instant now) {
		long minutes = Math.max(1, Math.round(Duration.between(now, matchAt).toSeconds() / 60.0));
		String when = minutes == 1 ? "1 minuto" : minutes + " minutos";
		return """
				{"title":"Toca calentar","body":"Tu partido empieza en %s. Diez minutos de calentamiento y a la pista.","url":"/"}"""
			.formatted(when);
	}

}
