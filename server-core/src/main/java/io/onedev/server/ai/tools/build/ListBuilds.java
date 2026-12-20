package io.onedev.server.ai.tools.build;

import static io.onedev.server.ai.ToolUtils.convertToJson;

import java.util.ArrayList;
import java.util.Arrays;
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
import io.onedev.server.model.Build;
import io.onedev.server.security.SecurityUtils;
import io.onedev.server.service.BuildService;
import io.onedev.server.service.ProjectService;

public final class ListBuilds implements TaskTool {

	private final long projectId;

	public ListBuilds(long projectId) {
		this.projectId = projectId;
	}

	@Override
	public ToolSpecification getSpecification() {
		return ToolSpecification.builder()
				.name("listBuilds")
				.description("List recent builds of current project ordered from newest to oldest. Optionally filter by status (WAITING, PENDING, RUNNING, FAILED, CANCELLED, TIMED_OUT, SUCCESSFUL).")
				.parameters(JsonObjectSchema.builder()
						.addStringProperty("status").description("Optional build status")
						.addIntegerProperty("limit").description("Maximum number of builds to return (default 10, max 20)")
						.build())
				.build();
	}

	@Override
	public ToolExecutionResult execute(Subject subject, JsonNode arguments) {
		var project = OneDev.getInstance(ProjectService.class).load(projectId);
		if (!SecurityUtils.canReadCode(subject, project))
			throw new UnauthorizedException();

		Build.Status status = null;
		if (arguments != null && arguments.has("status") && !arguments.get("status").isNull()) {
			String raw = arguments.get("status").asText().trim();
			String normalized = raw.toUpperCase(Locale.ROOT).replace(' ', '_');
			try {
				status = Build.Status.valueOf(normalized);
			} catch (IllegalArgumentException e) {
				return new ToolExecutionResult(convertToJson(Map.of("successful", false,
						"failReason", "Invalid build status '" + raw + "'. Allowed values: " + Arrays.toString(Build.Status.values()))), false);
			}
		}
		int limit = 10;
		if (arguments != null && arguments.has("limit") && arguments.get("limit").isNumber()) {
			int value = arguments.get("limit").asInt();
			if (value > 0)
				limit = Math.min(value, 20);
		}

		var builds = OneDev.getInstance(BuildService.class).query(subject, project, "", Math.max(limit * 3, 30));
		List<Map<String, Object>> result = new ArrayList<>();
		for (Build build : builds) {
			if (result.size() >= limit)
				break;
			if (status != null && build.getStatus() != status)
				continue;
			Map<String, Object> map = new LinkedHashMap<>();
			map.put("id", build.getId());
			map.put("number", build.getNumber());
			map.put("job", build.getJobName());
			map.put("status", build.getStatus() != null ? build.getStatus().name() : null);
			map.put("commit", build.getCommitHash() != null && build.getCommitHash().length() > 10
					? build.getCommitHash().substring(0, 10) : build.getCommitHash());
			map.put("branch", build.getRefName());
			map.put("version", build.getVersion());
			map.put("submitDate", String.valueOf(build.getSubmitDate()));
			map.put("finishDate", String.valueOf(build.getFinishDate()));
			result.add(map);
		}

		Map<String, Object> data = new LinkedHashMap<>();
		data.put("successful", true);
		data.put("count", result.size());
		data.put("builds", result);
		return new ToolExecutionResult(convertToJson(data), false);
	}
}
