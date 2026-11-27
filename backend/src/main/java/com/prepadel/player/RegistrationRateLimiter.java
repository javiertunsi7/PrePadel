package com.prepadel.player;

import java.time.Clock;

import com.prepadel.web.HourlyCounter;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Tope de jugadores nuevos por conexión y hora. Crear un jugador no pide
 * token, así que sin tope cualquiera podría llenar la base de datos.
 * La cuenta la lleva {@link HourlyCounter}, en memoria.
 */
@Component
public class RegistrationRateLimiter implements HandlerInterceptor {

	private static final Logger log = LoggerFactory.getLogger(RegistrationRateLimiter.class);

	private final HourlyCounter registrations;
	private final int limit;

	@Autowired
	public RegistrationRateLimiter(@Value("${prepadel.rate-limit.registrations-per-hour}") int limit) {
		this(limit, Clock.systemUTC());
	}

	RegistrationRateLimiter(int limit, Clock clock) {
		this.registrations = new HourlyCounter(clock);
		this.limit = limit;
	}

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
		if (!"POST".equals(request.getMethod())) {
			return true;
		}
		String client = request.getRemoteAddr();
		int count = registrations.add(client);
		if (count > limit) {
			if (count == limit + 1) {
				// Una vez por conexión y hora, y sin la IP. Si le pasa a jugadores normales, lo más
				// probable es que el servidor los vea a todos con la IP del proxy del alojamiento.
				log.warn("Tope de altas alcanzado ({} por hora) en una conexión. Si les pasa a jugadores distintos, "
						+ "revisa PREPADEL_TRUSTED_PROXIES (docs/despliegue.md)", limit);
			}
			response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(registrations.secondsLeft(client)));
			throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
					"Demasiados registros desde esta conexión. Prueba de nuevo más tarde.");
		}
		return true;
	}

}
