package com.prepadel;

import java.util.Map;
import java.util.TreeMap;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Una migración publicada no se vuelve a editar: la base de datos de producción guarda su huella y,
 * si el fichero cambia, Flyway no deja arrancar la app. Flyway solo lo nota contra una base de datos
 * que ya la aplicó, y la de los tests y la de CI empiezan vacías: por eso la huella de cada una está aquí.
 */
@SpringBootTest
@ActiveProfiles("test")
class MigrationsUnchangedTest {

	/** Versión → huella de Flyway (la que guarda la base de datos) de cada migración publicada. */
	private static final Map<String, Integer> PUBLISHED = Map.of(
			"1", 35650131,
			"2", -2013147887,
			"3", 1193666356,
			"4", 1739678458,
			"5", -822206809,
			"6", 405551693,
			"7", 1936008227,
			"8", -1361521271);

	@Autowired
	private Flyway flyway;

	@Test
	void publishedMigrationsAreNeverEdited() {
		Map<String, Integer> current = new TreeMap<>();
		for (MigrationInfo migration : flyway.info().all()) {
			if (migration.getVersion() != null) {
				current.put(migration.getVersion().getVersion(), migration.getChecksum());
			}
		}

		PUBLISHED.forEach((version, checksum) -> assertThat(current.get(version))
			.as("V%s ya está publicada y ha cambiado: en producción Flyway no arrancaría. Deshaz el cambio y "
					+ "pon lo nuevo en una migración nueva.", version)
			.isEqualTo(checksum));
		assertThat(current.keySet())
			.as("Cada migración tiene que estar en PUBLISHED (una nueva, cuando esté lista). Huellas de ahora: %s",
					current)
			.containsExactlyInAnyOrderElementsOf(PUBLISHED.keySet());
	}

}
