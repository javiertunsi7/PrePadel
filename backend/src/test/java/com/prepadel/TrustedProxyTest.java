package com.prepadel;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * El perfil de producción detrás de un proxy con IP pública (PREPADEL_TRUSTED_PROXIES): el tope de
 * altas cuenta la IP real de cada jugador, la que añade el proxy, y no la del proxy ni las que se
 * invente el jugador en la cabecera. Arranca un servidor de verdad, porque eso lo hace Tomcat.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
		"DATABASE_JDBC_URL=jdbc:h2:mem:proxy;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "DATABASE_USER=sa",
		"DATABASE_PASSWORD=",
		// El test llega desde 127.0.0.1, que ya cuenta como proxy interno: se quita para que haga de proxy público.
		"server.tomcat.remoteip.internal-proxies=", "PREPADEL_TRUSTED_PROXIES=127\\.0\\.0\\.1",
		"prepadel.rate-limit.registrations-per-hour=2" })
@ActiveProfiles("prod")
class TrustedProxyTest {

	static {
		PrepadelApplication.useAsciiSocketDirOnWindows();
	}

	@Value("${local.server.port}")
	private int port;

	private final HttpClient http = HttpClient.newHttpClient();

	@Test
	void registrationsAreCountedByEachPlayersRealAddress() throws Exception {
		assertThat(register("203.0.113.1")).isEqualTo(201);
		assertThat(register("203.0.113.1")).isEqualTo(201);
		assertThat(register("203.0.113.1")).isEqualTo(429);

		// Otro jugador detrás del mismo proxy se sigue pudiendo apuntar.
		assertThat(register("203.0.113.2")).isEqualTo(201);
		// Inventarse una IP delante no sirve: cuenta la que añade el proxy al final.
		assertThat(register("198.51.100.7, 203.0.113.1")).isEqualTo(429);
	}

	private int register(String forwardedFor) throws Exception {
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/players"))
			.header("Content-Type", "application/json")
			.header("X-Forwarded-For", forwardedFor)
			.POST(HttpRequest.BodyPublishers.ofString("""
					{"age": 47, "weeklyHours": 4, "level": "INTERMEDIATE",
					 "discomfort": {"ELBOW": 3, "SHOULDER": 0, "KNEE": 0}, "healthDataConsent": true}
					"""))
			.build();
		return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
	}

}
