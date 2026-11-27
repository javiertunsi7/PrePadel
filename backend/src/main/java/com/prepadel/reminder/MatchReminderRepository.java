package com.prepadel.reminder;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface MatchReminderRepository extends JpaRepository<MatchReminder, MatchReminder.Key> {

	/**
	 * Marca el aviso como enviado si sigue pendiente y a esa hora. Devuelve 0 si el jugador lo ha
	 * quitado o le ha cambiado la hora, o si ya lo ha marcado otro envío: entonces no se manda.
	 */
	@Transactional
	@Modifying
	@Query("update MatchReminder r set r.sentAt = :sentAt where r.playerId = :playerId and r.id = :id"
			+ " and r.sentAt is null and r.matchAt = :matchAt")
	int markSentIfPending(@Param("playerId") UUID playerId, @Param("id") UUID id, @Param("matchAt") Instant matchAt,
			@Param("sentAt") Instant sentAt);

	/** Quita el partido cuya suscripción ya no existe, salvo que el jugador haya puesto otra mientras tanto. */
	@Transactional
	@Modifying
	@Query("delete from MatchReminder r where r.playerId = :playerId and r.id = :id and r.endpoint = :endpoint")
	int deleteSubscription(@Param("playerId") UUID playerId, @Param("id") UUID id, @Param("endpoint") String endpoint);

	/** Avisos sin enviar de partidos que empiezan dentro de ese tramo. */
	List<MatchReminder> findBySentAtIsNullAndMatchAtGreaterThanAndMatchAtLessThanEqual(Instant after, Instant until);

	/** Partidos semanales que ya han empezado: toca pasarlos a la semana siguiente. */
	List<MatchReminder> findByWeeklyTrueAndMatchAtLessThanEqual(Instant now);

	long deleteByWeeklyFalseAndMatchAtLessThan(Instant before);

	long countByPlayerId(UUID playerId);

}
