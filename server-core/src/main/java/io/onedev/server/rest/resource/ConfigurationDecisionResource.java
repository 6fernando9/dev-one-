package io.onedev.server.rest.resource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.inject.Inject;
import javax.inject.Singleton;
import javax.ws.rs.Consumes;
import javax.ws.rs.GET;
import javax.ws.rs.Path;
import javax.ws.rs.Produces;
import javax.ws.rs.QueryParam;
import javax.ws.rs.core.MediaType;

import org.apache.shiro.authz.UnauthorizedException;
import org.jspecify.annotations.Nullable;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.onedev.server.model.AuditEvent;
import io.onedev.server.model.Project;
import io.onedev.server.rest.annotation.Api;
import io.onedev.server.rest.resource.support.ConfigurationDecisionView;
import io.onedev.server.security.SecurityUtils;
import io.onedev.server.service.AuditEventService;
import io.onedev.server.service.ProjectService;

@Api(order=10300)
@Path("/configuration-decisions")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@Singleton
public class ConfigurationDecisionResource {

	private final AuditEventService auditEventService;
	private final ProjectService projectService;
	private final ObjectMapper objectMapper;

	@Inject
	public ConfigurationDecisionResource(AuditEventService auditEventService,
			ProjectService projectService, ObjectMapper objectMapper) {
		this.auditEventService = auditEventService;
		this.projectService = projectService;
		this.objectMapper = objectMapper;
	}

	@Api(order=100, description="Query configuration decisions for a project or a specific object")
	@GET
	public List<ConfigurationDecisionView> query(
			@QueryParam("projectId") @Nullable Long projectId,
			@QueryParam("refType") @Nullable String refType,
			@QueryParam("refId") @Nullable Long refId,
			@QueryParam("offset") @Nullable Integer offset,
			@QueryParam("count") @Nullable Integer count) {
		Project project = null;
		if (projectId != null) {
			project = projectService.load(projectId);
			if (!SecurityUtils.canReadCode(project))
				throw new UnauthorizedException();
		} else if (!SecurityUtils.isAdministrator()) {
			throw new UnauthorizedException();
		}
		int first = offset != null ? Math.max(0, offset) : 0;
		int max = count != null ? Math.max(1, Math.min(count, 500)) : 200;
		List<ConfigurationDecisionView> views = new ArrayList<>();
		for (AuditEvent event: auditEventService.queryDecisions(project, refType, refId, first, max))
			views.add(toView(event));
		return views;
	}

	private ConfigurationDecisionView toView(AuditEvent event) {
		ConfigurationDecisionView view = new ConfigurationDecisionView();
		view.setId(event.getId());
		if (event.getProject() != null)
			view.setProjectId(event.getProject().getId());
		view.setRefType(event.getRefType());
		view.setRefId(event.getRefId());
		view.setDate(event.getDate());
		if (event.getActor() != null)
			view.setActor(event.getActor().getName());
		view.setActorName(event.getActorName());
		try {
			if (event.getDetails() != null) {
				Map<?, ?> details = objectMapper.readValue(event.getDetails(), Map.class);
				view.setObjectRef(asString(details.get("objectRef")));
				view.setAction(asString(details.get("action")));
				view.setResult(asString(details.get("result")));
				view.setComment(asString(details.get("comment")));
				view.setMethod(asString(details.get("method")));
				view.setSource(asString(details.get("source")));
				view.setDevice(asString(details.get("device")));
			}
		} catch (Exception e) {
			// Registro legado o detalle no JSON: se devuelve solo la información base.
		}
		if (view.getAction() == null)
			view.setAction("CONFIGURATION_DECISION");
		return view;
	}

	@Nullable
	private String asString(@Nullable Object value) {
		return value == null ? null : value.toString();
	}
}
