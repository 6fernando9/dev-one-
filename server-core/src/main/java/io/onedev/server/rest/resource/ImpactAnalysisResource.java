package io.onedev.server.rest.resource;

import java.util.List;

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

import io.onedev.server.model.ImpactAnalysisRecord;
import io.onedev.server.model.Project;
import io.onedev.server.rest.annotation.Api;
import io.onedev.server.security.SecurityUtils;
import io.onedev.server.service.ImpactAnalysisRecordService;
import io.onedev.server.service.ProjectService;

@Api(order=10300)
@Path("/impact-analysis")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@Singleton
public class ImpactAnalysisResource {

	private final ImpactAnalysisRecordService recordService;
	private final ProjectService projectService;

	@Inject
	public ImpactAnalysisResource(ImpactAnalysisRecordService recordService, ProjectService projectService) {
		this.recordService = recordService;
		this.projectService = projectService;
	}

	@Api(order=100)
	@GET
	public List<ImpactAnalysisRecord> query(@QueryParam("projectId") Long projectId,
			@QueryParam("offset") @Nullable Integer offset,
			@QueryParam("count") @Nullable Integer count) {
		Project project = projectService.load(projectId);
		if (!SecurityUtils.canReadCode(project))
			throw new UnauthorizedException();
		return recordService.query(project, offset != null ? offset : 0, count != null ? count : 50);
	}
}
