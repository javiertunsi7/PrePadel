package com.prepadel.progress;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import com.prepadel.common.ClientTime;
import com.prepadel.content.Program;
import com.prepadel.content.ProgramRepository;
import com.prepadel.content.ProgramWeek;
import com.prepadel.content.Routine;
import com.prepadel.content.RoutineRepository;
import com.prepadel.pain.PainAlertService;
import com.prepadel.pain.PainEntryRepository;
import com.prepadel.pain.PainRules;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Progreso en los programas. Se avanza por sesiones hechas, no por calendario:
 * la semana 2 se abre al completar las sesiones de la semana 1, tarde lo que tarde.
 */
@Service
public class ProgressService {

	/** Por dónde va el jugador en su programa activo. */
	public record EnrollmentProgress(
			String programSlug,
			int currentWeek,
			int totalWeeks,
			int sessionsDoneThisWeek,
			int sessionsPerWeek,
			String routineSlug,
			boolean completed,
			Instant startedAt) {
	}

	private final ProgramEnrollmentRepository enrollmentRepository;
	private final RoutineCompletionRepository completionRepository;
	private final ProgramRepository programRepository;
	private final RoutineRepository routineRepository;
	private final RoutineAbandonmentRepository abandonmentRepository;
	private final PainEntryRepository painRepository;
	private final PainRules painRules;
	private final Clock clock;

	public ProgressService(ProgramEnrollmentRepository enrollmentRepository,
			RoutineCompletionRepository completionRepository, ProgramRepository programRepository,
			RoutineRepository routineRepository, RoutineAbandonmentRepository abandonmentRepository,
			PainEntryRepository painRepository, PainRules painRules, Clock clock) {
		this.abandonmentRepository = abandonmentRepository;
		this.enrollmentRepository = enrollmentRepository;
		this.completionRepository = completionRepository;
		this.programRepository = programRepository;
		this.routineRepository = routineRepository;
		this.painRepository = painRepository;
		this.painRules = painRules;
		this.clock = clock;
	}

	/**
	 * Empieza un programa. Sustituye al que hubiera activo; repetir el mismo a medias no lo reinicia y
	 * reenviar la misma alta (mismo id) no hace nada. Empieza a la hora del móvil, como el resto de lo
	 * que llega de la cola: el dolor registrado sin cobertura después de apuntarse ya cuenta como del programa.
	 */
	@Transactional
	public void enroll(UUID playerId, EnrollmentRequest request) {
		String programSlug = request.programSlug();
		if (!programRepository.existsById(programSlug)) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Programa desconocido: " + programSlug);
		}
		// Dos pestañas que envían su cola a la vez dejarían dos programas activos, y con dos el
		// estado del jugador ya no se puede leer: sus altas van de una en una.
		enrollmentRepository.lockPlayer(playerId);
		if (request.id() != null && enrollmentRepository.existsById(request.id())) {
			return; // reintento de un alta que ya llegó
		}
		Optional<ProgramEnrollment> current = enrollmentRepository.findByPlayerIdAndActiveTrue(playerId);
		if (current.isPresent()) {
			ProgramEnrollment enrollment = current.get();
			if (enrollment.getProgramSlug().equals(programSlug) && !progressOf(enrollment).completed()) {
				return;
			}
			enrollment.deactivate();
		}
		UUID id = request.id() != null ? request.id() : UUID.randomUUID();
		enrollmentRepository.save(new ProgramEnrollment(id, playerId, programSlug,
				ClientTime.orNow(request.startedAt(), clock.instant())));
	}

	@Transactional
	public void complete(UUID playerId, CompletionRequest request) {
		if (completionRepository.existsById(request.id())) {
			return; // reintento de una rutina que ya llegó
		}
		Routine routine = routineRepository.findById(request.routineSlug())
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"Rutina desconocida: " + request.routineSlug()));
		Instant completedAt = ClientTime.orNow(request.completedAt(), clock.instant());
		UUID enrollmentId = null;
		Integer week = null;
		Optional<ProgramEnrollment> active = enrollmentRepository.findByPlayerIdAndActiveTrue(playerId);
		if (active.isPresent()) {
			EnrollmentProgress progress = progressOf(active.get());
			// Hecha «igualmente» con el aviso de para y consulta en su zona: se guarda, pero el programa no avanza.
			if (!progress.completed() && progress.routineSlug().equals(request.routineSlug())
					&& !stoppedByPain(playerId, routine.getZoneCode(), completedAt)) {
				enrollmentId = active.get().getId();
				week = progress.currentWeek();
			}
		}
		completionRepository.save(new RoutineCompletion(request.id(), playerId, request.routineSlug(), enrollmentId,
				week, completedAt));
	}

	/**
	 * La regla del aviso «para y consulta» ({@link PainAlertService}) a esa hora: el último dolor de la
	 * zona hasta entonces, si es de los últimos {@link PainAlertService#HISTORY}, llega al umbral.
	 */
	private boolean stoppedByPain(UUID playerId, String zone, Instant at) {
		return zone != null && painRepository
			.findFirstByPlayerIdAndZoneCodeAndRecordedAtLessThanEqualOrderByRecordedAtDesc(playerId, zone, at)
			.filter(entry -> entry.getRecordedAt().isAfter(at.minus(PainAlertService.HISTORY)))
			.map(entry -> entry.getScore() >= painRules.consultScore())
			.orElse(false);
	}

	/** El jugador ha salido de una rutina a medias. No cambia su progreso: solo se anota dónde lo dejó. */
	@Transactional
	public void abandon(UUID playerId, AbandonmentRequest request) {
		if (abandonmentRepository.existsById(request.id())) {
			return; // reintento de un aviso que ya llegó
		}
		if (abandonmentRepository.countSteps(request.routineSlug(), request.exerciseSlug()) == 0) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"El ejercicio " + request.exerciseSlug() + " no es de la rutina " + request.routineSlug());
		}
		abandonmentRepository.save(new RoutineAbandonment(request.id(), playerId, request.routineSlug(),
				request.exerciseSlug(), ClientTime.orNow(request.abandonedAt(), clock.instant())));
	}

	@Transactional(readOnly = true)
	public Optional<EnrollmentProgress> activeProgress(UUID playerId) {
		return enrollmentRepository.findByPlayerIdAndActiveTrue(playerId).map(this::progressOf);
	}

	private EnrollmentProgress progressOf(ProgramEnrollment enrollment) {
		Program program = programRepository.findWithWeeks(enrollment.getProgramSlug()).orElseThrow();
		Map<Integer, Long> sessionsPerWeek = completionRepository.findByEnrollmentId(enrollment.getId()).stream()
				.collect(Collectors.groupingBy(RoutineCompletion::getWeekNumber, Collectors.counting()));

		List<ProgramWeek> weeks = program.getWeeks();
		for (ProgramWeek week : weeks) {
			int done = sessionsPerWeek.getOrDefault(week.getWeekNumber(), 0L).intValue();
			if (done < program.getSessionsPerWeek()) {
				return new EnrollmentProgress(program.getSlug(), week.getWeekNumber(), weeks.size(), done,
						program.getSessionsPerWeek(), week.getRoutineSlug(), false, enrollment.getStartedAt());
			}
		}
		ProgramWeek last = weeks.getLast();
		return new EnrollmentProgress(program.getSlug(), last.getWeekNumber(), weeks.size(),
				program.getSessionsPerWeek(), program.getSessionsPerWeek(), last.getRoutineSlug(), true,
				enrollment.getStartedAt());
	}

}
