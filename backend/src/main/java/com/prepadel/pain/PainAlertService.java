package com.prepadel.pain;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

/** Decide cuándo la app debe decirle al jugador que pare y consulte a un profesional. */
@Service
public class PainAlertService {

	/** Los avisos miran el dolor de estos últimos días: un registro más antiguo ya no cuenta. */
	public static final Duration HISTORY = Duration.ofDays(90);

	/**
	 * «Para y consulta»: zona y dolor. Lo revisa el fisio (ReviewCatalog) y la app lo repite cuando
	 * registra el dolor sin cobertura (highPainMessage en copy.ts; un test comprueba que coinciden).
	 */
	public static final String HIGH_PAIN_MESSAGE = "%s: dolor de %d/10. Para el programa y consulta con un fisioterapeuta o médico antes de seguir.";

	/** Dolor que dura: zona, días y umbral. Lo revisa el fisio (ReviewCatalog). */
	public static final String PERSISTENT_PAIN_MESSAGE = "%s: llevas al menos %d días con molestias de %d/10 o más. Te recomendamos consultar con un fisioterapeuta.";

	private final PainRules rules;

	public PainAlertService(PainRules rules) {
		this.rules = rules;
	}

	/**
	 * @param newestFirst registros del jugador, del más reciente al más antiguo
	 * @param zoneNames   nombre visible de cada zona, en el orden en que se muestran
	 */
	public List<PainAlert> evaluate(List<PainEntry> newestFirst, Map<String, String> zoneNames) {
		List<PainAlert> alerts = new ArrayList<>();
		zoneNames.forEach((zone, name) -> {
			List<PainEntry> entries = newestFirst.stream().filter(entry -> entry.getZoneCode().equals(zone)).toList();
			if (entries.isEmpty()) {
				return;
			}
			PainEntry latest = entries.getFirst();
			if (latest.getScore() >= rules.consultScore()) {
				alerts.add(new PainAlert(zone, PainAlert.Kind.HIGH_PAIN,
						HIGH_PAIN_MESSAGE.formatted(name, latest.getScore())));
			}
			else if (persistsTooLong(entries)) {
				alerts.add(new PainAlert(zone, PainAlert.Kind.PERSISTENT_PAIN,
						PERSISTENT_PAIN_MESSAGE.formatted(name, rules.persistentDays(), rules.persistentScore())));
			}
		});
		return alerts;
	}

	/** Racha de registros seguidos, contando desde el último, que no bajan del umbral. */
	private boolean persistsTooLong(List<PainEntry> newestFirst) {
		PainEntry latest = newestFirst.getFirst();
		PainEntry oldestInStreak = null;
		for (PainEntry entry : newestFirst) {
			if (entry.getScore() < rules.persistentScore()) {
				break;
			}
			oldestInStreak = entry;
		}
		return oldestInStreak != null
				&& Duration.between(oldestInStreak.getRecordedAt(), latest.getRecordedAt()).toDays() >= rules
						.persistentDays();
	}

}
