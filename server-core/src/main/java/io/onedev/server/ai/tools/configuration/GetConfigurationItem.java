package io.onedev.server.ai.tools.configuration;

import static io.onedev.server.ai.ToolUtils.convertToJson;
import static io.onedev.server.ai.tools.configuration.ConfigurationToolUtils.ensureSameProject;
import static io.onedev.server.ai.tools.configuration.ConfigurationToolUtils.itemSummary;
import static io.onedev.server.ai.tools.configuration.ConfigurationToolUtils.longValue;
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
import io.onedev.server.model.ConfigurationItem;
import io.onedev.server.security.SecurityUtils;
import io.onedev.server.service.ConfigurationItemService;
import io.onedev.server.service.ProjectService;

public final class GetConfigurationItem implements TaskTool {

	private final long projectId;

	public GetConfigurationItem(long projectId) {
		this.projectId = projectId;
	}

	@Override
	public ToolSpecification getSpecification() {
		return ToolSpecification.builder()
				.name("getConfigurationItem")
				.description("Get detail and latest revisions of a configuration item in current project. Provide either code (e.g. CI-SRC-0001) or id.")
				.parameters(JsonObjectSchema.builder()
						.addStringProperty("code").description("Configuration item code, e.g. CI-SRC-0001")
						.addIntegerProperty("id").description("Configuration item id")
						.build())
				.build();
	}

	@Override
	public ToolExecutionResult execute(Subject subject, JsonNode arguments) {
		var project = OneDev.getInstance(ProjectService.class).load(projectId);
		if (!SecurityUtils.canReadCode(subject, project))
			throw new UnauthorizedException();

		var service = OneDev.getInstance(ConfigurationItemService.class);
		ConfigurationItem item = null;
		String code = text(arguments, "code");
		Long id = longValue(arguments, "id");
		if (code != null) {
			item = service.find(project, code);
		} else if (id != null) {
			item = service.get(id);
			if (item == null || item.getProject() == null || !item.getProject().getId().equals(project.getId()))
				item = null;
		} else {
			return new ToolExecutionResult(convertToJson(Map.of("successful", false,
					"failReason", "Argument 'code' or 'id' is required")), false);
		}
		if (item == null) {
			return new ToolExecutionResult(convertToJson(Map.of("successful", false,
					"failReason", "Configuration item not found in current project")), false);
		}
		ensureSameProject(item, project);

		Map<String, Object> itemData = itemSummary(item);
		itemData.put("createdDate", String.valueOf(item.getCreateDate()));
		itemData.put("lastModifiedDate", String.valueOf(item.getLastModifiedDate()));
		itemData.put("approvedAt", String.valueOf(item.getApprovedAt()));
		if (item.getApprovedBy() != null)
			itemData.put("approvedBy", item.getApprovedBy().getDisplayName());

		List<Map<String, Object>> revisions = new ArrayList<>();
		for (var rev : service.getRevisions(item)) {
			if (revisions.size() >= 20)
				break;
			Map<String, Object> r = new LinkedHashMap<>();
			r.put("status", rev.getStatus().name());
			r.put("version", rev.getVersion());
			r.put("date", String.valueOf(rev.getChangeDate()));
			if (rev.getChangedBy() != null)
				r.put("changedBy", rev.getChangedBy().getDisplayName());
			r.put("comment", rev.getComment());
			revisions.add(r);
		}

		Map<String, Object> data = new LinkedHashMap<>();
		data.put("successful", true);
		data.put("item", itemData);
		data.put("revisions", revisions);
		return new ToolExecutionResult(convertToJson(data), false);
	}
}
