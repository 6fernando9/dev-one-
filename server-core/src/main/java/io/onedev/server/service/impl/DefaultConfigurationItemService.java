package io.onedev.server.service.impl;

import static io.onedev.server.model.ConfigurationItem.PROP_CODE;
import static io.onedev.server.model.ConfigurationItem.PROP_PROJECT;
import static io.onedev.server.model.ConfigurationItem.PROP_REFERENCE;
import static io.onedev.server.model.ConfigurationItem.PROP_STATUS;
import static io.onedev.server.model.ConfigurationItem.PROP_TYPE;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import javax.inject.Inject;
import javax.inject.Singleton;

import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.treewalk.TreeWalk;
import org.hibernate.criterion.Order;
import org.hibernate.criterion.Restrictions;
import org.jspecify.annotations.Nullable;

import com.google.common.base.Preconditions;

import io.onedev.server.git.service.GitService;
import io.onedev.server.model.ConfigurationItem;
import io.onedev.server.model.ConfigurationItemRevision;
import io.onedev.server.model.Issue;
import io.onedev.server.model.Project;
import io.onedev.server.model.PullRequest;
import io.onedev.server.model.User;
import io.onedev.server.model.support.configuration.ConfigurationItemStatus;
import io.onedev.server.model.support.configuration.ConfigurationItemType;
import io.onedev.server.persistence.annotation.Transactional;
import io.onedev.server.persistence.dao.EntityCriteria;
import io.onedev.server.service.BuildService;
import io.onedev.server.service.ConfigurationItemService;
import io.onedev.server.service.IssueService;
import io.onedev.server.service.PackService;
import io.onedev.server.service.ProjectService;
import io.onedev.server.service.PullRequestService;
import io.onedev.server.traceability.ConfigItemClassifier;

@Singleton
public class DefaultConfigurationItemService extends BaseEntityService<ConfigurationItem> implements ConfigurationItemService {

	private final ProjectService projectService;
	private final GitService gitService;
	private final IssueService issueService;
	private final PullRequestService pullRequestService;
	private final BuildService buildService;
	private final PackService packService;
	private final ConfigItemClassifier classifier;

	@Inject
	public DefaultConfigurationItemService(ProjectService projectService, GitService gitService,
			IssueService issueService, PullRequestService pullRequestService,
			BuildService buildService, PackService packService, ConfigItemClassifier classifier) {
		this.projectService = projectService;
		this.gitService = gitService;
		this.issueService = issueService;
		this.pullRequestService = pullRequestService;
		this.buildService = buildService;
		this.packService = packService;
		this.classifier = classifier;
	}

	private EntityCriteria<ConfigurationItem> criteria(Project project, @Nullable ConfigurationItemType type,
			@Nullable ConfigurationItemStatus status) {
		EntityCriteria<ConfigurationItem> criteria = newCriteria();
		criteria.add(Restrictions.eq(PROP_PROJECT, project));
		if (type != null)
			criteria.add(Restrictions.eq(PROP_TYPE, type));
		if (status != null)
			criteria.add(Restrictions.eq(PROP_STATUS, status));
		return criteria;
	}

	@Override
	public List<ConfigurationItem> query(Project project, @Nullable ConfigurationItemType type,
			@Nullable ConfigurationItemStatus status, int first, int count) {
		EntityCriteria<ConfigurationItem> criteria = criteria(project, type, status);
		criteria.addOrder(Order.asc(PROP_TYPE));
		criteria.addOrder(Order.asc(PROP_CODE));
		return dao.query(criteria, first, count);
	}

	@Override
	public int count(Project project, @Nullable ConfigurationItemType type, @Nullable ConfigurationItemStatus status) {
		return dao.count(criteria(project, type, status));
	}

	@Override
	public ConfigurationItem find(Project project, String code) {
		EntityCriteria<ConfigurationItem> criteria = newCriteria();
		criteria.add(Restrictions.eq(PROP_PROJECT, project));
		criteria.add(Restrictions.eq(PROP_CODE, code));
		return dao.find(criteria);
	}

	@Nullable
	@Override
	public ConfigurationItem findByReference(Project project, String reference) {
		EntityCriteria<ConfigurationItem> criteria = newCriteria();
		criteria.add(Restrictions.eq(PROP_PROJECT, project));
		criteria.add(Restrictions.eq(PROP_REFERENCE, reference));
		return dao.find(criteria);
	}

	@Transactional
	@Override
	public void markChanged(ConfigurationItem item, @Nullable User user, @Nullable String comment) {
		if (item.getStatus() == ConfigurationItemStatus.APPROVED
				|| item.getStatus() == ConfigurationItemStatus.BASELINED) {
			changeStatus(item, ConfigurationItemStatus.CHANGED, user, comment, null);
		}
	}

	@Transactional
	@Override
	public boolean markChangedByReference(Project project, String reference, String commitHash, @Nullable String reason) {
		if (reference == null || reference.trim().isEmpty())
			return false;
		ConfigurationItem item = findByReference(project, reference);
		if (item == null)
			return false;
		String shortHash = commitHash != null && commitHash.length() > 8 ? commitHash.substring(0, 8) : commitHash;
		String comment = "Impacto por commit " + shortHash + (reason != null && !reason.trim().isEmpty() ? ": " + reason : "");
		if (item.getStatus() == ConfigurationItemStatus.APPROVED
				|| item.getStatus() == ConfigurationItemStatus.BASELINED) {
			changeStatus(item, ConfigurationItemStatus.CHANGED, null, comment, null);
		}
		return true;
	}

	@Transactional
	@Override
	public String nextCode(Project project, ConfigurationItemType type) {
		EntityCriteria<ConfigurationItem> criteria = newCriteria();
		criteria.add(Restrictions.eq(PROP_PROJECT, project));
		criteria.add(Restrictions.eq(PROP_TYPE, type));
		int max = 0;
		for (ConfigurationItem item: dao.query(criteria)) {
			String code = item.getCode();
			String prefix = "CI-" + type.getCodePrefix() + "-";
			if (code != null && code.startsWith(prefix)) {
				try {
					int n = Integer.parseInt(code.substring(prefix.length()));
					if (n > max) max = n;
				} catch (NumberFormatException ignored) {
				}
			}
		}
		return String.format("CI-%s-%04d", type.getCodePrefix(), max + 1);
	}

	private ConfigurationItem upsert(Project project, ConfigurationItemType type, String reference, String title,
			@Nullable String hash) {
		EntityCriteria<ConfigurationItem> criteria = newCriteria();
		criteria.add(Restrictions.eq(PROP_PROJECT, project));
		criteria.add(Restrictions.eq(PROP_TYPE, type));
		criteria.add(Restrictions.eq(PROP_REFERENCE, reference));
		ConfigurationItem item = dao.find(criteria);
		Date now = new Date();
		if (item == null) {
			item = new ConfigurationItem();
			item.setProject(project);
			item.setType(type);
			item.setReference(reference);
			item.setTitle(title);
			item.setCode(nextCode(project, type));
			item.setStatus(ConfigurationItemStatus.DRAFT);
			item.setCreateDate(now);
			item.setLastModifiedDate(now);
			item.setLastSyncedHash(hash);
			dao.persist(item);
			recordRevision(item, item.getStatus(), null, "Creado en sincronización", hash);
			return item;
		}

		boolean hashChanged = hash != null && item.getLastSyncedHash() != null && !hash.equals(item.getLastSyncedHash());
		boolean titleChanged = title != null && !title.equals(item.getTitle());
		if (!hashChanged && !titleChanged)
			return item;

		String oldHash = item.getLastSyncedHash();
		ConfigurationItemStatus oldStatus = item.getStatus();
		item.setTitle(title);
		item.setLastSyncedHash(hash != null ? hash : item.getLastSyncedHash());
		item.setLastModifiedDate(now);

		if (hashChanged && (oldStatus == ConfigurationItemStatus.APPROVED || oldStatus == ConfigurationItemStatus.BASELINED)) {
			item.setStatus(ConfigurationItemStatus.CHANGED);
			dao.persist(item);
			recordRevision(item, ConfigurationItemStatus.CHANGED, null,
					"Cambio detectado en sincronización: " + abbreviate(oldHash) + " -> " + abbreviate(hash), hash);
		} else if (oldStatus == ConfigurationItemStatus.DEPRECATED) {
			item.setStatus(ConfigurationItemStatus.DRAFT);
			dao.persist(item);
			recordRevision(item, ConfigurationItemStatus.DRAFT, null, "Elemento redetectado en el repositorio", hash);
		} else {
			dao.persist(item);
			recordRevision(item, item.getStatus(), null, "Actualizado en sincronización", hash);
		}
		return item;
	}

	private String abbreviate(@Nullable String hash) {
		if (hash == null)
			return "N/A";
		return hash.length() > 8 ? hash.substring(0, 8) : hash;
	}

	private void recordRevision(ConfigurationItem item, ConfigurationItemStatus status, @Nullable User user,
			@Nullable String comment, @Nullable String version) {
		ConfigurationItemRevision rev = new ConfigurationItemRevision();
		rev.setItem(item);
		rev.setStatus(status);
		rev.setChangedBy(user);
		rev.setChangeDate(new Date());
		rev.setComment(comment);
		rev.setVersion(version != null ? version : "N/A");
		rev.setSnapshot(item.getCode() + "|" + item.getType() + "|" + item.getTitle() + "|" + item.getReference() + "|" + status);
		dao.getSession().persist(rev);
	}

	@Transactional
	@Override
	public void sync(Project project, @Nullable String revision) {
		String branch = revision != null ? revision : (project.getDefaultBranch() != null ? project.getDefaultBranch() : "main");
		Set<String> seenRefs = new HashSet<>();

		// 1) Repo items
		try (var repo = projectService.getRepository(project.getId())) {
			ObjectId revId = gitService.resolve(project, branch, false);
			if (revId != null) {
				try (RevWalk revWalk = new RevWalk(repo)) {
					RevCommit commit = revWalk.parseCommit(revId);
					try (TreeWalk treeWalk = new TreeWalk(repo)) {
						treeWalk.addTree(commit.getTree());
						treeWalk.setRecursive(true);
						while (treeWalk.next()) {
							String path = treeWalk.getPathString();
							ObjectId blobId = treeWalk.getObjectId(0);
							var ci = classifier.classifyPath(path, blobId.name());
							ConfigurationItemType type = mapType(ci.getType());
							if (type == null) continue;
							String refKey = type + ":" + path;
							seenRefs.add(refKey);
							upsert(project, type, path, ci.getTitle(), blobId.name());
						}
					}
				}
			}
		} catch (Exception ignored) {
		}

		// 2) Referenced issues/builds/packages (by commits/PR refs) - minimal: include issues that have commits in project
		try {
			List<Issue> issues = issueService.queryAfter(project.getId(), 0L, 500);
			for (Issue issue: issues) {
				// only include if referenced by commit/PR links are common; for now include all project issues as "referenced" baseline candidates
				String ref = "#" + issue.getNumber();
				seenRefs.add(ConfigurationItemType.PROJECT_TASK + ":" + ref);
				upsert(project, ConfigurationItemType.PROJECT_TASK, ref, issue.getTitle(), null);
			}
		} catch (Exception ignored) {
		}

		// Mark missing synced items as deprecated only if they were draft
		for (ConfigurationItem item: query(project, null, null, 0, Integer.MAX_VALUE)) {
			String refKey = item.getType() + ":" + item.getReference();
			if (!seenRefs.contains(refKey) && item.getStatus() == ConfigurationItemStatus.DRAFT) {
				item.setStatus(ConfigurationItemStatus.DEPRECATED);
				item.setLastModifiedDate(new Date());
				dao.persist(item);
				recordRevision(item, item.getStatus(), null, "No detectado en sincronización", null);
			}
		}
	}

	private @Nullable ConfigurationItemType mapType(io.onedev.server.traceability.ConfigItemType type) {
		if (type == null) return null;
		switch (type) {
			case REQUIREMENT: return ConfigurationItemType.REQUIREMENT;
			case SOURCE_CODE: return ConfigurationItemType.SOURCE_CODE;
			case TEST_SPEC: return ConfigurationItemType.TEST_SPEC;
			case INFRASTRUCTURE_IAC: return ConfigurationItemType.INFRASTRUCTURE_IAC;
			case ADR: return ConfigurationItemType.ADR;
			case DATA_MODEL_ERD: return ConfigurationItemType.DATA_MODEL_ERD;
			case ARCHITECTURE_WIKI: return ConfigurationItemType.ARCHITECTURE_WIKI;
			case PROJECT_TASK: return ConfigurationItemType.PROJECT_TASK;
			default: return null;
		}
	}

	private void changeStatus(ConfigurationItem item, ConfigurationItemStatus target, User user, @Nullable String comment, @Nullable String version) {
		item.setStatus(target);
		item.setLastModifiedDate(new Date());
		if (target == ConfigurationItemStatus.APPROVED) {
			item.setApprovedBy(user);
			item.setApprovedAt(new Date());
			item.setApprovedVersion(version != null ? version : item.getLastSyncedHash());
		}
		dao.persist(item);
		recordRevision(item, target, user, comment, version);
	}

	@Transactional
	@Override
	public void submitForReview(ConfigurationItem item, @Nullable User user, @Nullable String comment) {
		Preconditions.checkState(item.getStatus() == ConfigurationItemStatus.DRAFT || item.getStatus() == ConfigurationItemStatus.REJECTED || item.getStatus() == ConfigurationItemStatus.CHANGED);
		changeStatus(item, ConfigurationItemStatus.UNDER_REVIEW, user, comment, null);
	}

	@Transactional
	@Override
	public void approve(ConfigurationItem item, User user, @Nullable String comment) {
		Preconditions.checkState(item.getStatus() == ConfigurationItemStatus.UNDER_REVIEW || item.getStatus() == ConfigurationItemStatus.DRAFT || item.getStatus() == ConfigurationItemStatus.CHANGED);
		changeStatus(item, ConfigurationItemStatus.APPROVED, user, comment, item.getLastSyncedHash());
	}

	@Transactional
	@Override
	public void reject(ConfigurationItem item, User user, @Nullable String comment) {
		Preconditions.checkState(item.getStatus() == ConfigurationItemStatus.UNDER_REVIEW);
		changeStatus(item, ConfigurationItemStatus.REJECTED, user, comment, null);
	}

	@Transactional
	@Override
	public void deprecate(ConfigurationItem item, User user, @Nullable String comment) {
		changeStatus(item, ConfigurationItemStatus.DEPRECATED, user, comment, null);
	}

	@Override
	public List<ConfigurationItemRevision> getRevisions(ConfigurationItem item) {
		EntityCriteria<ConfigurationItemRevision> criteria = EntityCriteria.of(ConfigurationItemRevision.class);
		criteria.add(Restrictions.eq("item", item));
		criteria.addOrder(Order.desc("changeDate"));
		return dao.query(criteria);
	}
}
