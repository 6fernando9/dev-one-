package io.onedev.server.ai.tools.configuration;

import static io.onedev.server.ai.ToolUtils.convertToJson;
import static io.onedev.server.ai.tools.configuration.ConfigurationToolUtils.limit;
import static io.onedev.server.ai.tools.configuration.ConfigurationToolUtils.text;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.apache.shiro.authz.UnauthorizedException;
import org.apache.shiro.subject.Subject;

import com.fasterxml.jackson.databind.JsonNode;

import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import io.onedev.server.OneDev;
import io.onedev.server.ai.TaskTool;
import io.onedev.server.ai.ToolExecutionResult;
import io.onedev.server.security.SecurityUtils;
import io.onedev.server.service.ConfigurationAuditService;
import io.onedev.server.service.ProjectService;

public final class ListAudits implements TaskTool {

	private final long projectId;

	public ListAudits(long projectId) {
		this.projectId = projectId;
	}

	@Override
	public ToolSpecification getSpecification() {
		return ToolSpecification.builder()
				.name("listAudits")
				.description("List configuration audits of current project, optionally filtered by audit status (IN_PROGRESS, COMPLETED, FAILED), audit type (PCA, FCA) or baseline name.")
				.parameters(JsonObjectSchema.builder()
						.addStringProperty("status").description("Optional audit status: IN_PROGRESS, COMPLETED, FAILED")
						.addStringProperty("type").description("Optional audit type: PCA or FCA")
						.addStringProperty("baseline").description("Optional baseline name")
						.addIntegerProperty("limit").description("Maximum number of audits to return (default 50, max 100)")
						.build())
				.build();
	}

	@Override
	public ToolExecutionResult execute(Subject subject, JsonNode arguments) {
		var project = OneDev.getInstance(ProjectService.class).load(projectId);
		if (!SecurityUtils.canReadCode(subject, project))
			throw new UnauthorizedException();

		String status = null;
		String type = null;
		String baseline = text(arguments, "baseline");
		try {
			String statusText = text(arguments, "status");
			if (statusText != null)
				status = normalizeAuditStatus(statusText);
			String typeText = text(arguments, "type");
			if (typeText != null)
				type = normalizeAuditType(typeText);
		} catch (IllegalArgumentException e) {
			return new ToolExecutionResult(convertToJson(Map.of("successful", false,
					"failReason", e.getMessage())), false);
		}
		int max = limit(arguments, "limit", 50, 100);

		var auditService = OneDev.getInstance(ConfigurationAuditService.class);
		List<Map<String, Object>> result = new ArrayList<>();
		for (var audit : auditService.query(project)) {
			if (result.size() >= max)
				break;
			if (status != null && !status.equals(audit.getStatus().name()))
				continue;
			if (type != null && !type.equals(audit.getType().name()))
				continue;
			if (baseline != null && (audit.getBaseline() == null
					|| !audit.getBaseline().getName().equalsIgnoreCase(baseline)))
				continue;
			int open = 0, resolved = 0, accepted = 0, highOpen = 0;
			for (var finding : auditService.getFindings(audit)) {
				if ("OPEN".equals(finding.getFindingStatus())) {
					open++;
					if (finding.getSeverity() == io.onedev.server.model.ConfigurationAuditFinding.Severity.HIGH
							|| finding.getSeverity() == io.onedev.server.model.ConfigurationAuditFinding.Severity.CRITICAL)
						highOpen++;
				} else if ("RESOLVED".equals(finding.getFindingStatus())) {
					resolved++;
				} else if ("ACCEPTED".equals(finding.getFindingStatus())) {
					accepted++;
				}
			}
			Map<String, Object> map = new LinkedHashMap<>();
			map.put("id", audit.getId());
			map.put("type", audit.getType().name());
			map.put("status", audit.getStatus().name());
			if (audit.getBaseline() != null)
				map.put("baseline", audit.getBaseline().getName() + " v" + audit.getBaseline().getVersion());
			map.put("startedAt", String.valueOf(audit.getStartedAt()));
			map.put("completedAt", String.valueOf(audit.getCompletedAt()));
			map.put("conclusion", audit.getConclusion());
			map.put("findingsOpen", open);
			map.put("findingsResolved", resolved);
			map.put("findingsAccepted", accepted);
			map.put("findingsHighOpen", highOpen);
			result.add(map);
		}

		Map<String, Object> data = new LinkedHashMap<>();
		data.put("successful", true);
		data.put("count", result.size());
		data.put("audits", result);
		return new ToolExecutionResult(convertToJson(data), false);
	}

	private static String normalizeAuditStatus(String raw) {
		String n = raw.trim().toLowerCase(Locale.ROOT).replace("-", "_").replace(" ", "_");
		return switch (n) {
			case "in_progress", "inprogress", "en_progreso", "en_curso", "en_proceso" -> "IN_PROGRESS";
			case "completed", "completado", "completada", "completo" -> "COMPLETED";
			case "failed", "fallido", "fallida", "fallo" -> "FAILED";
			default -> {
				try {
					yield io.onedev.server.model.support.configuration.AuditStatus.valueOf(n.toUpperCase(Locale.ROOT)).name();
				} catch (IllegalArgumentException e) {
					throw new IllegalArgumentException("Invalid audit status '" + raw + "'. Allowed values: IN_PROGRESS, COMPLETED, FAILED");
				}
			}
		};
	}

	private static String normalizeAuditType(String raw) {
		String n = raw.trim().toLowerCase(Locale.ROOT);
		return switch (n) {
			case "pca", "fisica", "auditoria fisica", "physical" -> "PCA";
			case "fca", "funcional", "auditoria funcional", "functional" -> "FCA";
			default -> {
				try {
					yield io.onedev.server.model.support.configuration.AuditType.valueOf(n.toUpperCase(Locale.ROOT)).name();
				} catch (IllegalArgumentException e) {
					throw new IllegalArgumentException("Invalid audit type '" + raw + "'. Allowed values: PCA, FCA");
				}
			}
		};
	}
}
