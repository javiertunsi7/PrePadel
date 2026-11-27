package com.prepadel.progress;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProgramEnrollmentRepository extends JpaRepository<ProgramEnrollment, UUID> {

	Optional<ProgramEnrollment> findByPlayerIdAndActiveTrue(UUID playerId);

	/**
	 * Bloquea la fila del jugador hasta que acabe la transacción, para que sus altas de programa vayan
	 * de una en una. La base de datos no puede impedir dos activos por sí sola: H2 no tiene índices
	 * únicos parciales. El bloqueo funciona igual en H2 y en PostgreSQL.
	 */
	@Query(value = "select id from player where id = :playerId for update", nativeQuery = true)
	List<Object> lockPlayer(@Param("playerId") UUID playerId);

}
