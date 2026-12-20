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
import io.onedev.server.service.ProjectService;
import io.onedev.server.traceability.ConfigItemType;
import io.onedev.server.traceability.matrix.TraceabilityMatrix;
import io.onedev.server.traceability.matrix.TraceabilityMatrixService;
import io.onedev.server.traceability.matrix.TraceabilityRow;

public final class GetTraceabilityOverview implements TaskTool {

	private final long projectId;

	public GetTraceabilityOverview(long projectId) {
		this.projectId = projectId;
	}

	@Override
	public ToolSpecification getSpecification() {
		return ToolSpecification.builder()
				.name("getTraceabilityOverview")
				.description("Get the traceability matrix overview of current project: requirements with linked tasks, source files, tests, ADRs, data models and architecture docs; plus coverage, drift and orphan counts.")
				.parameters(JsonObjectSchema.builder()
						.addStringProperty("requirement").description("Optional requirement identifier (e.g. RF-001) or path to filter")
						.addIntegerProperty("limit").description("Maximum number of requirement rows to return (default 100, max 200)")
						.build())
				.build();
	}

	@Override
	public ToolExecutionResult execute(Subject subject, JsonNode arguments) {
		var project = OneDev.getInstance(ProjectService.class).load(projectId);
		if (!SecurityUtils.canReadCode(subject, project))
			throw new UnauthorizedException();

		String requirementFilter = text(arguments, "requirement");
		int max = limit(arguments, "limit", 100, 200);
		TraceabilityMatrix matrix = OneDev.getInstance(TraceabilityMatrixService.class).buildMatrix(project, null);

		List<Map<String, Object>> requirements = new ArrayList<>();
		List<Map<String, Object>> orphans = new ArrayList<>();
		for (TraceabilityRow row : matrix.getRows()) {
			if (row.getPrimaryItem().getType() == ConfigItemType.REQUIREMENT) {
				if (requirements.size() >= max)
					continue;
				if (requirementFilter != null) {
					String filter = requirementFilter.toLowerCase(Locale.ROOT);
					if (!row.getPrimaryItem().getIdentifier().toLowerCase(Locale.ROOT).contains(filter)
							&& !row.getPrimaryItem().getPath().toLowerCase(Locale.ROOT).contains(filter))
						continue;
				}
				Map<String, Object> map = new LinkedHashMap<>();
				map.put("id", row.getPrimaryItem().getIdentifier());
				map.put("title", row.getPrimaryItem().getTitle());
				map.put("path", row.getPrimaryItem().getPath());
				map.put("status", row.getStatus().name());
				map.put("tasks", row.getTasks().stream().map(it -> it.getIdentifier()).toList());
				map.put("sourceFiles", row.getSourceFiles().stream().map(it -> it.getPath()).toList());
				map.put("tests", row.getTestSpecs().stream().map(it -> it.getPath()).toList());
				map.put("adrs", row.getAdrs().stream().map(it -> it.getIdentifier()).toList());
				map.put("dataModels", row.getDataModels().stream().map(it -> it.getPath()).toList());
				map.put("architectureDocs", row.getArchitectureDocs().stream().map(it -> it.getPath()).toList());
				map.put("infrastructure", row.getInfrastructure().stream().map(it -> it.getPath()).toList());
				map.put("hasTests", row.hasTests());
				map.put("notes", row.getNotes());
				requirements.add(map);
			} else if (orphans.size() < 100) {
				Map<String, Object> orphan = new LinkedHashMap<>();
				orphan.put("path", row.getPrimaryItem().getPath());
				orphan.put("type", row.getPrimaryItem().getType().name());
				orphan.put("notes", row.getNotes());
				orphans.add(orphan);
			}
		}

		Map<String, Object> data = new LinkedHashMap<>();
		data.put("successful", true);
		data.put("summary", Map.of(
				"totalRequirements", matrix.getTotalRequirements(),
				"synchronized", matrix.getSynchronizedCount(),
				"partial", matrix.getPartialCount(),
				"drift", matrix.getDriftCount(),
				"orphanCount", matrix.getOrphanCount(),
				"coveragePercentage", matrix.getCoveragePercentage(),
				"totalLinks", matrix.getTotalLinks()));
		data.put("requirements", requirements);
		data.put("orphans", orphans);
		return new ToolExecutionResult(convertToJson(data), false);
	}
}
