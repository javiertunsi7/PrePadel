package com.prepadel.web;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.time.Clock;
import java.time.Duration;
import java.util.HexFormat;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cuenta algo por conexión durante una hora: altas nuevas, contraseñas equivocadas.
 *
 * La cuenta vive en memoria: se pone a cero al reiniciar y vale mientras haya
 * un solo servidor. La dirección IP no se guarda en la base de datos.
 */
public final class HourlyCounter {

	public static final Duration WINDOW = Duration.ofHours(1);

	/** A partir de aquí se tiran las cuentas caducadas para que el mapa no crezca sin fin. */
	private static final int CLEANUP_SIZE = 10_000;

	private record Window(long startMillis, int count) {
	}

	private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
	private final Clock clock;

	public HourlyCounter(Clock clock) {
		this.clock = clock;
	}

	/** Suma uno a la conexión y devuelve cuántos lleva en su hora. */
	public int add(String remoteAddr) {
		long now = clock.millis();
		if (windows.size() > CLEANUP_SIZE) {
			windows.values().removeIf(window -> expired(window, now));
		}
		return windows.compute(clientKey(remoteAddr),
				(key, current) -> current == null || expired(current, now) ? new Window(now, 1)
						: new Window(current.startMillis(), current.count() + 1))
			.count();
	}

	/** Cuántos lleva la conexión en su hora, sin sumar nada. */
	public int count(String remoteAddr) {
		Window window = windows.get(clientKey(remoteAddr));
		return window == null || expired(window, clock.millis()) ? 0 : window.count();
	}

	/** Segundos que faltan para que la cuenta de la conexión vuelva a cero (como mínimo 1, para Retry-After). */
	public long secondsLeft(String remoteAddr) {
		Window window = windows.get(clientKey(remoteAddr));
		long now = clock.millis();
		long end = window == null ? now : window.startMillis() + WINDOW.toMillis();
		return Math.max(1, (end - now + 999) / 1000);
	}

	private static boolean expired(Window window, long now) {
		return now - window.startMillis() >= WINDOW.toMillis();
	}

	/**
	 * En IPv6 cada casa recibe un bloque entero de direcciones (los primeros 64 bits)
	 * y puede cambiar de una a otra a voluntad: se cuenta por bloque, no por dirección.
	 */
	private static String clientKey(String remoteAddr) {
		try {
			if (InetAddress.ofLiteral(remoteAddr) instanceof Inet6Address v6) {
				return HexFormat.of().formatHex(v6.getAddress(), 0, 8);
			}
		} catch (IllegalArgumentException | NullPointerException notAnAddress) {
			// se cuenta tal cual llega
		}
		return String.valueOf(remoteAddr);
	}

}
