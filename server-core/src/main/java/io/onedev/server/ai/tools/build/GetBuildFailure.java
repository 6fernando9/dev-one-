package io.onedev.server.ai.tools.build;

import static io.onedev.server.ai.ToolUtils.convertToJson;

import java.io.File;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.apache.shiro.authz.UnauthorizedException;
import org.apache.shiro.subject.Subject;

import com.fasterxml.jackson.databind.JsonNode;

import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import io.onedev.server.OneDev;
import io.onedev.server.ai.TaskTool;
import io.onedev.server.ai.ToolExecutionResult;
import io.onedev.server.logging.LogService;
import io.onedev.server.model.Build;
import io.onedev.server.security.SecurityUtils;
import io.onedev.server.service.BuildService;
import io.onedev.server.service.ProjectService;

public final class GetBuildFailure implements TaskTool {

	private static final int MAX_LOG_TAIL_CHARS = 2000;

	private static final Pattern ERROR_LINE_PATTERN = Pattern.compile(
			"(?i)(error|failed|failure|not found|command exited|exception|fatal|denied|timeout|timed out|no such file)");

	private final long projectId;

	public GetBuildFailure(long projectId) {
		this.projectId = projectId;
	}

	@Override
	public ToolSpecification getSpecification() {
		return ToolSpecification.builder()
				.name("getBuildFailure")
				.description("Get detail of a build (by build number or id) including the tail of its build log to diagnose failures.")
				.parameters(JsonObjectSchema.builder()
						.addIntegerProperty("number").description("Build number in project, e.g. 1 for build archivos-sh#1")
						.addIntegerProperty("id").description("Build id")
						.build())
				.build();
	}

	@Override
	public ToolExecutionResult execute(Subject subject, JsonNode arguments) {
		var project = OneDev.getInstance(ProjectService.class).load(projectId);
		if (!SecurityUtils.canReadCode(subject, project))
			throw new UnauthorizedException();

		Long id = null;
		Long number = null;
		if (arguments != null && arguments.has("id") && arguments.get("id").isNumber())
			id = arguments.get("id").asLong();
		if (arguments != null && arguments.has("number") && arguments.get("number").isNumber())
			number = arguments.get("number").asLong();
		if (id == null && number == null) {
			return new ToolExecutionResult(convertToJson(Map.of("successful", false,
					"failReason", "Argument 'number' or 'id' is required")), false);
		}

		var buildService = OneDev.getInstance(BuildService.class);
		Build build = null;
		if (id != null) {
			build = buildService.get(id);
			if (build != null && (build.getProject() == null || !build.getProject().getId().equals(project.getId())))
				build = null;
		} else {
			build = buildService.find(project, number);
		}
		if (build == null) {
			return new ToolExecutionResult(convertToJson(Map.of("successful", false,
					"failReason", "Build not found in current project")), false);
		}

		Map<String, Object> data = new LinkedHashMap<>();
		data.put("successful", true);
		data.put("id", build.getId());
		data.put("number", build.getNumber());
		data.put("job", build.getJobName());
		data.put("status", build.getStatus() != null ? build.getStatus().name() : null);
		data.put("commit", build.getCommitHash());
		data.put("branch", build.getRefName());
		data.put("version", build.getVersion());
		data.put("submitDate", String.valueOf(build.getSubmitDate()));
		data.put("finishDate", String.valueOf(build.getFinishDate()));
		data.put("errorLines", extractErrorLines(build));
		data.put("logTail", readLogTail(build));
		return new ToolExecutionResult(convertToJson(data), false);
	}

	private List<String> extractErrorLines(Build build) {
		List<String> result = new ArrayList<>();
		for (String line : readLogLines(build)) {
			String trimmed = line.trim();
			if (!trimmed.isEmpty() && ERROR_LINE_PATTERN.matcher(trimmed).find() && result.size() < 30)
				result.add(trimmed);
		}
		if (result.isEmpty()) {
			List<String> lines = readLogLines(build);
			for (int i = Math.max(0, lines.size() - 20); i < lines.size(); i++) {
				if (!lines.get(i).trim().isEmpty())
					result.add(lines.get(i).trim());
			}
		}
		return result;
	}

	private String readLogTail(Build build) {
		List<String> lines = readLogLines(build);
		int start = Math.max(0, lines.size() - 40);
		StringBuilder sb = new StringBuilder();
		for (int i = start; i < lines.size(); i++) {
			if (sb.length() > 0)
				sb.append('\n');
			sb.append(lines.get(i));
		}
		if (sb.length() > MAX_LOG_TAIL_CHARS * 2)
			return sb.substring(sb.length() - MAX_LOG_TAIL_CHARS * 2);
		return sb.toString();
	}

	private List<String> readLogLines(Build build) {
		List<String> result = new ArrayList<>();
		try {
			var snippet = OneDev.getInstance(LogService.class)
					.readLogSnippetReversely(build.getLoggingSupport(), 500);
			for (var entry : snippet.entries) {
				String text = entry.getMessageText();
				if (text != null) {
					for (String line : text.split("\\r?\\n"))
						result.add(line);
				}
			}
		} catch (Exception e) {
			result.add("No se pudo leer el log: " + e.getMessage());
		}
		return result;
	}
}
