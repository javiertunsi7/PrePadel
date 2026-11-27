package com.prepadel.web;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.Base64;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Puerta con una sola contraseña para las páginas internas (panel de retención,
 * revisión del fisio). Va en la cabecera "Basic base64(usuario:contraseña)"; el
 * usuario da igual. Sin contraseña configurada, o con una de menos de
 * {@value #MIN_LENGTH} caracteres, la página no existe (404).
 *
 * Para que nadie pueda probar contraseñas sin fin, la conexión que se equivoca
 * {@value #MAX_FAILURES} veces se queda una hora sin entrar, aunque después acierte.
 */
public final class PasswordGate {

	private static final Logger log = LoggerFactory.getLogger(PasswordGate.class);

	/** Lo que pide el NIST (SP 800-63B-4) a una contraseña que es la única llave. */
	static final int MIN_LENGTH = 15;

	/** Quien sabe la contraseña se equivoca alguna vez al teclearla, no diez veces en una hora. */
	static final int MAX_FAILURES = 10;

	private final String setting;
	private final byte[] password;
	private final boolean browserPrompt;
	private final HourlyCounter failures;

	/**
	 * @param setting       nombre de la propiedad, para que el log diga de qué página habla
	 * @param browserPrompt true si el navegador debe pedir la contraseña con su ventana propia
	 *                      (página que se abre directamente); false si la pide la app
	 */
	public PasswordGate(String setting, String password, boolean browserPrompt) {
		this(setting, password, browserPrompt, Clock.systemUTC());
	}

	PasswordGate(String setting, String password, boolean browserPrompt, Clock clock) {
		String configured = password == null ? "" : password;
		if (!configured.isEmpty() && configured.length() < MIN_LENGTH) {
			log.warn("{} tiene menos de {} caracteres: la página no existe hasta que pongas una más larga", setting,
					MIN_LENGTH);
			configured = "";
		}
		this.setting = setting;
		this.password = configured.getBytes(StandardCharsets.UTF_8);
		this.browserPrompt = browserPrompt;
		this.failures = new HourlyCounter(clock);
	}

	public void check(HttpServletRequest request, HttpServletResponse response) {
		if (password.length == 0) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}
		response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
		String client = request.getRemoteAddr();
		if (failures.count(client) >= MAX_FAILURES) {
			response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(failures.secondsLeft(client)));
			throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
					"Demasiadas contraseñas equivocadas desde esta conexión. Prueba de nuevo más tarde.");
		}
		String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
		if (MessageDigest.isEqual(password, passwordFrom(authorization))) {
			return;
		}
		// Sin cabecera no es un intento: así llega el navegador antes de pedirla.
		if (authorization != null && failures.add(client) == MAX_FAILURES) {
			// Una vez por conexión y hora, y sin la IP. Si deja fuera a quien no se ha equivocado, lo más
			// probable es que el servidor vea a todos con la IP del proxy del alojamiento.
			log.warn("Tope de contraseñas alcanzado ({} equivocadas en una hora) para {} en una conexión, que no "
					+ "entra durante una hora. Si deja fuera a quien no se ha equivocado, revisa "
					+ "PREPADEL_TRUSTED_PROXIES (docs/despliegue.md)", MAX_FAILURES, setting);
		}
		if (browserPrompt) {
			response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Basic realm=\"PrePadel\", charset=\"UTF-8\"");
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Contraseña incorrecta");
	}

	/** Devuelve la contraseña de la cabecera, o vacío si no viene bien formada. */
	static byte[] passwordFrom(String authorization) {
		if (authorization == null || !authorization.regionMatches(true, 0, "Basic ", 0, 6)) {
			return new byte[0];
		}
		try {
			String credentials = new String(Base64.getDecoder().decode(authorization.substring(6).trim()),
					StandardCharsets.UTF_8);
			int colon = credentials.indexOf(':');
			return colon < 0 ? new byte[0] : credentials.substring(colon + 1).getBytes(StandardCharsets.UTF_8);
		} catch (IllegalArgumentException notBase64) {
			return new byte[0];
		}
	}

}
