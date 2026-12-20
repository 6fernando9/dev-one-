package io.onedev.server.ai.tools.configuration;

import static io.onedev.server.ai.ToolUtils.convertToJson;
import static io.onedev.server.ai.tools.configuration.ConfigurationToolUtils.limit;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.shiro.authz.UnauthorizedException;
import org.apache.shiro.subject.Subject;

import com.fasterxml.jackson.databind.JsonNode;
import com.google.gson.Gson;

import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import io.onedev.server.OneDev;
import io.onedev.server.ai.TaskTool;
import io.onedev.server.ai.ToolExecutionResult;
import io.onedev.server.security.SecurityUtils;
import io.onedev.server.service.ImpactAnalysisRecordService;
import io.onedev.server.service.ProjectService;

public final class ListImpactRecords implements TaskTool {

	private final long projectId;

	public ListImpactRecords(long projectId) {
		this.projectId = projectId;
	}

	@Override
	public ToolSpecification getSpecification() {
		return ToolSpecification.builder()
				.name("listImpactRecords")
				.description("List recent commit impact analysis records of current project (default last 5), including status, aiUsed boolean and impacted configuration items. Use aiUsed=true to return only records where AI was used.")
				.parameters(JsonObjectSchema.builder()
						.addIntegerProperty("limit").description("Maximum number of records to return (default 5, max 10)")
						.addBooleanProperty("aiUsed").description("Optional filter: true to return only records where AI was used, false for records without AI")
						.build())
				.build();
	}

	@Override
	public ToolExecutionResult execute(Subject subject, JsonNode arguments) {
		var project = OneDev.getInstance(ProjectService.class).load(projectId);
		if (!SecurityUtils.canReadCode(subject, project))
			throw new UnauthorizedException();

		int max = limit(arguments, "limit", 5, 10);
		Boolean aiUsedFilter = null;
		if (arguments != null && arguments.has("aiUsed") && arguments.get("aiUsed").isBoolean())
			aiUsedFilter = arguments.get("aiUsed").asBoolean();
		var records = OneDev.getInstance(ImpactAnalysisRecordService.class).query(project, 0, aiUsedFilter != null ? 50 : max);
		List<Map<String, Object>> result = new ArrayList<>();
		for (var record : records) {
			if (result.size() >= max)
				break;
			if (aiUsedFilter != null && record.isAiUsed() != aiUsedFilter)
				continue;
			Map<String, Object> map = new LinkedHashMap<>();
			map.put("id", record.getId());
			map.put("commitHash", record.getCommitHash());
			map.put("category", record.getCategory());
			String summary = record.getSummary();
			if (summary != null && summary.length() > 200)
				summary = summary.substring(0, 200) + "...";
			map.put("summary", summary);
			map.put("status", record.getStatus());
			map.put("aiUsed", record.isAiUsed());
			String error = record.getErrorMessage();
			if (error != null && error.length() > 200)
				error = error.substring(0, 200) + "...";
			map.put("errorMessage", error);
			map.put("date", String.valueOf(record.getCreateDate()));
			try {
				if (record.getImpactedItemsJson() != null) {
					List<?> parsed = new Gson().fromJson(record.getImpactedItemsJson(), List.class);
					List<Map<String, Object>> compact = new ArrayList<>();
					for (Object obj : parsed) {
						if (compact.size() >= 5 || !(obj instanceof Map<?, ?> m))
							break;
						Map<String, Object> item = new LinkedHashMap<>();
						item.put("type", m.get("targetType"));
						item.put("path", m.get("suggestedPath"));
						compact.add(item);
					}
					map.put("impactedItems", compact);
				}
			} catch (Exception ignored) {
				map.put("impactedItems", List.of());
			}
			result.add(map);
		}

		Map<String, Object> data = new LinkedHashMap<>();
		data.put("successful", true);
		data.put("count", result.size());
		data.put("records", result);
		return new ToolExecutionResult(convertToJson(data), false);
	}
}
