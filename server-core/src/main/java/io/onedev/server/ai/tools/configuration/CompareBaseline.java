package io.onedev.server.ai.tools.configuration;

import static io.onedev.server.ai.ToolUtils.convertToJson;
import static io.onedev.server.ai.tools.configuration.ConfigurationToolUtils.longValue;
import static io.onedev.server.ai.tools.configuration.ConfigurationToolUtils.text;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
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
import io.onedev.server.model.Baseline;
import io.onedev.server.security.SecurityUtils;
import io.onedev.server.service.BaselineService;
import io.onedev.server.service.ProjectService;

public final class CompareBaseline implements TaskTool {

	private final long projectId;

	public CompareBaseline(long projectId) {
		this.projectId = projectId;
	}

	@Override
	public ToolSpecification getSpecification() {
		return ToolSpecification.builder()
				.name("compareBaseline")
				.description("Compare a baseline of current project against the current configuration inventory. Returns differences such as ADDED, CHANGED, REMOVED, MISSING or UNAPPROVED. Provide baseline name (e.g. BL-5) and optional version (e.g. 1.1), or baseline id.")
				.parameters(JsonObjectSchema.builder()
						.addStringProperty("name").description("Baseline name, e.g. BL-5")
						.addStringProperty("version").description("Optional baseline version to disambiguate by name, e.g. 1.1")
						.addIntegerProperty("id").description("Optional baseline id")
						.build())
				.build();
	}

	@Override
	public ToolExecutionResult execute(Subject subject, JsonNode arguments) {
		var project = OneDev.getInstance(ProjectService.class).load(projectId);
		if (!SecurityUtils.canReadCode(subject, project))
			throw new UnauthorizedException();

		var service = OneDev.getInstance(BaselineService.class);
		List<Baseline> candidates = service.query(project);
		Baseline baseline = null;

		Long id = longValue(arguments, "id");
		if (id == null)
			id = longValue(arguments, "baselineId");
		if (id != null) {
			Baseline candidate = service.get(id);
			if (candidate != null && candidate.getProject() != null
					&& candidate.getProject().getId().equals(project.getId()))
				baseline = candidate;
		}

		String joinedText = collectText(arguments).trim();
		if (baseline == null && !joinedText.isEmpty() && candidates != null) {
			String lower = joinedText.toLowerCase(Locale.ROOT);
			String requestedVersion = text(arguments, "version");
			if (requestedVersion == null)
				requestedVersion = text(arguments, "baselineVersion");
			if (requestedVersion != null && requestedVersion.toLowerCase(Locale.ROOT).startsWith("v"))
				requestedVersion = requestedVersion.substring(1);

			int bestScore = -1;
			Baseline best = null;
			for (Baseline candidate : candidates) {
				String nameLower = candidate.getName().toLowerCase(Locale.ROOT);
				Pattern namePattern = Pattern.compile("(?<![a-z0-9])" + Pattern.quote(nameLower) + "(?![a-z0-9])");
				if (!namePattern.matcher(lower).find())
					continue;

				int score = 1;
				String version = candidate.getVersion() != null ? candidate.getVersion().toLowerCase(Locale.ROOT) : "";
				String versionWithoutV = version.startsWith("v") ? version.substring(1) : version;
				if (requestedVersion != null) {
					if (requestedVersion.equalsIgnoreCase(candidate.getVersion())
							|| ("v" + requestedVersion).equalsIgnoreCase(candidate.getVersion()))
						score += 4;
				} else if (!versionWithoutV.isEmpty() && lower.contains(versionWithoutV)) {
					score += 2;
				}
				if (candidate.getStatus() != null && candidate.getStatus().name().equals("APPROVED"))
					score += 1;
				if (score > bestScore) {
					bestScore = score;
					best = candidate;
				}
			}
			baseline = best;
		}

		if (joinedText.isEmpty() && id == null) {
			return new ToolExecutionResult(convertToJson(Map.of("successful", false,
					"failReason", "Argument 'name' or 'id' is required")), false);
		}
		if (baseline == null) {
			StringBuilder available = new StringBuilder();
			if (candidates != null) {
				for (Baseline candidate : candidates) {
					if (available.length() > 0)
						available.append(", ");
					available.append(candidate.getName()).append(" v").append(candidate.getVersion())
							.append(" [").append(candidate.getStatus()).append("]");
				}
			}
			return new ToolExecutionResult(convertToJson(Map.of("successful", false,
					"failReason", "Baseline not found in current project. Available baselines: " + available)), false);
		}

		Map<String, Object> baselineData = new LinkedHashMap<>();
		baselineData.put("id", baseline.getId());
		baselineData.put("name", baseline.getName());
		baselineData.put("version", baseline.getVersion());
		baselineData.put("status", baseline.getStatus().name());
		baselineData.put("revision", baseline.getBasedOnRevision());

		Map<String, Object> data = new LinkedHashMap<>();
		data.put("successful", true);
		data.put("baseline", baselineData);
		data.put("differences", service.compare(baseline));
		return new ToolExecutionResult(convertToJson(data), false);
	}

	private String collectText(JsonNode arguments) {
		List<String> values = new ArrayList<>();
		collectText(arguments, values);
		return String.join(" ", values);
	}

	private void collectText(JsonNode node, List<String> values) {
		if (node == null || node.isNull())
			return;
		if (node.isObject()) {
			node.fields().forEachRemaining(entry -> collectText(entry.getValue(), values));
		} else if (node.isArray()) {
			for (JsonNode child : node)
				collectText(child, values);
		} else if (node.isValueNode()) {
			String text = node.asText().trim();
			if (!text.isEmpty())
				values.add(text);
		}
	}
}
