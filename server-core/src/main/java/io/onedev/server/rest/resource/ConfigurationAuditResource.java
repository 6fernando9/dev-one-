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

import org.apache.shiro.authz.UnauthorizedException;
import org.jspecify.annotations.Nullable;

import io.onedev.server.model.Baseline;
import io.onedev.server.model.ConfigurationAudit;
import io.onedev.server.model.ConfigurationAuditFinding;
import io.onedev.server.model.ConfigurationAuditTemplate;
import io.onedev.server.model.Project;
import io.onedev.server.model.support.configuration.AuditType;
import io.onedev.commons.utils.ExplicitException;
import io.onedev.server.rest.annotation.Api;
import io.onedev.server.security.SecurityUtils;
import io.onedev.server.service.AuditEventService;
import io.onedev.server.service.BaselineService;
import io.onedev.server.service.ConfigurationAuditService;
import io.onedev.server.service.ProjectService;

@Api(order=10200)
@Path("/configuration-audits")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@Singleton
public class ConfigurationAuditResource {

	private final ConfigurationAuditService auditService;
	private final BaselineService baselineService;
	private final ProjectService projectService;
	private final AuditEventService auditEventService;

	@Inject
	public ConfigurationAuditResource(ConfigurationAuditService auditService,
			BaselineService baselineService, ProjectService projectService,
			AuditEventService auditEventService) {
		this.auditService = auditService;
		this.baselineService = baselineService;
		this.projectService = projectService;
		this.auditEventService = auditEventService;
	}

	@Api(order=100)
	@GET
	public List<ConfigurationAudit> query(@QueryParam("projectId") Long projectId) {
		Project project = projectService.load(projectId);
		if (!SecurityUtils.canReadCode(project))
			throw new UnauthorizedException();
		return auditService.query(project);
	}

	@Api(order=200)
	@POST
	public ConfigurationAudit start(@QueryParam("projectId") Long projectId,
			@QueryParam("baselineId") Long baselineId,
			@QueryParam("type") AuditType type) {
		Project project = projectService.load(projectId);
		if (!SecurityUtils.canManageConfiguration(project))
			throw new UnauthorizedException();
		Baseline baseline = baselineService.load(baselineId);
		return auditService.start(project, baseline, type, SecurityUtils.getAuthUser());
	}

	@Api(order=300)
	@GET
	@Path("/{id}/findings")
	public List<ConfigurationAuditFinding> findings(@PathParam("id") Long id) {
		ConfigurationAudit audit = auditService.load(id);
		if (!SecurityUtils.canReadCode(audit.getProject()))
			throw new UnauthorizedException();
		return auditService.getFindings(audit);
	}

	@Api(order=400)
	@POST
	@Path("/{id}/findings")
	public ConfigurationAuditFinding addFinding(@PathParam("id") Long id, ConfigurationAuditFinding finding) {
		ConfigurationAudit audit = auditService.load(id);
		if (!SecurityUtils.canManageConfiguration(audit.getProject()))
			throw new UnauthorizedException();
		return auditService.addFinding(audit, finding);
	}

	@Api(order=450)
	@POST
	@Path("/findings/{findingId}")
	public ConfigurationAuditFinding updateFinding(@PathParam("findingId") Long findingId,
			@QueryParam("status") String status,
			@QueryParam("note") @Nullable String note,
			@QueryParam("method") @Nullable String method,
			@QueryParam("source") @Nullable String source,
			@QueryParam("device") @Nullable String device) {
		ConfigurationAuditFinding finding = auditService.loadFinding(findingId);
		if (!SecurityUtils.canManageConfiguration(finding.getAudit().getProject()))
			throw new UnauthorizedException();
		if ("ACCEPTED".equalsIgnoreCase(status) && (note == null || note.trim().isEmpty()))
			throw new ExplicitException("El waiver requiere una justificación");
		ConfigurationAuditFinding updated = auditService.updateFinding(findingId, status, note);
		String action = switch (status.toUpperCase()) {
			case "ACCEPTED" -> "ACCEPT_WAIVER";
			case "RESOLVED" -> "RESOLVE_FINDING";
			default -> "UPDATE_FINDING";
		};
		auditEventService.recordDecision(updated.getAudit().getProject(), SecurityUtils.getAuthUser(),
				"ConfigurationAuditFinding", updated.getId(), "F-" + updated.getId(), action,
				status.toUpperCase(), note, method, source, device);
		return updated;
	}

	@Api(order=500)
	@POST
	@Path("/{id}/complete")
	public ConfigurationAudit complete(@PathParam("id") Long id,
			@QueryParam("conclusion") @Nullable String conclusion,
			@QueryParam("method") @Nullable String method,
			@QueryParam("source") @Nullable String source,
			@QueryParam("device") @Nullable String device) {
		ConfigurationAudit audit = auditService.load(id);
		if (!SecurityUtils.canManageConfiguration(audit.getProject()))
			throw new UnauthorizedException();
		auditService.complete(audit, conclusion);
		auditEventService.recordDecision(audit.getProject(), SecurityUtils.getAuthUser(),
				"ConfigurationAudit", audit.getId(), "AUD-" + audit.getId(), "COMPLETE_AUDIT",
				audit.getStatus().name(), conclusion, method, source, device);
		return audit;
	}

	@Api(order=600)
	@GET
	@Path("/template")
	public ConfigurationAuditTemplate template(@QueryParam("projectId") Long projectId) {
		Project project = projectService.load(projectId);
		if (!SecurityUtils.canReadCode(project))
			throw new UnauthorizedException();
		return auditService.getTemplate(project);
	}

	@Api(order=700)
	@POST
	@Path("/template")
	public ConfigurationAuditTemplate saveTemplate(@QueryParam("projectId") Long projectId, @QueryParam("checklist") String checklist) {
		Project project = projectService.load(projectId);
		if (!SecurityUtils.canManageConfiguration(project))
			throw new UnauthorizedException();
		auditService.saveTemplate(project, checklist);
		return auditService.getTemplate(project);
	}
}
