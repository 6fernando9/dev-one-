package io.onedev.server.ai.tools.configuration;

import static io.onedev.server.ai.ToolUtils.convertToJson;
import static io.onedev.server.ai.tools.configuration.ConfigurationToolUtils.itemSummary;
import static io.onedev.server.ai.tools.configuration.ConfigurationToolUtils.limit;
import static io.onedev.server.ai.tools.configuration.ConfigurationToolUtils.text;

import java.util.ArrayList;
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
import io.onedev.server.model.support.configuration.ConfigurationItemStatus;
import io.onedev.server.model.support.configuration.ConfigurationItemType;
import io.onedev.server.security.SecurityUtils;
import io.onedev.server.service.ConfigurationItemService;
import io.onedev.server.service.ProjectService;

public final class ListConfigurationItems implements TaskTool {

	private final long projectId;

	public ListConfigurationItems(long projectId) {
		this.projectId = projectId;
	}

	@Override
	public ToolSpecification getSpecification() {
		return ToolSpecification.builder()
				.name("listConfigurationItems")
				.description("List configuration items (CIs) of current project, optionally filtered by type and/or status. Returns code, type, title, reference, status and approved version.")
				.parameters(JsonObjectSchema.builder()
						.addStringProperty("type").description("Optional CI type: REQUIREMENT, SOURCE_CODE, TEST_SPEC, INFRASTRUCTURE_IAC, ADR, DATA_MODEL_ERD, ARCHITECTURE_WIKI, PROJECT_TASK, PULL_REQUEST, BUILD, PACKAGE")
						.addStringProperty("status").description("Optional CI status: DRAFT, UNDER_REVIEW, APPROVED, BASELINED, CHANGED, REJECTED, DEPRECATED")
						.addIntegerProperty("limit").description("Maximum number of items to return (max 100, default 50)")
						.build())
				.build();
	}

	private static boolean isAny(String value) {
		String normalized = value.trim().toLowerCase(java.util.Locale.ROOT);
		return normalized.equals("all") || normalized.equals("todos") || normalized.equals("todas") || normalized.equals("cualquiera");
	}

	@Override
	public ToolExecutionResult execute(Subject subject, JsonNode arguments) {
		var project = OneDev.getInstance(ProjectService.class).load(projectId);
		if (!SecurityUtils.canReadCode(subject, project))
			throw new UnauthorizedException();

		ConfigurationItemType type = null;
		ConfigurationItemStatus status = null;
		try {
			String typeText = text(arguments, "type");
			if (typeText != null && !isAny(typeText))
				type = ConfigurationToolUtils.parseType(typeText);
			String statusText = text(arguments, "status");
			if (statusText != null && !isAny(statusText))
				status = ConfigurationToolUtils.parseStatus(statusText);
		} catch (IllegalArgumentException e) {
			return new ToolExecutionResult(convertToJson(Map.of("successful", false,
					"failReason", e.getMessage())), false);
		}

		int max = limit(arguments, "limit", 50, 100);
		var items = OneDev.getInstance(ConfigurationItemService.class).query(project, type, status, 0, max);
		List<Map<String, Object>> result = new ArrayList<>();
		for (var item : items)
			result.add(itemSummary(item));

		Map<String, Object> data = new java.util.LinkedHashMap<>();
		data.put("successful", true);
		data.put("project", project.getPath());
		data.put("count", result.size());
		data.put("items", result);
		return new ToolExecutionResult(convertToJson(data), false);
	}
}
