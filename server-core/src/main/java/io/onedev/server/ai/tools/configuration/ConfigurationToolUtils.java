package io.onedev.server.ai.tools.configuration;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.fasterxml.jackson.databind.JsonNode;

import io.onedev.server.model.ConfigurationItem;
import io.onedev.server.model.Project;
import io.onedev.server.model.support.configuration.ConfigurationItemStatus;
import io.onedev.server.model.support.configuration.ConfigurationItemType;

final class ConfigurationToolUtils {

	private ConfigurationToolUtils() {
	}

	static int limit(JsonNode arguments, String field, int defaultValue, int max) {
		if (arguments != null && arguments.has(field) && arguments.get(field).isNumber()) {
			int value = arguments.get(field).asInt();
			if (value > 0)
				return Math.min(value, max);
		}
		return defaultValue;
	}

	@Nullable
	static String text(JsonNode arguments, String field) {
		if (arguments != null && arguments.has(field) && !arguments.get(field).isNull()) {
			String value = arguments.get(field).asText().trim();
			if (!value.isEmpty())
				return value;
		}
		return null;
	}

	@Nullable
	static Long longValue(JsonNode arguments, String field) {
		if (arguments != null && arguments.has(field) && arguments.get(field).isNumber())
			return arguments.get(field).asLong();
		return null;
	}

	private static String normalize(String value) {
		String lower = value.trim().toLowerCase(Locale.ROOT);
		String stripped = Normalizer.normalize(lower, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
		return stripped.replaceAll("[-_]+", " ").replaceAll("\\s+", " ").trim();
	}

	private static String allowedNames(Enum<?>[] values) {
		StringBuilder sb = new StringBuilder();
		for (Enum<?> value : values) {
			if (sb.length() > 0)
				sb.append(", ");
			sb.append(value.name());
		}
		return sb.toString();
	}

	static ConfigurationItemType parseType(String raw) {
		String n = normalize(raw);
		ConfigurationItemType type = switch (n) {
			case "requirement", "requisito", "requisitos", "requisito funcional", "rf" -> ConfigurationItemType.REQUIREMENT;
			case "source code", "sourcecode", "source", "codigo", "codigo fuente", "src" -> ConfigurationItemType.SOURCE_CODE;
			case "test spec", "testspec", "test", "tests", "prueba", "pruebas", "prueba unitaria" -> ConfigurationItemType.TEST_SPEC;
			case "infrastructure iac", "infrastructure", "infraestructura", "iac" -> ConfigurationItemType.INFRASTRUCTURE_IAC;
			case "adr", "decision", "decisiones", "decision tecnica", "architecture decision record" -> ConfigurationItemType.ADR;
			case "data model erd", "modelo de datos", "erd", "db", "base de datos", "esquema" -> ConfigurationItemType.DATA_MODEL_ERD;
			case "architecture wiki", "wiki", "arquitectura", "documentacion", "doc", "documentacion de arquitectura" -> ConfigurationItemType.ARCHITECTURE_WIKI;
			case "project task", "tarea", "tareas", "task", "issue", "issue task" -> ConfigurationItemType.PROJECT_TASK;
			case "pull request", "pr" -> ConfigurationItemType.PULL_REQUEST;
			case "build", "builds", "construccion" -> ConfigurationItemType.BUILD;
			case "package", "paquete", "packages" -> ConfigurationItemType.PACKAGE;
			default -> null;
		};
		if (type != null)
			return type;
		try {
			return ConfigurationItemType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			throw new IllegalArgumentException("Invalid type '" + raw + "'. Allowed values: " + allowedNames(ConfigurationItemType.values()));
		}
	}

	static ConfigurationItemStatus parseStatus(String raw) {
		String n = normalize(raw);
		ConfigurationItemStatus status = switch (n) {
			case "draft", "borrador", "sin revisar" -> ConfigurationItemStatus.DRAFT;
			case "under review", "underreview", "en revision", "revision", "en revision tecnica" -> ConfigurationItemStatus.UNDER_REVIEW;
			case "approved", "aprobado", "aprobada", "aceptado" -> ConfigurationItemStatus.APPROVED;
			case "baselined", "baseline", "en baseline", "en linea base", "linea base", "congelado" -> ConfigurationItemStatus.BASELINED;
			case "changed", "cambiado", "cambiada", "modificado" -> ConfigurationItemStatus.CHANGED;
			case "rejected", "rechazado", "rechazada" -> ConfigurationItemStatus.REJECTED;
			case "deprecated", "deprecado", "deprecada", "obsoleto" -> ConfigurationItemStatus.DEPRECATED;
			default -> null;
		};
		if (status != null)
			return status;
		try {
			return ConfigurationItemStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			throw new IllegalArgumentException("Invalid status '" + raw + "'. Allowed values: " + allowedNames(ConfigurationItemStatus.values()));
		}
	}

	static String parseBaselineStatus(String raw) {
		String n = normalize(raw);
		String status = switch (n) {
			case "draft", "borrador" -> "DRAFT";
			case "pending approval", "pendingapproval", "pendiente", "pendiente de aprobacion" -> "PENDING_APPROVAL";
			case "approved", "aprobado", "aprobada", "oficial" -> "APPROVED";
			case "superseded", "reemplazada", "sustituida", "reemplazado" -> "SUPERSEDED";
			default -> null;
		};
		if (status != null)
			return status;
		try {
			return io.onedev.server.model.support.configuration.BaselineStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT)).name();
		} catch (IllegalArgumentException e) {
			throw new IllegalArgumentException("Invalid baseline status '" + raw + "'. Allowed values: "
					+ allowedNames(io.onedev.server.model.support.configuration.BaselineStatus.values()));
		}
	}

	static String parseFindingStatus(String raw) {
		String n = normalize(raw);
		String status = switch (n) {
			case "open", "abierto", "abierta", "pendiente" -> "OPEN";
			case "resolved", "resuelto", "resuelta", "corregido" -> "RESOLVED";
			case "accepted", "aceptado", "aceptada", "waiver", "aceptado formalmente" -> "ACCEPTED";
			default -> null;
		};
		if (status != null)
			return status;
		throw new IllegalArgumentException("Invalid finding status '" + raw + "'. Allowed values: OPEN, RESOLVED, ACCEPTED");
	}

	static String parseSeverity(String raw) {
		try {
			return io.onedev.server.model.ConfigurationAuditFinding.Severity.valueOf(raw.trim().toUpperCase(Locale.ROOT)).name();
		} catch (IllegalArgumentException e) {
			throw new IllegalArgumentException("Invalid severity '" + raw + "'. Allowed values: "
					+ allowedNames(io.onedev.server.model.ConfigurationAuditFinding.Severity.values()));
		}
	}

	static Map<String, Object> itemSummary(ConfigurationItem item) {
		Map<String, Object> map = new LinkedHashMap<>();
		map.put("id", item.getId());
		map.put("code", item.getCode());
		map.put("type", item.getType().name());
		map.put("title", item.getTitle());
		map.put("reference", item.getReference());
		map.put("status", item.getStatus().name());
		map.put("approvedVersion", item.getApprovedVersion());
		map.put("lastSyncedHash", item.getLastSyncedHash());
		return map;
	}

	static void ensureSameProject(ConfigurationItem item, Project project) {
		if (item.getProject() == null || !item.getProject().getId().equals(project.getId()))
			throw new IllegalArgumentException("Element not found in current project");
	}
}
