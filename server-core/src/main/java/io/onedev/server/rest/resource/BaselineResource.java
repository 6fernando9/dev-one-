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

import io.onedev.server.model.Baseline;
import io.onedev.server.model.Project;
import io.onedev.server.rest.annotation.Api;
import io.onedev.server.security.SecurityUtils;
import io.onedev.server.service.AuditEventService;
import io.onedev.server.service.BaselineService;
import io.onedev.server.service.ProjectService;

@Api(order=10100)
@Path("/baselines")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@Singleton
public class BaselineResource {

	private final BaselineService baselineService;
	private final ProjectService projectService;
	private final AuditEventService auditEventService;

	@Inject
	public BaselineResource(BaselineService baselineService, ProjectService projectService,
			AuditEventService auditEventService) {
		this.baselineService = baselineService;
		this.projectService = projectService;
		this.auditEventService = auditEventService;
	}

	@Api(order=100)
	@GET
	public List<Baseline> query(@QueryParam("projectId") Long projectId) {
		Project project = projectService.load(projectId);
		if (!SecurityUtils.canReadCode(project))
			throw new UnauthorizedException();
		return baselineService.query(project);
	}

	@Api(order=200)
	@POST
	public Baseline create(@QueryParam("projectId") Long projectId,
			@QueryParam("name") String name,
			@QueryParam("version") @Nullable String version,
			@QueryParam("description") @Nullable String description,
			@QueryParam("revision") @Nullable String revision) {
		Project project = projectService.load(projectId);
		if (!SecurityUtils.canWriteCode(project))
			throw new UnauthorizedException();
		return baselineService.create(project, name, version, description, revision, SecurityUtils.getAuthUser());
	}

	@Api(order=300)
	@GET
	@Path("/{id}/compare")
	public List<String> compare(@PathParam("id") Long id) {
		Baseline baseline = baselineService.load(id);
		if (!SecurityUtils.canReadCode(baseline.getProject()))
			throw new UnauthorizedException();
		return baselineService.compare(baseline);
	}

	@Api(order=400)
	@POST
	@Path("/{id}/approve")
	public Response approve(@PathParam("id") Long id,
			@QueryParam("comment") @Nullable String comment,
			@QueryParam("method") @Nullable String method,
			@QueryParam("source") @Nullable String source,
			@QueryParam("device") @Nullable String device) {
		Baseline baseline = baselineService.load(id);
		if (!SecurityUtils.canManageConfiguration(baseline.getProject()))
			throw new UnauthorizedException();
		baselineService.approve(baseline, SecurityUtils.getAuthUser());
		auditEventService.recordDecision(baseline.getProject(), SecurityUtils.getAuthUser(),
				"Baseline", baseline.getId(), baseline.getName(), "APPROVE_BASELINE", "APPROVED",
				comment, method, source, device);
		return Response.ok().build();
	}

	@Api(order=500)
	@POST
	@Path("/{id}/supersede")
	public Response supersede(@PathParam("id") Long id,
			@QueryParam("comment") @Nullable String comment,
			@QueryParam("method") @Nullable String method,
			@QueryParam("source") @Nullable String source,
			@QueryParam("device") @Nullable String device) {
		Baseline baseline = baselineService.load(id);
		if (!SecurityUtils.canManageConfiguration(baseline.getProject()))
			throw new UnauthorizedException();
		baselineService.supersede(baseline, SecurityUtils.getAuthUser());
		auditEventService.recordDecision(baseline.getProject(), SecurityUtils.getAuthUser(),
				"Baseline", baseline.getId(), baseline.getName(), "SUPERSEDE_BASELINE", "SUPERSEDED",
				comment, method, source, device);
		return Response.ok().build();
	}
}
