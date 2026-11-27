package com.prepadel.web;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;

class PasswordGateTest {

	private static final String PASSWORD = "una-clave-bien-larga";

	private static final String IP = "203.0.113.7";

	private final MutableClock clock = new MutableClock();
	private final PasswordGate gate = new PasswordGate("prepadel.test.password", PASSWORD, false, clock);

	@Test
	void theRightPasswordGoesThrough() {
		assertThat(status(gate, PASSWORD)).isNull();
	}

	@Test
	void aPasswordShorterThanTheMinimumLeavesThePageClosed() {
		String shortPassword = "x".repeat(PasswordGate.MIN_LENGTH - 1);
		PasswordGate shortGate = new PasswordGate("prepadel.test.password", shortPassword, false, clock);

		assertThat(status(shortGate, shortPassword)).isEqualTo(HttpStatus.NOT_FOUND);
	}

	@Test
	void tooManyWrongPasswordsCloseTheDoorForAnHourEvenToTheRightOne() {
		for (int i = 0; i < PasswordGate.MAX_FAILURES; i++) {
			assertThat(status(gate, "otra-clave-" + i)).isEqualTo(HttpStatus.UNAUTHORIZED);
		}
		clock.advance(Duration.ofMinutes(15));

		MockHttpServletResponse blocked = new MockHttpServletResponse();
		assertThat(status(gate, PASSWORD, IP, blocked)).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
		assertThat(blocked.getHeader(HttpHeaders.RETRY_AFTER)).isEqualTo("2700");
		assertThat(status(gate, PASSWORD, "203.0.113.8", new MockHttpServletResponse())).isNull();

		clock.advance(Duration.ofMinutes(45));
		assertThat(status(gate, PASSWORD)).isNull();
	}

	@Test
	@ExtendWith(OutputCaptureExtension.class)
	void theLogSaysOnceWhichPageClosedAndWhatToCheck(CapturedOutput output) {
		for (int i = 0; i < PasswordGate.MAX_FAILURES + 5; i++) {
			status(gate, "otra-clave-" + i);
		}

		// Una sola vez y sin la IP, con la pista para cuando el proxy hace que todos parezcan la misma conexión.
		assertThat(output.getAll().split("PREPADEL_TRUSTED_PROXIES", -1)).hasSize(2);
		assertThat(output.getAll()).contains("prepadel.test.password").doesNotContain(IP);
	}

	@Test
	void askingWithoutAPasswordIsNotAnAttempt() {
		// Así llega el navegador al panel antes de enseñar su ventana de contraseña.
		for (int i = 0; i < 2 * PasswordGate.MAX_FAILURES; i++) {
			assertThat(status(gate, null)).isEqualTo(HttpStatus.UNAUTHORIZED);
		}

		assertThat(status(gate, PASSWORD)).isNull();
	}

	/** null si la puerta deja pasar; si no, el código con el que contesta. */
	private static HttpStatusCode status(PasswordGate gate, String password) {
		return status(gate, password, IP, new MockHttpServletResponse());
	}

	private static HttpStatusCode status(PasswordGate gate, String password, String ip,
			MockHttpServletResponse response) {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/review");
		request.setRemoteAddr(ip);
		if (password != null) {
			request.addHeader(HttpHeaders.AUTHORIZATION,
					"Basic " + Base64.getEncoder().encodeToString((":" + password).getBytes(StandardCharsets.UTF_8)));
		}
		try {
			gate.check(request, response);
			return null;
		} catch (ResponseStatusException rejected) {
			return rejected.getStatusCode();
		}
	}

	private static final class MutableClock extends Clock {

		private Instant now = Instant.parse("2026-11-23T10:00:00Z");

		void advance(Duration duration) {
			now = now.plus(duration);
		}

		@Override
		public Instant instant() {
			return now;
		}

		@Override
		public ZoneId getZone() {
			return ZoneId.of("UTC");
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}

	}

}
