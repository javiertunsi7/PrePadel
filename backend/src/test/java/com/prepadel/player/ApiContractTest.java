package com.prepadel.player;

import java.lang.reflect.Field;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.jayway.jsonpath.JsonPath;
import com.prepadel.pain.PainContext;
import com.prepadel.pain.PainEntry;
import com.prepadel.pain.PainEntryRepository;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.json.JsonMapper;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Une la API con la app: escribe su forma en frontend/src/lib/api-contract.ts, que `npm run build`
 * comprueba con tsc. Si la forma cambia, reescribe el fichero y falla: hay que revisar el cambio,
 * ajustar la app si hace falta y subir los dos.
 *
 * Respuestas: recorre la API hasta llenar todos los campos, y tsc comprueba que encajan con
 * frontend/src/lib/types.ts. Los valores se cambian por otros fijos ("texto", 0) salvo los que parecen
 * de una lista cerrada (WARMUP, HIGH_PAIN...), y de cada lista queda un ejemplo por cada forma
 * distinta: el fichero solo cambia cuando cambia la forma de la API, no el contenido.
 *
 * Peticiones: de cada record que recibe un cuerpo (@RequestBody) sale su tipo en RequestBodies, y
 * sync.ts y api.ts envían con esos tipos. Así tsc avisa si la app manda un campo que el servidor no
 * lee, que Spring ignoraría sin dar error.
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
				// Generado por ApiContractTest (backend) a partir de la API de verdad: no se edita a mano.
				// Respuestas: `npm run build` comprueba con tsc que encajan con types.ts. Solo guardan la forma:
				// los textos y números son de relleno, y de cada lista queda un ejemplo por cada forma distinta.
				// Peticiones: RequestBodies sale de los records Java que reciben cada cuerpo. sync.ts y api.ts
				// envían con esos tipos, así que tsc avisa si la app manda un campo que el servidor no lee.
				import type { Content, PlayerState, ReviewState } from './types';

				export const content = %s satisfies Content;

				export const me = %s satisfies PlayerState;

				export const review = %s satisfies ReviewState;

				/** Cuerpo que acepta cada ruta, por método y sin el /api del principio. Un campo con ? puede faltar o ir a null. */
				export type RequestBodies = %s;
				""".formatted(sample(content), sample(me), sample(review), requestBodies());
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

	/** RequestBodies: el record de cada @RequestBody, agrupado por método y por ruta (sin el /api). */
	private String requestBodies() {
		RequestMappingHandlerMapping mapping = context.getBean("requestMappingHandlerMapping",
				RequestMappingHandlerMapping.class);
		Map<String, Map<String, Class<?>>> bodies = new TreeMap<>();
		mapping.getHandlerMethods().forEach((info, handler) -> {
			for (MethodParameter parameter : handler.getMethodParameters()) {
				if (!parameter.hasParameterAnnotation(RequestBody.class)) {
					continue;
				}
				Set<RequestMethod> methods = info.getMethodsCondition().getMethods();
				assertThat(methods).as("Ruta con cuerpo sin método HTTP: %s", info).isNotEmpty();
				for (RequestMethod method : methods) {
					for (String path : info.getPatternValues()) {
						assertThat(path).as("Ruta con cuerpo fuera de /api").startsWith("/api/");
						bodies.computeIfAbsent(method.name(), name -> new TreeMap<>())
							.put(path.substring("/api".length()), parameter.getParameterType());
					}
				}
			}
		});
		StringBuilder out = new StringBuilder("{\n");
		bodies.forEach((method, byPath) -> {
			out.append("  ").append(method).append(": {\n");
			byPath.forEach((path, type) -> {
				out.append("    '").append(path).append("': ");
				writeType(type, "    ", out);
				out.append(";\n");
			});
			out.append("  };\n");
		});
		return out.append('}').toString();
	}

	/** Un tipo Java de los cuerpos de petición en TypeScript. Si un record usa uno nuevo, hay que añadirlo aquí. */
	private static void writeType(Type type, String indent, StringBuilder out) {
		if (type == String.class || type == UUID.class || type == Instant.class) {
			out.append("string");
		}
		else if (type == Integer.class || type == int.class) {
			out.append("number");
		}
		else if (type == Boolean.class || type == boolean.class) {
			out.append("boolean");
		}
		else if (type instanceof Class<?> enumType && enumType.isEnum()) {
			out.append(Arrays.stream(enumType.getEnumConstants())
				.map(constant -> "'" + ((Enum<?>) constant).name() + "'")
				.collect(Collectors.joining(" | ")));
		}
		else if (type instanceof ParameterizedType map && map.getRawType() == Map.class
				&& map.getActualTypeArguments()[0] == String.class) {
			out.append("Record<string, ");
			writeType(map.getActualTypeArguments()[1], indent, out);
			out.append('>');
		}
		else if (type instanceof Class<?> record && record.isRecord()) {
			String inner = indent + "  ";
			out.append("{\n");
			for (RecordComponent component : record.getRecordComponents()) {
				boolean required = required(record, component);
				out.append(inner).append(component.getName()).append(required ? ": " : "?: ");
				writeType(component.getGenericType(), inner, out);
				out.append(required ? ";\n" : " | null;\n");
			}
			out.append(indent).append('}');
		}
		else {
			throw new AssertionError("No sé escribir en TypeScript el tipo " + type.getTypeName()
					+ " de un cuerpo de petición: añádelo en ApiContractTest.writeType");
		}
	}

	/** Un campo puede faltar o ir a null salvo que la validación lo exija o sea un primitivo (int, boolean). */
	private static boolean required(Class<?> record, RecordComponent component) {
		if (component.getType().isPrimitive()) {
			return true;
		}
		Field field = Arrays.stream(record.getDeclaredFields())
			.filter(candidate -> candidate.getName().equals(component.getName()))
			.findFirst()
			.orElseThrow();
		return Stream.of(NotNull.class, NotBlank.class, NotEmpty.class).anyMatch(field::isAnnotationPresent);
	}

}
