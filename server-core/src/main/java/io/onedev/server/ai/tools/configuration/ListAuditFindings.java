package io.onedev.server.ai.tools.configuration;

import static io.onedev.server.ai.ToolUtils.convertToJson;
import static io.onedev.server.ai.tools.configuration.ConfigurationToolUtils.limit;
import static io.onedev.server.ai.tools.configuration.ConfigurationToolUtils.text;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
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

public final class ListAuditFindings implements TaskTool {

	private final long projectId;

	public ListAuditFindings(long projectId) {
		this.projectId = projectId;
	}

	@Override
	public ToolSpecification getSpecification() {
		return ToolSpecification.builder()
				.name("listAuditFindings")
				.description("List configuration audit findings of current project. Optionally filter by baseline name, finding status (OPEN, RESOLVED, ACCEPTED) or severity (LOW, MEDIUM, HIGH, CRITICAL).")
				.parameters(JsonObjectSchema.builder()
						.addStringProperty("baseline").description("Optional baseline name")
						.addStringProperty("status").description("Optional finding status: OPEN, RESOLVED, ACCEPTED")
						.addStringProperty("severity").description("Optional severity: LOW, MEDIUM, HIGH, CRITICAL")
						.addIntegerProperty("limit").description("Maximum number of findings to return (default 50, max 100)")
						.build())
				.build();
	}

	@Override
	public ToolExecutionResult execute(Subject subject, JsonNode arguments) {
		var project = OneDev.getInstance(ProjectService.class).load(projectId);
		if (!SecurityUtils.canReadCode(subject, project))
			throw new UnauthorizedException();

		String baselineName = text(arguments, "baseline");
		String findingStatus = null;
		String severity = null;
		try {
			String findingStatusText = text(arguments, "status");
			if (findingStatusText != null)
				findingStatus = ConfigurationToolUtils.parseFindingStatus(findingStatusText);
			String severityText = text(arguments, "severity");
			if (severityText != null)
				severity = ConfigurationToolUtils.parseSeverity(severityText);
		} catch (IllegalArgumentException e) {
			return new ToolExecutionResult(convertToJson(Map.of("successful", false,
					"failReason", e.getMessage())), false);
		}
		int max = limit(arguments, "limit", 50, 100);

		var auditService = OneDev.getInstance(ConfigurationAuditService.class);
		List<Map<String, Object>> findings = new ArrayList<>();
		for (var audit : auditService.query(project)) {
			if (findings.size() >= max)
				break;
			if (baselineName != null && (audit.getBaseline() == null
					|| !baselineName.equalsIgnoreCase(audit.getBaseline().getName())))
				continue;
			for (var finding : auditService.getFindings(audit)) {
				if (findings.size() >= max)
					break;
				if (findingStatus != null && !findingStatus.equalsIgnoreCase(finding.getFindingStatus()))
					continue;
				if (severity != null && !severity.equalsIgnoreCase(finding.getSeverity().name()))
					continue;
				Map<String, Object> map = new LinkedHashMap<>();
				map.put("findingId", finding.getId());
				map.put("auditId", audit.getId());
				map.put("auditType", audit.getType().name());
				map.put("auditStatus", audit.getStatus().name());
				if (audit.getBaseline() != null)
					map.put("baseline", audit.getBaseline().getName() + " v" + audit.getBaseline().getVersion());
				map.put("severity", finding.getSeverity().name());
				map.put("status", finding.getFindingStatus());
				if (finding.getItem() != null)
					map.put("itemCode", finding.getItem().getCode());
				map.put("expected", finding.getExpectedValue());
				map.put("actual", finding.getActualValue());
				map.put("note", finding.getNote());
				findings.add(map);
			}
		}

		Map<String, Object> data = new LinkedHashMap<>();
		data.put("successful", true);
		data.put("count", findings.size());
		data.put("findings", findings);
		return new ToolExecutionResult(convertToJson(data), false);
	}
}
