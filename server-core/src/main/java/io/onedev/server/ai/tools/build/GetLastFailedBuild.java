package io.onedev.server.ai.tools.build;

import static io.onedev.server.ai.ToolUtils.convertToJson;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.apache.shiro.authz.UnauthorizedException;
import org.apache.shiro.subject.Subject;

import com.fasterxml.jackson.databind.JsonNode;

import dev.langchain4j.agent.tool.ToolSpecification;
import io.onedev.server.OneDev;
import io.onedev.server.ai.TaskTool;
import io.onedev.server.ai.ToolExecutionResult;
import io.onedev.server.logging.LogService;
import io.onedev.server.model.Build;
import io.onedev.server.security.SecurityUtils;
import io.onedev.server.service.BuildService;
import io.onedev.server.service.ProjectService;

public final class GetLastFailedBuild implements TaskTool {

	private static final Pattern ERROR_LINE_PATTERN = Pattern.compile(
			"(?i)(error|failed|failure|not found|command exited|exception|fatal|denied|timeout|timed out|no such file)");

	private final long projectId;

	public GetLastFailedBuild(long projectId) {
		this.projectId = projectId;
	}

	@Override
	public ToolSpecification getSpecification() {
		return ToolSpecification.builder()
				.name("getLastFailedBuild")
				.description("Get the most recent FAILED build of current project, including its failure/error lines from the build log. Use this when asked about the last failed build and its cause.")
				.build();
	}

	@Override
	public ToolExecutionResult execute(Subject subject, JsonNode arguments) {
		var project = OneDev.getInstance(ProjectService.class).load(projectId);
		if (!SecurityUtils.canReadCode(subject, project))
			throw new UnauthorizedException();

		var buildService = OneDev.getInstance(BuildService.class);
		var builds = buildService.query(subject, project, "", 50);
		Build failed = null;
		for (Build build : builds) {
			if (build.getStatus() == Build.Status.FAILED) {
				failed = build;
				break;
			}
		}
		if (failed == null) {
			return new ToolExecutionResult(convertToJson(Map.of("successful", false,
					"failReason", "No failed build found in current project")), false);
		}

		Map<String, Object> data = new LinkedHashMap<>();
		data.put("successful", true);
		data.put("id", failed.getId());
		data.put("number", failed.getNumber());
		data.put("job", failed.getJobName());
		data.put("status", failed.getStatus().name());
		data.put("commit", failed.getCommitHash());
		data.put("branch", failed.getRefName());
		data.put("submitDate", String.valueOf(failed.getSubmitDate()));
		data.put("finishDate", String.valueOf(failed.getFinishDate()));
		data.put("errorLines", extractErrorLines(failed));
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