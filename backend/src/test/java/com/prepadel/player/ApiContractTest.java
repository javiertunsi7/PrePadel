package com.prepadel.player;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;

import com.jayway.jsonpath.JsonPath;
import com.prepadel.pain.PainContext;
import com.prepadel.pain.PainEntry;
import com.prepadel.pain.PainEntryRepository;
import tools.jackson.databind.json.JsonMapper;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Une las respuestas de la API con los tipos de la app (frontend/src/lib/types.ts). Recorre la API
 * hasta llenar todos los campos y escribe su forma en frontend/src/lib/api-contract.ts, que
 * `npm run build` comprueba con tsc contra types.ts. Si la forma cambia, reescribe el fichero y falla:
 * hay que revisar el cambio, ajustar types.ts si hace falta y subir los dos.
 *
 * Los valores se cambian por otros fijos ("texto", 0) salvo los que parecen de una lista cerrada
 * (WARMUP, HIGH_PAIN...), y de cada lista queda un ejemplo por cada forma distinta: el fichero solo
 * cambia cuando cambia la forma de la API, no el contenido.
 */
@SpringBootTest(properties = "prepadel.review.password=clave-del-fisio")
@ActiveProfiles("test")
class ApiContractTest {

	private static final Path CONTRACT = Path.of("..", "frontend", "src", "lib", "api-contract.ts");

	private static final Pattern CLOSED_LIST_VALUE = Pattern.compile("[A-Z][A-Z0-9_]*");

	private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*");

	@Autowired
	private WebApplicationContext context;

	@Autowired
	private PlayerRepository playerRepository;

	@Autowired
	private PainEntryRepository painRepository;

	@Autowired
	private JdbcTemplate jdbc;

	private final JsonMapper json = JsonMapper.builder().build();

	private MockMvc mvc;

	// La base de datos en memoria es compartida con otros tests: la revisión se deja como estaba.
	@AfterEach
	void resetReview() {
		jdbc.update("delete from review_item");
		jdbc.update("update content_review set status = 'DRAFT', reviewer_name = null, reviewer_credentials = null,"
				+ " reviewed_on = null where id = 1");
	}

	@Test
	void theApiStillHasTheShapeTheAppExpects() throws Exception {
		assumeTrue(Files.isDirectory(CONTRACT.getParent()), "Sin la app al lado no hay contrato que comprobar");
		mvc = MockMvcBuilders.webAppContextSetup(context).build();

		String content = body(get("/api/content"));
		String token = JsonPath.read(body(post("/api/players").contentType(MediaType.APPLICATION_JSON).content("""
				{"age": 47, "weeklyHours": 4, "level": "INTERMEDIATE",
				 "discomfort": {"ELBOW": 3, "SHOULDER": 0, "KNEE": 2}, "healthDataConsent": true}
				""")), "$.token");
		UUID playerId = playerRepository.findByTokenHash(Tokens.hash(token)).orElseThrow().getId();
		// Rodilla con molestias desde hace días (aviso de dolor que dura) y codo a 8 (para y consulta).
		for (int daysAgo : List.of(12, 6)) {
			painRepository.save(new PainEntry(UUID.randomUUID(), playerId, "KNEE", 5, PainContext.CHECK_IN,
					Instant.now().minus(Duration.ofDays(daysAgo))));
		}
		send(token, "/api/me/enrollment", "{\"id\": \"%s\", \"programSlug\": \"codo-de-padel\"}".formatted(UUID.randomUUID()));
		send(token, "/api/me/completions", "{\"id\": \"%s\", \"routineSlug\": \"codo-semana-1\"}".formatted(UUID.randomUUID()));
		send(token, "/api/me/pain", "{\"id\": \"%s\", \"zone\": \"KNEE\", \"score\": 5}".formatted(UUID.randomUUID()));
		send(token, "/api/me/pain", "{\"id\": \"%s\", \"zone\": \"ELBOW\", \"score\": 8}".formatted(UUID.randomUUID()));
		String me = body(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token));

		// Revisión a medias y firmada: piezas pendientes, aprobadas y con cambios pedidos.
		String physio = "Basic " + Base64.getEncoder().encodeToString(":clave-del-fisio".getBytes(StandardCharsets.UTF_8));
		body(put("/api/review/items/{key}", "rule:pain").header(HttpHeaders.AUTHORIZATION, physio)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"verdict\": \"APPROVED\"}"));
		body(put("/api/review/items/{key}", "rule:risk").header(HttpHeaders.AUTHORIZATION, physio)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"verdict\": \"CHANGES\", \"comment\": \"Menos peso a la edad\"}"));
		String review = body(put("/api/review/reviewer").header(HttpHeaders.AUTHORIZATION, physio)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\": \"Ana Ruiz\", \"credentials\": \"Fisioterapeuta, col. 1234\"}"));

		String expected = """
				// Generado por ApiContractTest (backend) con respuestas de verdad de la API: no se edita a mano.
				// `npm run build` comprueba con tsc que encajan con types.ts. Solo guarda la forma: los
				// textos y números son de relleno, y de cada lista queda un ejemplo por cada forma distinta.
				import type { Content, PlayerState, ReviewState } from './types';

				export const content = %s satisfies Content;

				export const me = %s satisfies PlayerState;

				export const review = %s satisfies ReviewState;
				""".formatted(sample(content), sample(me), sample(review));
		String current = Files.exists(CONTRACT)
				? Files.readString(CONTRACT, StandardCharsets.UTF_8).replace("\r\n", "\n") : "";
		if (!current.equals(expected)) {
			Files.writeString(CONTRACT, expected, StandardCharsets.UTF_8);
		}
		assertThat(current)
			.as("La forma de la API ha cambiado y se ha reescrito frontend/src/lib/api-contract.ts. Revisa el "
					+ "cambio, pasa `npm run build` en frontend (comprueba que encaja con types.ts) y súbelo.")
			.isEqualTo(expected);
	}

	private void send(String token, String path, String body) throws Exception {
		mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)).andExpect(status().isOk());
	}

	private String body(MockHttpServletRequestBuilder request) throws Exception {
		return mvc.perform(request)
			.andExpect(status().is2xxSuccessful())
			.andReturn()
			.getResponse()
			.getContentAsString(StandardCharsets.UTF_8);
	}

	/** La respuesta como literal de TypeScript, con valores de relleno y un ejemplo por cada forma. */
	private String sample(String responseBody) {
		StringBuilder out = new StringBuilder();
		write(normalized(json.readValue(responseBody, Object.class)), "", out);
		return out.toString();
	}

	private static Object normalized(Object node) {
		if (node instanceof Map<?, ?> map) {
			Map<String, Object> result = new LinkedHashMap<>();
			map.forEach((key, value) -> result.put(String.valueOf(key), normalized(value)));
			return result;
		}
		if (node instanceof List<?> list) {
			return examples(list.stream().map(ApiContractTest::normalized).toList());
		}
		if (node instanceof String text) {
			return CLOSED_LIST_VALUE.matcher(text).matches() ? text : "texto";
		}
		if (node instanceof Number) {
			return 0;
		}
		return node; // true, false o null
	}

	/**
	 * De una lista ya normalizada, un ejemplo por cada combinación nueva de valores sueltos (texto,
	 * número, sí o no, null, un valor de lista cerrada). Las listas que lleva cada elemento se juntan
	 * todas en el primer ejemplo, otra vez con un ejemplo por forma; en los demás quedan vacías. Los
	 * ejemplos van ordenados: así no depende del orden en que los devuelva cada base de datos.
	 */
	private static List<Object> examples(List<Object> elements) {
		Map<String, Object> bySignature = new TreeMap<>();
		Map<String, List<Object>> inner = new LinkedHashMap<>();
		for (Object element : elements) {
			if (!(element instanceof Map<?, ?> map)) {
				bySignature.putIfAbsent(String.valueOf(element), element);
				continue;
			}
			StringBuilder signature = new StringBuilder();
			map.forEach((key, value) -> {
				if (value instanceof List<?> list) {
					inner.computeIfAbsent(String.valueOf(key), name -> new ArrayList<>()).addAll(list);
				}
				else {
					signature.append(key).append('=');
					write(value, "", signature);
					signature.append(';');
				}
			});
			bySignature.putIfAbsent(signature.toString(), element);
		}
		List<Object> result = new ArrayList<>(bySignature.values());
		for (int index = 0; index < result.size(); index++) {
			if (result.get(index) instanceof Map<?, ?> map) {
				boolean first = index == 0;
				Map<String, Object> example = new LinkedHashMap<>();
				map.forEach((key, value) -> example.put(String.valueOf(key),
						value instanceof List ? (first ? examples(inner.get(String.valueOf(key))) : List.of()) : value));
				result.set(index, example);
			}
		}
		return result;
	}

	private static void write(Object node, String indent, StringBuilder out) {
		String inner = indent + "  ";
		if (node instanceof Map<?, ?> map) {
			if (map.isEmpty()) {
				out.append("{}");
				return;
			}
			out.append("{\n");
			map.forEach((key, value) -> {
				String name = String.valueOf(key);
				out.append(inner).append(IDENTIFIER.matcher(name).matches() ? name : "'" + name + "'").append(": ");
				write(value, inner, out);
				out.append(",\n");
			});
			out.append(indent).append('}');
		}
		else if (node instanceof List<?> list) {
			if (list.isEmpty()) {
				out.append("[]");
				return;
			}
			out.append("[\n");
			for (Object element : list) {
				out.append(inner);
				write(element, inner, out);
				out.append(",\n");
			}
			out.append(indent).append(']');
		}
		else if (node instanceof String text) {
			out.append('\'').append(text).append('\'');
		}
		else {
			out.append(node);
		}
	}

}
