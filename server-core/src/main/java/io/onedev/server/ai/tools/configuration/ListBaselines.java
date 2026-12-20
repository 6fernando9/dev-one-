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
import io.onedev.server.model.support.configuration.BaselineStatus;
import io.onedev.server.security.SecurityUtils;
import io.onedev.server.service.BaselineService;
import io.onedev.server.service.ProjectService;

public final class ListBaselines implements TaskTool {

	private final long projectId;

	public ListBaselines(long projectId) {
		this.projectId = projectId;
	}

	@Override
	public ToolSpecification getSpecification() {
		return ToolSpecification.builder()
				.name("listBaselines")
				.description("List configuration baselines of current project, optionally filtered by status (DRAFT, PENDING_APPROVAL, APPROVED, SUPERSEDED).")
				.parameters(JsonObjectSchema.builder()
						.addStringProperty("status").description("Optional baseline status")
						.addIntegerProperty("limit").description("Maximum number of baselines to return (default 50)")
						.build())
				.build();
	}

	@Override
	public ToolExecutionResult execute(Subject subject, JsonNode arguments) {
		var project = OneDev.getInstance(ProjectService.class).load(projectId);
		if (!SecurityUtils.canReadCode(subject, project))
			throw new UnauthorizedException();

		BaselineStatus status = null;
		try {
			String statusText = text(arguments, "status");
			if (statusText != null)
				status = BaselineStatus.valueOf(ConfigurationToolUtils.parseBaselineStatus(statusText));
		} catch (IllegalArgumentException e) {
			return new ToolExecutionResult(convertToJson(Map.of("successful", false,
					"failReason", e.getMessage())), false);
		}

		var service = OneDev.getInstance(BaselineService.class);
		int max = limit(arguments, "limit", 50, 100);
		List<Map<String, Object>> result = new ArrayList<>();
		for (var baseline : service.query(project)) {
			if (result.size() >= max)
				break;
			if (status != null && baseline.getStatus() != status)
				continue;
			Map<String, Object> b = new LinkedHashMap<>();
			b.put("id", baseline.getId());
			b.put("name", baseline.getName());
			b.put("version", baseline.getVersion());
			b.put("status", baseline.getStatus().name());
			b.put("revision", baseline.getBasedOnRevision());
			b.put("entries", service.getEntries(baseline).size());
			b.put("createdDate", String.valueOf(baseline.getCreateDate()));
			b.put("approvedAt", String.valueOf(baseline.getApprovedAt()));
			result.add(b);
		}

		Map<String, Object> data = new LinkedHashMap<>();
		data.put("successful", true);
		data.put("count", result.size());
		data.put("baselines", result);
		return new ToolExecutionResult(convertToJson(data), false);
	}
}
