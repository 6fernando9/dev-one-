package io.onedev.server.service.impl;

import static io.onedev.server.model.AuditEvent.PROP_ACTOR;
import static io.onedev.server.model.AuditEvent.PROP_DATE;
import static io.onedev.server.model.AuditEvent.PROP_PROJECT;
import static io.onedev.server.model.AuditEvent.PROP_SEVERITY;
import static io.onedev.server.model.AuditEvent.PROP_SUMMARY;
import static io.onedev.server.model.AuditEvent.PROP_TYPE;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.inject.Inject;
import javax.inject.Singleton;
import javax.servlet.http.HttpServletRequest;

import org.apache.wicket.request.cycle.RequestCycle;
import org.eclipse.jgit.lib.ObjectId;
import org.hibernate.Hibernate;
import org.hibernate.criterion.Order;
import org.hibernate.criterion.Restrictions;
import org.hibernate.sql.JoinType;
import org.jspecify.annotations.Nullable;
import org.quartz.CronScheduleBuilder;
import org.quartz.ScheduleBuilder;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.onedev.server.event.Listen;
import io.onedev.server.event.entity.EntityPersisted;
import io.onedev.server.event.entity.EntityRemoved;
import io.onedev.server.event.project.RefUpdated;
import io.onedev.server.event.project.build.BuildFinished;
import io.onedev.server.event.project.build.BuildSubmitted;
import io.onedev.server.event.project.issue.IssueChanged;
import io.onedev.server.event.project.issue.IssueOpened;
import io.onedev.server.event.project.pullrequest.PullRequestChanged;
import io.onedev.server.event.project.pullrequest.PullRequestOpened;
import io.onedev.server.event.system.SystemStarted;
import io.onedev.server.event.system.SystemStopping;
import io.onedev.server.git.GitUtils;
import io.onedev.server.model.AuditEvent;
import io.onedev.server.model.Group;
import io.onedev.server.model.Iteration;
import io.onedev.server.model.Membership;
import io.onedev.server.model.Project;
import io.onedev.server.model.Role;
import io.onedev.server.model.Setting;
import io.onedev.server.model.User;
import io.onedev.server.model.support.AuditEventSeverity;
import io.onedev.server.model.support.AuditEventType;
import io.onedev.server.model.support.issue.changedata.IssueFieldChangeData;
import io.onedev.server.model.support.issue.changedata.IssueIterationAddData;
import io.onedev.server.model.support.issue.changedata.IssueIterationChangeData;
import io.onedev.server.model.support.issue.changedata.IssueIterationRemoveData;
import io.onedev.server.model.support.issue.changedata.IssueStateChangeData;
import io.onedev.server.model.support.issue.changedata.IssueTitleChangeData;
import io.onedev.server.model.support.pullrequest.changedata.PullRequestMergeData;
import io.onedev.server.persistence.annotation.Sessional;
import io.onedev.server.persistence.dao.EntityCriteria;
import io.onedev.server.persistence.annotation.Transactional;
import io.onedev.server.security.SecurityUtils;
import io.onedev.server.service.AuditEventService;
import io.onedev.server.service.SettingService;
import io.onedev.server.taskschedule.SchedulableTask;
import io.onedev.server.taskschedule.TaskScheduler;

@Singleton
public class DefaultAuditEventService extends BaseEntityService<AuditEvent>
		implements AuditEventService, SchedulableTask {

	@Inject
	private SettingService settingService;

	@Inject
	private TaskScheduler taskScheduler;

	private String taskId;

	private static final ObjectMapper MAPPER = new ObjectMapper();

	private String detailsJson(Map<String, Object> values) {
		try {
			return MAPPER.writeValueAsString(values);
		} catch (Exception e) {
			return null;
		}
	}

	private Map<String, Object> detailMap(Object... keyValues) {
		var map = new LinkedHashMap<String, Object>();
		for (var i = 0; i + 1 < keyValues.length; i += 2)
			map.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
		return map;
	}

	@Nullable
	private String primaryEmailOf(@Nullable User user) {
		try {
			if (user != null && user.getPrimaryEmailAddress() != null)
				return user.getPrimaryEmailAddress().getValue();
		} catch (Exception e) {
			// entidad en borrado o sin sesión: sin email disponible
		}
		return null;
	}

	@Nullable
	private String shortCommit(@Nullable ObjectId commitId) {
		if (commitId == null || commitId.equals(ObjectId.zeroId()))
			return null;
		var name = commitId.name();
		return name.substring(0, Math.min(7, name.length()));
	}

	@Transactional
	@Override
	public void record(AuditEventType type, @Nullable User actor, @Nullable String actorName,
			@Nullable String ipAddress, @Nullable Project project, String summary,
			@Nullable String details, @Nullable String refType, @Nullable Long refId) {
		var event = new AuditEvent();
		event.setEventType(type);
		event.setActor(actor);
		if (actorName != null)
			event.setActorName(actorName);
		else if (actor != null)
			event.setActorName(actor.getDisplayName());
		event.setIpAddress(ipAddress);
		event.setProject(project);
		if (project != null)
			event.setProjectPath(project.getPath());
		event.setDate(new Date());
		event.setSummary(summary);
		event.setDetails(details);
		event.setRefType(refType);
		event.setRefId(refId);
		dao.persist(event);
	}

	@Transactional
	@Override
	public void recordDecision(@Nullable Project project, @Nullable User actor, String refType, @Nullable Long refId,
			String objectRef, String action, String result, @Nullable String comment,
			@Nullable String method, @Nullable String source, @Nullable String device) {
		var actorName = actor != null ? actor.getDisplayName() : "unknown";
		var summary = actorName + " " + action + " " + objectRef + " (" + result + ")";
		var details = detailsJson(detailMap(
				"objectRef", objectRef,
				"action", action,
				"result", result,
				"comment", comment,
				"method", method,
				"source", source,
				"device", device));
		record(AuditEventType.CONFIGURATION_DECISION, actor, null, getCurrentIpAddress(),
				project, summary, details, refType, refId);
	}

	private EntityCriteria<AuditEvent> decisionCriteria(@Nullable Project project,
			@Nullable String refType, @Nullable Long refId) {
		EntityCriteria<AuditEvent> criteria = newCriteria();
		criteria.add(Restrictions.eq(PROP_TYPE, AuditEventType.CONFIGURATION_DECISION.name()));
		if (project != null)
			criteria.add(Restrictions.eq(PROP_PROJECT, project));
		if (refType != null)
			criteria.add(Restrictions.eq("refType", refType));
		if (refId != null)
			criteria.add(Restrictions.eq("refId", refId));
		return criteria;
	}

	@Override
	public List<AuditEvent> queryDecisions(@Nullable Project project, @Nullable String refType, @Nullable Long refId,
			int firstResult, int maxResults) {
		EntityCriteria<AuditEvent> criteria = decisionCriteria(project, refType, refId);
		criteria.addOrder(Order.desc(PROP_DATE));
		return dao.query(criteria, firstResult, maxResults);
	}

	@Override
	public int countDecisions(@Nullable Project project, @Nullable String refType, @Nullable Long refId) {
		return dao.count(decisionCriteria(project, refType, refId));
	}

	@Transactional
	@Override
	public void recordLoginSucceeded(User actor, String via) {
		record(AuditEventType.LOGIN_SUCCEEDED, actor, null, getCurrentIpAddress(), null,
				actor.getDisplayName() + " logged in via " + via,
				detailsJson(detailMap("via", via)), "User", actor.getId());
	}

	@Transactional
	@Override
	public void recordLoginFailed(@Nullable String userName, String via) {
		var summary = userName != null
				? "failed login attempt for '" + userName + "' via " + via
				: "failed login attempt via " + via;
		record(AuditEventType.LOGIN_FAILED, null, userName, getCurrentIpAddress(), null,
				summary, detailsJson(detailMap("via", via, "userName", userName)), null, null);
	}

	@Transactional
	@Override
	public void recordLogout(User actor) {
		record(AuditEventType.LOGOUT, actor, null, getCurrentIpAddress(), null,
				actor.getDisplayName() + " logged out",
				detailsJson(detailMap("via", "web")), "User", actor.getId());
	}

	@Transactional
	@Listen
	public void on(PullRequestChanged event) {
		if (event.getChange().getData() instanceof PullRequestMergeData) {
			var request = event.getRequest();
			var user = event.getUser();
			record(AuditEventType.PULL_REQUEST_MERGED, user, null, getCurrentIpAddress(),
					event.getProject(),
					getActorDisplay(user) + " merged pull request #" + request.getNumber()
							+ " (" + request.getTitle() + ")",
					detailsJson(detailMap("number", request.getNumber(), "title", request.getTitle())),
					"PullRequest", request.getId());
		}
	}

	@Transactional
	@Listen
	public void on(IssueChanged event) {
		var data = event.getChange().getData();
		var issue = event.getIssue();
		var user = event.getUser();
		if (data instanceof IssueStateChangeData) {
			var stateData = (IssueStateChangeData) data;
			record(AuditEventType.ISSUE_STATE_CHANGED, user, null, getCurrentIpAddress(),
					event.getProject(),
					getActorDisplay(user) + " changed state of issue #" + issue.getNumber()
							+ " from '" + stateData.getOldState() + "' to '" + stateData.getNewState() + "'",
					detailsJson(detailMap("number", issue.getNumber(), "title", issue.getTitle(),
							"oldState", stateData.getOldState(), "newState", stateData.getNewState())),
					"Issue", issue.getId());
		} else if (data instanceof IssueTitleChangeData || data instanceof IssueIterationAddData
				|| data instanceof IssueIterationChangeData || data instanceof IssueIterationRemoveData
				|| data instanceof IssueFieldChangeData) {
			record(AuditEventType.ISSUE_UPDATED, user, null, getCurrentIpAddress(),
					event.getProject(),
					getActorDisplay(user) + " " + data.getActivity() + " of issue #"
							+ issue.getNumber() + " (" + issue.getTitle() + ")",
					detailsJson(detailMap("number", issue.getNumber(), "title", issue.getTitle(),
							"activity", data.getActivity())),
					"Issue", issue.getId());
		}
	}
	@Transactional
	@Listen
	public void on(BuildFinished event) {

		var build = event.getBuild();
		var actor = build.getCanceller() != null ? build.getCanceller() : build.getSubmitter();
		record(AuditEventType.BUILD_FINISHED, actor, null, getCurrentIpAddress(),
				build.getProject(),
				getActorDisplay(actor) + " finished build #" + build.getNumber()
						+ " (" + build.getJobName() + ") with status " + build.getStatus(),
				detailsJson(detailMap("number", build.getNumber(), "jobName", build.getJobName(),
						"status", build.getStatus().name())),
				"Build", build.getId());
	}

	@Transactional
	@Listen
	public void on(BuildSubmitted event) {
		var submitter = event.getUser();
		if (submitter == null || submitter.isSystem())
			return;
		var build = event.getBuild();
		record(AuditEventType.BUILD_SUBMITTED, submitter, null, getCurrentIpAddress(),
				build.getProject(),
				getActorDisplay(submitter) + " submitted build #" + build.getNumber()
						+ " (" + build.getJobName() + ")",
				detailsJson(detailMap("number", build.getNumber(), "jobName", build.getJobName())),
				"Build", build.getId());
	}

	@Transactional
	@Listen
	public void on(PullRequestOpened event) {
		var request = event.getRequest();
		var user = event.getUser();
		record(AuditEventType.PULL_REQUEST_OPENED, user, null, getCurrentIpAddress(),
				event.getProject(),
				getActorDisplay(user) + " opened pull request #" + request.getNumber()
						+ " (" + request.getTitle() + ")",
				detailsJson(detailMap("number", request.getNumber(), "title", request.getTitle())),
				"PullRequest", request.getId());
	}

	@Transactional
	@Listen
	public void on(IssueOpened event) {
		var issue = event.getIssue();
		var user = event.getUser();
		record(AuditEventType.ISSUE_OPENED, user, null, getCurrentIpAddress(),
				event.getProject(),
				getActorDisplay(user) + " opened issue #" + issue.getNumber()
						+ " (" + issue.getTitle() + ")",
				detailsJson(detailMap("number", issue.getNumber(), "title", issue.getTitle())),
				"Issue", issue.getId());
	}

	@Transactional
	@Listen
	public void on(RefUpdated event) {
		var user = event.getUser();
		if (user == null)
			return;
		var branch = GitUtils.ref2branch(event.getRefName());
		var tag = GitUtils.ref2tag(event.getRefName());
		String refType;
		Long refId;
		if (branch != null) {
			refType = "Branch";
			refId = null;
		} else if (tag != null) {
			refType = "Tag";
			refId = null;
		} else {
			refType = "Project";
			refId = event.getProject().getId();
		}
		record(AuditEventType.CODE_PUSHED, user, null, getCurrentIpAddress(),
				event.getProject(),
				getActorDisplay(user) + " " + describeRefUpdate(event),
				detailsJson(detailMap("ref", event.getRefName(),
						"oldCommit", shortCommit(event.getOldCommitId()),
						"newCommit", shortCommit(event.getNewCommitId()))),
				refType, refId);
	}

	private String describeRefUpdate(RefUpdated event) {
		var branch = GitUtils.ref2branch(event.getRefName());
		String kind;
		if (branch != null)
			kind = "branch '" + branch + "'";
		else {
			var tag = GitUtils.ref2tag(event.getRefName());
			if (tag != null)
				kind = "tag '" + tag + "'";
			else
				kind = "ref '" + event.getRefName() + "'";
		}
		if (event.getOldCommitId().equals(ObjectId.zeroId()))
			return "created " + kind;
		else if (event.getNewCommitId().equals(ObjectId.zeroId()))
			return "deleted " + kind;
		else
			return "pushed to " + kind;
	}

	@Transactional
	@Listen
	public void on(EntityPersisted event) {
		var entity = event.getEntity();
		if (entity instanceof AuditEvent)
			return;
		if (entity instanceof Role)
			recordRole((Role) entity, event.isNewEntity());
		else if (entity instanceof User)
			recordUser((User) entity, event.isNewEntity());
		else if (entity instanceof Group)
			recordGroup((Group) entity, event.isNewEntity());
		else if (entity instanceof Membership)
			recordMembership((Membership) entity, event.isNewEntity());
		else if (entity instanceof Project)
			recordProject((Project) entity, event.isNewEntity());
		else if (entity instanceof Iteration)
			recordIteration((Iteration) entity, event.isNewEntity());
		else if (entity instanceof Setting)
			recordSetting((Setting) entity);
	}

	@Transactional
	@Listen
	public void on(EntityRemoved event) {
		var entity = event.getEntity();
		if (entity instanceof AuditEvent)
			return;
		var actor = getCurrentActor();
		var ipAddress = getCurrentIpAddress();
		var actorDisplay = getActorDisplay(actor);
		if (entity instanceof Role) {
			var role = (Role) entity;
			record(AuditEventType.ROLE_DELETED, actor, null, ipAddress, null,
					actorDisplay + " deleted role '" + role.getName() + "'",
					detailsJson(detailMap("name", role.getName())), "Role", role.getId());
		} else if (entity instanceof User) {
			var user = (User) entity;
			record(AuditEventType.USER_DELETED, actor, null, ipAddress, null,
					actorDisplay + " deleted user '" + user.getName() + "'",
					detailsJson(detailMap("name", user.getName(),
							"displayName", user.getDisplayName(), "email", primaryEmailOf(user))),
					"User", user.getId());
		} else if (entity instanceof Group) {
			var group = (Group) entity;
			record(AuditEventType.GROUP_DELETED, actor, null, ipAddress, null,
					actorDisplay + " deleted group '" + group.getName() + "'",
					detailsJson(detailMap("name", group.getName())), "Group", group.getId());
		} else if (entity instanceof Membership) {
			var membership = (Membership) entity;
			record(AuditEventType.MEMBERSHIP_DELETED, actor, null, ipAddress, null,
					actorDisplay + " removed '" + membership.getUser().getDisplayName()
							+ "' from group '" + membership.getGroup().getName() + "'",
					detailsJson(detailMap("user", membership.getUser().getDisplayName(),
							"group", membership.getGroup().getName())),
					null, null);
		} else if (entity instanceof Project) {
			var project = (Project) entity;
			var deleted = new AuditEvent();
			deleted.setEventType(AuditEventType.PROJECT_DELETED);
			deleted.setActor(actor);
			deleted.setActorName(actor != null ? actor.getDisplayName() : actorDisplay);
			deleted.setIpAddress(ipAddress);
			deleted.setDate(new Date());
			deleted.setProjectPath(project.getPath());
			deleted.setSummary(actorDisplay + " deleted project '" + project.getPath() + "'");
			deleted.setDetails(detailsJson(detailMap("path", project.getPath())));
			deleted.setRefType("Project");
			deleted.setRefId(project.getId());
			dao.persist(deleted);
		} else if (entity instanceof Iteration) {
			var iteration = (Iteration) entity;
			record(AuditEventType.ITERATION_DELETED, actor, null, ipAddress,
					iteration.getProject(),
					actorDisplay + " deleted iteration '" + iteration.getName() + "'",
					detailsJson(detailMap("name", iteration.getName(),
							"project", iteration.getProject().getPath())),
					"Iteration", iteration.getId());
		}
	}

	private void recordRole(Role role, boolean isNew) {
		var actor = getCurrentActor();
		var actorDisplay = getActorDisplay(actor);
		var details = detailsJson(detailMap("name", role.getName(), "permissions", getEnabledPermissions(role)));
		if (isNew) {
			record(AuditEventType.ROLE_CREATED, actor, null, getCurrentIpAddress(), null,
					actorDisplay + " created role '" + role.getName() + "'", details, "Role", role.getId());
		} else {
			record(AuditEventType.ROLE_UPDATED, actor, null, getCurrentIpAddress(), null,
					actorDisplay + " updated role '" + role.getName() + "'", details, "Role", role.getId());
		}
	}

	private void recordUser(User user, boolean isNew) {
		var actor = getCurrentActor();
		var actorDisplay = getActorDisplay(actor);
		var details = detailsJson(detailMap("name", user.getName(),
				"displayName", user.getDisplayName(), "email", primaryEmailOf(user),
				"disabled", user.isDisabled()));
		if (isNew) {
			record(AuditEventType.USER_CREATED, actor, null, getCurrentIpAddress(), null,
					actorDisplay + " created user '" + user.getName() + "'", details, "User", user.getId());
		} else if (user.isDisabled()) {
			record(AuditEventType.USER_DISABLED, actor, null, getCurrentIpAddress(), null,
					actorDisplay + " disabled user '" + user.getName() + "'", details, "User", user.getId());
		} else {
			record(AuditEventType.USER_UPDATED, actor, null, getCurrentIpAddress(), null,
					actorDisplay + " updated user '" + user.getName() + "'", details, "User", user.getId());
		}
	}

	private void recordGroup(Group group, boolean isNew) {
		var actor = getCurrentActor();
		var actorDisplay = getActorDisplay(actor);
		var details = detailsJson(detailMap("name", group.getName()));
		if (isNew) {
			record(AuditEventType.GROUP_CREATED, actor, null, getCurrentIpAddress(), null,
					actorDisplay + " created group '" + group.getName() + "'", details, "Group", group.getId());
		} else {
			record(AuditEventType.GROUP_UPDATED, actor, null, getCurrentIpAddress(), null,
					actorDisplay + " updated group '" + group.getName() + "'", details, "Group", group.getId());
		}
	}

	private void recordMembership(Membership membership, boolean isNew) {
		var actor = getCurrentActor();
		var actorDisplay = getActorDisplay(actor);
		var summary = actorDisplay + " added '" + membership.getUser().getDisplayName()
				+ "' to group '" + membership.getGroup().getName() + "'";
		if (!isNew)
			summary = actorDisplay + " updated membership of '" + membership.getUser().getDisplayName()
					+ "' in group '" + membership.getGroup().getName() + "'";
		record(AuditEventType.MEMBERSHIP_CREATED, actor, null, getCurrentIpAddress(), null,
				summary,
				detailsJson(detailMap("user", membership.getUser().getDisplayName(),
						"group", membership.getGroup().getName())),
				null, null);
	}

	private void recordProject(Project project, boolean isNew) {
		var actor = getCurrentActor();
		var actorDisplay = getActorDisplay(actor);
		if (isNew) {
			var created = new AuditEvent();
			created.setEventType(AuditEventType.PROJECT_CREATED);
			created.setActor(actor);
			created.setActorName(actor != null ? actor.getDisplayName() : actorDisplay);
			created.setIpAddress(getCurrentIpAddress());
			created.setDate(new Date());
			created.setProject(project);
			created.setProjectPath(project.getPath());
			created.setSummary(actorDisplay + " created project '" + project.getPath() + "'");
			created.setDetails(detailsJson(detailMap("path", project.getPath())));
			created.setRefType("Project");
			created.setRefId(project.getId());
			dao.persist(created);
		} else {
			var updated = new AuditEvent();
			updated.setEventType(AuditEventType.PROJECT_SETTING_UPDATED);
			updated.setActor(actor);
			updated.setActorName(actor != null ? actor.getDisplayName() : actorDisplay);
			updated.setIpAddress(getCurrentIpAddress());
			updated.setDate(new Date());
			updated.setProject(project);
			updated.setProjectPath(project.getPath());
			updated.setSummary(actorDisplay + " updated settings of project '" + project.getPath() + "'");
			updated.setDetails(detailsJson(detailMap("path", project.getPath())));
			updated.setRefType("Project");
			updated.setRefId(project.getId());
			dao.persist(updated);
		}
	}

	private void recordIteration(Iteration iteration, boolean isNew) {
		var actor = getCurrentActor();
		var actorDisplay = getActorDisplay(actor);
		var project = iteration.getProject();
		if (isNew) {
			record(AuditEventType.ITERATION_CREATED, actor, null, getCurrentIpAddress(), project,
					actorDisplay + " created iteration '" + iteration.getName() + "'",
				detailsJson(detailMap("name", iteration.getName(), "project", project.getPath())),
				"Iteration", iteration.getId());
		} else {
			record(AuditEventType.ITERATION_UPDATED, actor, null, getCurrentIpAddress(), project,
					actorDisplay + " updated iteration '" + iteration.getName() + "'",
					detailsJson(detailMap("name", iteration.getName(), "project", project.getPath())),
					"Iteration", iteration.getId());
		}
	}

	private void recordSetting(Setting setting) {
		var actor = getCurrentActor();
		var actorDisplay = getActorDisplay(actor);
		record(AuditEventType.SYSTEM_SETTING_UPDATED, actor, null, getCurrentIpAddress(), null,
				actorDisplay + " changed system setting '" + setting.getKey().name() + "'",
				detailsJson(detailMap("key", setting.getKey().name())), null, null);
	}

	@Nullable
	private User getCurrentActor() {
		try {
			return SecurityUtils.getUser();
		} catch (Exception e) {
			return null;
		}
	}

	private String getActorDisplay(@Nullable User actor) {
		if (actor != null)
			return actor.getDisplayName();
		else
			return "system";
	}

	@Nullable
	private String getCurrentIpAddress() {
		try {
			var requestCycle = RequestCycle.get();
			if (requestCycle != null) {
				var containerRequest = requestCycle.getRequest().getContainerRequest();
				if (containerRequest instanceof HttpServletRequest) {
					var httpRequest = (HttpServletRequest) containerRequest;
					var forwardedFor = httpRequest.getHeader("X-Forwarded-For");
					if (forwardedFor != null && !forwardedFor.isBlank())
						return forwardedFor.split(",")[0].trim();
					return httpRequest.getRemoteAddr();
				}
			}
			var session = SecurityUtils.getSubject().getSession(false);
			if (session != null && session.getHost() != null)
				return session.getHost().toString();
		} catch (Exception e) {
			// no request context (background threads, system tasks): no IP available
		}
		return null;
	}

	private List<String> getEnabledPermissions(Role role) {
		var permissions = new ArrayList<String>();
		if (role.isManageProject())
			permissions.add("manageProject");
		if (role.isCreateChildren())
			permissions.add("createChildren");
		if (role.isManagePullRequests())
			permissions.add("managePullRequests");
		if (role.isManageCodeComments())
			permissions.add("manageCodeComments");
		if (role.isManageIssues())
			permissions.add("manageIssues");
		if (role.isAccessConfidentialIssues())
			permissions.add("accessConfidentialIssues");
		if (role.isAccessTimeTracking())
			permissions.add("accessTimeTracking");
		if (role.isScheduleIssues())
			permissions.add("scheduleIssues");
		if (role.isCanEditFieldsOfOtherIssues())
			permissions.add("canEditFieldsOfOtherIssues");
		if (role.isManageBuilds())
			permissions.add("manageBuilds");
		if (role.isUploadCache())
			permissions.add("uploadCache");
		if (role.isManageWorkspaces())
			permissions.add("manageWorkspaces");
		if (role.isCreateWorkspaces())
			permissions.add("createWorkspaces");
		return permissions;
	}

	@Sessional
	@Override
	public List<AuditEvent> query(@Nullable Project project, @Nullable AuditEventType type,
			@Nullable AuditEventSeverity severity, @Nullable User actor, @Nullable Boolean projectScoped,
			@Nullable Date from, @Nullable Date to, @Nullable String searchTerm,
			int firstResult, int maxResults) {
		var criteria = newCriteria(project, type, severity, actor, projectScoped, from, to, searchTerm);
		criteria.addOrder(Order.desc(PROP_DATE));
		var events = dao.query(criteria, firstResult, maxResults);
		for (var event : events) {
			Hibernate.initialize(event.getActor());
			Hibernate.initialize(event.getProject());
		}
		return events;
	}

	@Override
	public int count(@Nullable Project project, @Nullable AuditEventType type,
			@Nullable AuditEventSeverity severity, @Nullable User actor, @Nullable Boolean projectScoped,
			@Nullable Date from, @Nullable Date to, @Nullable String searchTerm) {
		return dao.count(newCriteria(project, type, severity, actor, projectScoped, from, to, searchTerm));
	}

	@Sessional
	@Override
	public Map<LocalDate, Long> countByDay(@Nullable Project project, @Nullable AuditEventType type,
			@Nullable AuditEventSeverity severity, @Nullable User actor, @Nullable Boolean projectScoped,
			@Nullable Date from, @Nullable Date to) {
		var zone = ZoneId.systemDefault();
		var toDay = to != null
				? to.toInstant().atZone(zone).toLocalDate()
				: LocalDate.now();
		var fromDay = from != null
				? from.toInstant().atZone(zone).toLocalDate()
				: toDay.minusDays(6);

		var counts = new LinkedHashMap<LocalDate, Long>();
		for (var day = fromDay; !day.isAfter(toDay); day = day.plusDays(1))
			counts.put(day, 0L);

		var hql = new StringBuilder("select date from AuditEvent where date >= :from and date <= :to");
		if (project != null)
			hql.append(" and project = :project");
		else if (projectScoped != null) {
			if (projectScoped)
				hql.append(" and project is not null");
			else
				hql.append(" and project is null");
		}
		if (type != null)
			hql.append(" and type = :type");
		if (severity != null)
			hql.append(" and severity = :severity");
		if (actor != null)
			hql.append(" and actor = :actor");
		var query = getSession().createQuery(hql.toString());
		query.setParameter("from", Date.from(fromDay.atStartOfDay(zone).toInstant()));
		query.setParameter("to", Date.from(toDay.plusDays(1).atStartOfDay(zone).toInstant()));
		if (project != null)
			query.setParameter("project", project);
		if (type != null)
			query.setParameter("type", type.name());
		if (severity != null)
			query.setParameter("severity", severity.name());
		if (actor != null)
			query.setParameter("actor", actor);

		for (var date : (List<Date>) query.list()) {
			var day = date.toInstant().atZone(zone).toLocalDate();
			counts.computeIfPresent(day, (key, value) -> value + 1);
		}
		return counts;
	}

	@Sessional
	@Override
	@SuppressWarnings("unchecked")
	public Map<LocalDate, Map<AuditEventType, Long>> countByDayAndType(@Nullable Project project,
			@Nullable AuditEventType type, @Nullable AuditEventSeverity severity, @Nullable User actor,
			@Nullable Boolean projectScoped, @Nullable Date from, @Nullable Date to) {
		var zone = ZoneId.systemDefault();
		var toDay = to != null
				? to.toInstant().atZone(zone).toLocalDate()
				: LocalDate.now();
		var fromDay = from != null
				? from.toInstant().atZone(zone).toLocalDate()
				: toDay.minusDays(6);

		var counts = new LinkedHashMap<LocalDate, Map<AuditEventType, Long>>();
		for (var day = fromDay; !day.isAfter(toDay); day = day.plusDays(1))
			counts.put(day, new LinkedHashMap<>());

		var hql = new StringBuilder("select date, type from AuditEvent where date >= :from and date <= :to");
		if (project != null)
			hql.append(" and project = :project");
		else if (projectScoped != null) {
			if (projectScoped)
				hql.append(" and project is not null");
			else
				hql.append(" and project is null");
		}
		if (type != null)
			hql.append(" and type = :type");
		if (severity != null)
			hql.append(" and severity = :severity");
		if (actor != null)
			hql.append(" and actor = :actor");
		hql.append(" order by date");
		var query = getSession().createQuery(hql.toString());
		query.setParameter("from", Date.from(fromDay.atStartOfDay(zone).toInstant()));
		query.setParameter("to", Date.from(toDay.plusDays(1).atStartOfDay(zone).toInstant()));
		if (project != null)
			query.setParameter("project", project);
		if (type != null)
			query.setParameter("type", type.name());
		if (severity != null)
			query.setParameter("severity", severity.name());
		if (actor != null)
			query.setParameter("actor", actor);

		for (var row : (List<Object[]>) query.list()) {
			var date = (Date) row[0];
			var typeName = (String) row[1];
			var day = date.toInstant().atZone(zone).toLocalDate();
			var eventType = AuditEventType.valueOf(typeName);
			counts.computeIfPresent(day, (key, typeMap) -> {
				typeMap.merge(eventType, 1L, Long::sum);
				return typeMap;
			});
		}
		return counts;
	}
	@Sessional
	@Override
	@SuppressWarnings("unchecked")
	public List<User> queryActors(@Nullable Project project, @Nullable String term,
			int firstResult, int maxResults) {
		var query = getSession().createQuery(newActorHql(project, term, false));
		setActorParameters(query, project, term);
		query.setFirstResult(firstResult);
		query.setMaxResults(maxResults);
		return query.list();
	}

	@Sessional
	@Override
	public int countActors(@Nullable Project project, @Nullable String term) {
		var query = getSession().createQuery(newActorHql(project, term, true));
		setActorParameters(query, project, term);
		return ((Long) query.uniqueResult()).intValue();
	}

	private String newActorHql(@Nullable Project project, @Nullable String term, boolean count) {
		var hql = new StringBuilder();
		if (count)
			hql.append("select count(distinct e.actor)");
		else
			hql.append("select distinct e.actor");
		hql.append(" from AuditEvent e where e.actor is not null");
		if (project != null)
			hql.append(" and e.project = :project");
		if (term != null && !term.isBlank())
			hql.append(" and (e.actor.name like :term or e.actor.fullName like :term)");
		if (!count)
			hql.append(" order by e.actor.name");
		return hql.toString();
	}

	private void setActorParameters(org.hibernate.query.Query<?> query,
			@Nullable Project project, @Nullable String term) {
		if (project != null)
			query.setParameter("project", project);
		if (term != null && !term.isBlank())
			query.setParameter("term", "%" + term + "%");
	}

	@Transactional
	@Override
	public void purgeBefore(Date date) {

		var query = getSession().createQuery("delete from AuditEvent where date < :date");
		query.setParameter("date", date);
		query.executeUpdate();
	}

	private io.onedev.server.persistence.dao.EntityCriteria<AuditEvent> newCriteria(
			@Nullable Project project, @Nullable AuditEventType type,
			@Nullable AuditEventSeverity severity, @Nullable User actor, @Nullable Boolean projectScoped,
			@Nullable Date from, @Nullable Date to, @Nullable String searchTerm) {
		var criteria = newCriteria();
		if (project != null)
			criteria.add(Restrictions.eq(PROP_PROJECT, project));
		else if (projectScoped != null) {
			if (projectScoped)
				criteria.add(Restrictions.isNotNull(PROP_PROJECT));
			else
				criteria.add(Restrictions.isNull(PROP_PROJECT));
		}
		if (type != null)
			criteria.add(Restrictions.eq(PROP_TYPE, type.name()));
		if (severity != null)
			criteria.add(Restrictions.eq(PROP_SEVERITY, severity.name()));
		if (actor != null)
			criteria.add(Restrictions.eq(PROP_ACTOR, actor));
		if (from != null)
			criteria.add(Restrictions.ge(PROP_DATE, from));
		if (to != null)
			criteria.add(Restrictions.le(PROP_DATE, to));
		if (searchTerm != null && !searchTerm.isBlank()) {
			criteria.createAlias(PROP_ACTOR, "actor", JoinType.LEFT_OUTER_JOIN);
			var disjunction = Restrictions.disjunction();
			disjunction.add(Restrictions.ilike(PROP_SUMMARY, "%" + searchTerm + "%"));
			disjunction.add(Restrictions.ilike("actor.name", "%" + searchTerm + "%"));
			disjunction.add(Restrictions.ilike("actorName", "%" + searchTerm + "%"));
			disjunction.add(Restrictions.ilike(PROP_TYPE, "%" + searchTerm + "%"));
			disjunction.add(Restrictions.ilike("projectPath", "%" + searchTerm + "%"));
			disjunction.add(Restrictions.ilike("ipAddress", "%" + searchTerm + "%"));
			criteria.add(disjunction);
		}
		return criteria;
	}

	@Transactional
	@Override
	public void execute() {
		var preserveDays = settingService.getAuditSetting().getPreserveDays();
		purgeBefore(new Date(System.currentTimeMillis() - (long) preserveDays * 24 * 3600 * 1000));
	}

	@Override
	public ScheduleBuilder<?> getScheduleBuilder() {
		return CronScheduleBuilder.dailyAtHourAndMinute(0, 0);
	}

	@Listen
	public void on(SystemStarted event) {
		taskId = taskScheduler.schedule(this);
	}

	@Listen
	public void on(SystemStopping event) {
		if (taskId != null)
			taskScheduler.unschedule(taskId);
	}

}
