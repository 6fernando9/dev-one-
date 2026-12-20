package io.onedev.server.service.impl;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.inject.Inject;
import javax.inject.Singleton;

import org.hibernate.criterion.Order;
import org.hibernate.criterion.Restrictions;
import org.jspecify.annotations.Nullable;

import com.google.common.base.Preconditions;

import io.onedev.commons.utils.ExplicitException;
import io.onedev.server.model.Baseline;
import io.onedev.server.model.BaselineEntry;
import io.onedev.server.model.ConfigurationAudit;
import io.onedev.server.model.ConfigurationAuditFinding;
import io.onedev.server.model.ConfigurationItem;
import io.onedev.server.model.Project;
import io.onedev.server.model.User;
import io.onedev.server.model.support.configuration.AuditStatus;
import io.onedev.server.model.support.configuration.BaselineStatus;
import io.onedev.server.model.support.configuration.ConfigurationItemStatus;
import io.onedev.server.persistence.annotation.Transactional;
import io.onedev.server.persistence.dao.EntityCriteria;
import io.onedev.server.service.BaselineService;
import io.onedev.server.service.ConfigurationItemService;

@Singleton
public class DefaultBaselineService extends BaseEntityService<Baseline> implements BaselineService {

	private final ConfigurationItemService configItemService;

	@Inject
	public DefaultBaselineService(ConfigurationItemService configItemService) {
		this.configItemService = configItemService;
	}

	@Override
	public List<Baseline> query(Project project) {
		EntityCriteria<Baseline> criteria = newCriteria();
		criteria.add(Restrictions.eq("project", project));
		criteria.addOrder(Order.desc("createDate"));
		return dao.query(criteria);
	}

	@Transactional
	@Override
	public Baseline create(Project project, String name, String version, @Nullable String description,
			@Nullable String revision, @Nullable User user) {
		Preconditions.checkArgument(name != null && !name.trim().isEmpty(), "Name is required");
		configItemService.sync(project, revision);

		Baseline baseline = new Baseline();
		baseline.setProject(project);
		baseline.setName(name);
		baseline.setVersion(version != null ? version : "1.0");
		baseline.setDescription(description);
		baseline.setBasedOnRevision(revision);
		baseline.setStatus(BaselineStatus.DRAFT);
		baseline.setCreatedBy(user);
		baseline.setCreateDate(new Date());
		dao.persist(baseline);

		int entryCount = 0;
		for (ConfigurationItem item: configItemService.query(project, null, null, 0, Integer.MAX_VALUE)) {
			if (item.getStatus() != ConfigurationItemStatus.APPROVED
					&& item.getStatus() != ConfigurationItemStatus.BASELINED) {
				continue;
			}
			BaselineEntry entry = new BaselineEntry();
			entry.setBaseline(baseline);
			entry.setItem(item);
			String ver = item.getApprovedVersion() != null ? item.getApprovedVersion()
					: (item.getLastSyncedHash() != null ? item.getLastSyncedHash() : "unversioned");
			entry.setItemVersion(ver);
			entry.setItemHash(item.getLastSyncedHash());
			dao.persist(entry);
			baseline.getEntries().add(entry);
			entryCount++;
		}
		if (entryCount == 0) {
			dao.remove(baseline);
			throw new ExplicitException("No hay elementos de configuración aprobados para incluir en la línea base. "
					+ "Aprueba los elementos antes de crear la línea base.");
		}
		return baseline;
	}

	@Override
	public List<BaselineEntry> getEntries(Baseline baseline) {
		EntityCriteria<BaselineEntry> criteria = EntityCriteria.of(BaselineEntry.class);
		criteria.add(Restrictions.eq("baseline", baseline));
		return dao.query(criteria);
	}

	@Transactional
	@Override
	public void approve(Baseline baseline, User user) {
		Baseline managed = dao.get(Baseline.class, baseline.getId());
		if (managed == null)
			managed = baseline;

		Preconditions.checkState(managed.getStatus() == BaselineStatus.DRAFT
				|| managed.getStatus() == BaselineStatus.PENDING_APPROVAL);
		validateApproval(managed);

		Baseline previous = findPreviousApproved(managed);
		Date now = new Date();
		managed.setStatus(BaselineStatus.APPROVED);
		managed.setApprovedBy(user);
		managed.setApprovedAt(now);
		dao.persist(managed);

		for (BaselineEntry entry: getEntries(managed)) {
			ConfigurationItem item = entry.getItem();
			item.setStatus(ConfigurationItemStatus.BASELINED);
			item.setApprovedVersion(entry.getItemVersion());
			item.setApprovedBy(user);
			item.setApprovedAt(now);
			item.setLastModifiedDate(now);
			dao.persist(item);
		}

		if (previous != null) {
			previous.setStatus(BaselineStatus.SUPERSEDED);
			dao.persist(previous);
		}
	}

	private void validateApproval(Baseline baseline) {
		List<BaselineEntry> entries = getEntries(baseline);
		if (entries.isEmpty())
			throw new ExplicitException("La línea base no contiene elementos de configuración.");

		for (BaselineEntry entry: entries) {
			ConfigurationItem item = entry.getItem();
			if (item.getStatus() == ConfigurationItemStatus.DEPRECATED) {
				throw new ExplicitException("La línea base contiene un elemento deprecado ("
						+ item.getCode() + "). Elimina o actualiza la línea base antes de aprobarla.");
			}
			if (entry.getItemHash() != null && item.getLastSyncedHash() != null
					&& !entry.getItemHash().equals(item.getLastSyncedHash())) {
				throw new ExplicitException("El elemento " + item.getCode()
						+ " fue modificado después de crear la línea base. Crea una nueva línea base con la versión actual.");
			}
		}

		Baseline previous = findPreviousApproved(baseline);
		if (previous == null)
			return;

		EntityCriteria<ConfigurationAudit> auditCriteria = EntityCriteria.of(ConfigurationAudit.class);
		auditCriteria.add(Restrictions.eq("baseline", previous));
		for (ConfigurationAudit audit: dao.query(auditCriteria)) {
			if (audit.getStatus() == AuditStatus.FAILED) {
				throw new ExplicitException("La línea base anterior '" + previous.getName() + " v" + previous.getVersion()
						+ "' tiene una auditoría fallida. Resuelve los hallazgos antes de aprobar una nueva línea base.");
			}
			EntityCriteria<ConfigurationAuditFinding> findingCriteria = EntityCriteria.of(ConfigurationAuditFinding.class);
			findingCriteria.add(Restrictions.eq("audit", audit));
			for (ConfigurationAuditFinding finding: dao.query(findingCriteria)) {
				if ("OPEN".equals(finding.getFindingStatus())
						&& (finding.getSeverity() == ConfigurationAuditFinding.Severity.HIGH
							|| finding.getSeverity() == ConfigurationAuditFinding.Severity.CRITICAL)) {
					throw new ExplicitException("La línea base anterior '" + previous.getName() + " v" + previous.getVersion()
							+ "' tiene hallazgos altos abiertos. Resuélvelos o acéptalos formalmente antes de aprobar una nueva línea base.");
				}
			}
		}
	}

	@Nullable
	private Baseline findPreviousApproved(Baseline baseline) {
		for (Baseline b: query(baseline.getProject())) {
			if (b.getStatus() == BaselineStatus.APPROVED && !b.getId().equals(baseline.getId()))
				return b;
		}
		return null;
	}

	@Transactional
	@Override
	public void supersede(Baseline baseline, User user) {
		baseline.setStatus(BaselineStatus.SUPERSEDED);
		dao.persist(baseline);
	}

	@Override
	public List<String> compare(Baseline baseline) {
		List<String> differences = new ArrayList<>();
		Map<Long, BaselineEntry> entriesByItem = new HashMap<>();
		for (BaselineEntry entry: getEntries(baseline))
			entriesByItem.put(entry.getItem().getId(), entry);

		Set<Long> seen = new HashSet<>();
		for (ConfigurationItem item: configItemService.query(baseline.getProject(), null, null, 0, Integer.MAX_VALUE)) {
			BaselineEntry entry = entriesByItem.get(item.getId());
			if (entry == null) {
				if (item.getStatus() == ConfigurationItemStatus.REJECTED)
					differences.add("UNAPPROVED " + item.getCode() + " (estado REJECTED) " + item.getTitle());
				else if (item.getStatus() != ConfigurationItemStatus.DEPRECATED)
					differences.add("ADDED " + item.getCode() + " (" + item.getType() + ") " + item.getTitle());
			} else {
				seen.add(item.getId());
				String currentHash = item.getLastSyncedHash();
				if (entry.getItemHash() != null && currentHash != null && !entry.getItemHash().equals(currentHash))
					differences.add("CHANGED " + item.getCode() + " expected=" + entry.getItemVersion() + " actual=" + currentHash);
				else if (item.getStatus() == ConfigurationItemStatus.DEPRECATED)
					differences.add("REMOVED " + item.getCode() + " " + item.getTitle());
				else if (item.getStatus() == ConfigurationItemStatus.CHANGED)
					differences.add("CHANGED " + item.getCode() + " (estado CHANGED) " + item.getTitle());
				else if (item.getStatus() != ConfigurationItemStatus.APPROVED && item.getStatus() != ConfigurationItemStatus.BASELINED)
					differences.add("UNAPPROVED " + item.getCode() + " (estado " + item.getStatus() + ") " + item.getTitle());
			}
		}
		for (BaselineEntry entry: entriesByItem.values()) {
			if (!seen.contains(entry.getItem().getId()))
				differences.add("MISSING " + entry.getItem().getCode() + " " + entry.getItem().getTitle());
		}
		return differences;
	}
}
