package io.onedev.server.rest.resource;

import java.util.List;

import javax.inject.Inject;
import javax.inject.Singleton;
import javax.ws.rs.Consumes;
import javax.ws.rs.GET;
import javax.ws.rs.POST;
import javax.ws.rs.Path;
import javax.ws.rs.PathParam;
import javax.ws.rs.Produces;
import javax.ws.rs.QueryParam;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;

import org.apache.shiro.authz.UnauthorizedException;
import org.jspecify.annotations.Nullable;

import io.onedev.commons.utils.ExplicitException;
import io.onedev.server.model.ConfigurationItem;
import io.onedev.server.model.ConfigurationItemRevision;
import io.onedev.server.model.Project;
import io.onedev.server.model.support.configuration.ConfigurationItemStatus;
import io.onedev.server.model.support.configuration.ConfigurationItemType;
import io.onedev.server.rest.annotation.Api;
import io.onedev.server.security.SecurityUtils;
import io.onedev.server.service.AuditEventService;
import io.onedev.server.service.ConfigurationItemService;
import io.onedev.server.service.ProjectService;

@Api(order=10000)
@Path("/configuration-items")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@Singleton
public class ConfigurationItemResource {

	private final ConfigurationItemService configItemService;
	private final ProjectService projectService;
	private final AuditEventService auditEventService;

	@Inject
	public ConfigurationItemResource(ConfigurationItemService configItemService,
			ProjectService projectService, AuditEventService auditEventService) {
		this.configItemService = configItemService;
		this.projectService = projectService;
		this.auditEventService = auditEventService;
	}

	@Api(order=100)
	@GET
	public List<ConfigurationItem> query(@QueryParam("projectId") Long projectId,
			@QueryParam("type") @Nullable ConfigurationItemType type,
			@QueryParam("status") @Nullable ConfigurationItemStatus status,
			@QueryParam("offset") @Nullable Integer offset,
			@QueryParam("count") @Nullable Integer count) {
		Project project = projectService.load(projectId);
		if (!SecurityUtils.canReadCode(project))
			throw new UnauthorizedException();
		return configItemService.query(project, type, status, offset != null ? offset : 0, count != null ? count : 100);
	}

	@Api(order=150)
	@GET
	@Path("/{id}")
	public ConfigurationItem get(@PathParam("id") Long id) {
		ConfigurationItem item = configItemService.load(id);
		if (!SecurityUtils.canReadCode(item.getProject()))
			throw new UnauthorizedException();
		return item;
	}

	@Api(order=160)
	@GET
	@Path("/{id}/revisions")
	public List<ConfigurationItemRevision> revisions(@PathParam("id") Long id) {
		ConfigurationItem item = configItemService.load(id);
		if (!SecurityUtils.canReadCode(item.getProject()))
			throw new UnauthorizedException();
		return configItemService.getRevisions(item);
	}

	@Api(order=200)
	@POST
	@Path("/sync")
	public Response sync(@QueryParam("projectId") Long projectId, @QueryParam("revision") @Nullable String revision) {
		Project project = projectService.load(projectId);
		if (!SecurityUtils.canWriteCode(project))
			throw new UnauthorizedException();
		configItemService.sync(project, revision);
		return Response.ok().build();
	}

	@Api(order=250)
	@POST
	@Path("/{id}/submit")
	public Response submit(@PathParam("id") Long id, @QueryParam("comment") @Nullable String comment,
			@QueryParam("method") @Nullable String method,
			@QueryParam("source") @Nullable String source,
			@QueryParam("device") @Nullable String device) {
		ConfigurationItem item = configItemService.load(id);
		if (!SecurityUtils.canWriteCode(item.getProject()))
			throw new UnauthorizedException();
		configItemService.submitForReview(item, SecurityUtils.getAuthUser(), comment);
		record(item, "SUBMIT_ITEM", "UNDER_REVIEW", comment, method, source, device);
		return Response.ok().build();
	}

	@Api(order=300)
	@POST
	@Path("/{id}/approve")
	public Response approve(@PathParam("id") Long id, @QueryParam("comment") @Nullable String comment,
			@QueryParam("method") @Nullable String method,
			@QueryParam("source") @Nullable String source,
			@QueryParam("device") @Nullable String device) {
		ConfigurationItem item = configItemService.load(id);
		if (!SecurityUtils.canManageConfiguration(item.getProject()))
			throw new UnauthorizedException();
		configItemService.approve(item, SecurityUtils.getAuthUser(), comment);
		record(item, "APPROVE_ITEM", "APPROVED", comment, method, source, device);
		return Response.ok().build();
	}

	@Api(order=350)
	@POST
	@Path("/{id}/reject")
	public Response reject(@PathParam("id") Long id, @QueryParam("comment") @Nullable String comment,
			@QueryParam("method") @Nullable String method,
			@QueryParam("source") @Nullable String source,
			@QueryParam("device") @Nullable String device) {
		ConfigurationItem item = configItemService.load(id);
		if (!SecurityUtils.canManageConfiguration(item.getProject()))
			throw new UnauthorizedException();
		if (comment == null || comment.trim().isEmpty())
			throw new ExplicitException("El motivo de rechazo es obligatorio");
		configItemService.reject(item, SecurityUtils.getAuthUser(), comment);
		record(item, "REJECT_ITEM", "REJECTED", comment, method, source, device);
		return Response.ok().build();
	}

	@Api(order=400)
	@POST
	@Path("/{id}/deprecate")
	public Response deprecate(@PathParam("id") Long id, @QueryParam("comment") @Nullable String comment,
			@QueryParam("method") @Nullable String method,
			@QueryParam("source") @Nullable String source,
			@QueryParam("device") @Nullable String device) {
		ConfigurationItem item = configItemService.load(id);
		if (!SecurityUtils.canManageConfiguration(item.getProject()))
			throw new UnauthorizedException();
		configItemService.deprecate(item, SecurityUtils.getAuthUser(), comment);
		record(item, "DEPRECATE_ITEM", "DEPRECATED", comment, method, source, device);
		return Response.ok().build();
	}

	private void record(ConfigurationItem item, String action, String result, @Nullable String comment,
			@Nullable String method, @Nullable String source, @Nullable String device) {
		auditEventService.recordDecision(item.getProject(), SecurityUtils.getAuthUser(),
				"ConfigurationItem", item.getId(), item.getCode(), action, result,
				comment, method, source, device);
	}
}
