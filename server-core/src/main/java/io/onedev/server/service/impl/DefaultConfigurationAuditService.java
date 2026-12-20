package io.onedev.server.service.impl;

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

import io.onedev.server.model.Baseline;
import io.onedev.server.model.BaselineEntry;
import io.onedev.server.model.ConfigurationAudit;
import io.onedev.server.model.ConfigurationAuditFinding;
import io.onedev.server.model.ConfigurationAuditTemplate;
import io.onedev.server.model.ConfigurationItem;
import io.onedev.server.model.Project;
import io.onedev.server.model.User;
import io.onedev.server.model.support.configuration.AuditStatus;
import io.onedev.server.model.support.configuration.AuditType;
import io.onedev.server.model.support.configuration.ConfigurationItemStatus;
import io.onedev.server.persistence.annotation.Transactional;
import io.onedev.server.persistence.dao.EntityCriteria;
import io.onedev.server.service.BaselineService;
import io.onedev.server.service.ConfigurationAuditService;
import io.onedev.server.service.ConfigurationItemService;
import io.onedev.server.traceability.matrix.TraceabilityMatrix;
import io.onedev.server.traceability.matrix.TraceabilityMatrixService;
import io.onedev.server.traceability.matrix.TraceabilityRow;

@Singleton
public class DefaultConfigurationAuditService extends BaseEntityService<ConfigurationAudit> implements ConfigurationAuditService {

	private final BaselineService baselineService;
	private final ConfigurationItemService configItemService;
	private final TraceabilityMatrixService traceabilityMatrixService;

	@Inject
	public DefaultConfigurationAuditService(BaselineService baselineService,
			ConfigurationItemService configItemService,
			TraceabilityMatrixService traceabilityMatrixService) {
		this.baselineService = baselineService;
		this.configItemService = configItemService;
		this.traceabilityMatrixService = traceabilityMatrixService;
	}

	@Override
	public List<ConfigurationAudit> query(Project project) {
		EntityCriteria<ConfigurationAudit> criteria = newCriteria();
		criteria.add(Restrictions.eq("project", project));
		criteria.addOrder(Order.desc("startedAt"));
		return dao.query(criteria);
	}

	@Transactional
	@Override
	public ConfigurationAudit start(Project project, Baseline baseline, AuditType type, User auditor) {
		ConfigurationAudit audit = new ConfigurationAudit();
		audit.setProject(project);
		audit.setBaseline(baseline);
		audit.setType(type);
		audit.setStatus(AuditStatus.IN_PROGRESS);
		audit.setAuditor(auditor);
		audit.setStartedAt(new Date());
		dao.persist(audit);

		if (type == AuditType.PCA) {
			generatePcaFindings(project, baseline, audit);
		} else {
			generateFcaFindings(project, baseline, audit);
		}
		generateCarryOverFindings(project, audit);
		return audit;
	}

	private void generatePcaFindings(Project project, Baseline baseline, ConfigurationAudit audit) {
		Map<Long, BaselineEntry> entriesByItem = new HashMap<>();
		for (BaselineEntry entry: baselineService.getEntries(baseline))
			entriesByItem.put(entry.getItem().getId(), entry);

		Set<Long> seen = new HashSet<>();
		for (ConfigurationItem item: configItemService.query(project, null, null, 0, Integer.MAX_VALUE)) {
			BaselineEntry entry = entriesByItem.get(item.getId());
			if (entry == null) {
				if (item.getStatus() != ConfigurationItemStatus.DEPRECATED) {
					addFinding(audit, item, ConfigurationAuditFinding.Severity.MEDIUM,
							null, null,
							"ADDED " + item.getCode() + " (" + item.getType() + ") " + item.getTitle()
							+ " no está incluido en la línea base");
				}
				continue;
			}
			seen.add(item.getId());
			if (item.getStatus() == ConfigurationItemStatus.DEPRECATED) {
				addFinding(audit, item, ConfigurationAuditFinding.Severity.HIGH,
						entry.getItemHash(), item.getLastSyncedHash(),
						"REMOVED " + item.getCode() + " " + item.getTitle() + " (elemento de la línea base deprecado)");
			} else if (entry.getItemHash() != null && item.getLastSyncedHash() != null
					&& !entry.getItemHash().equals(item.getLastSyncedHash())) {
				addFinding(audit, item, ConfigurationAuditFinding.Severity.HIGH,
						entry.getItemHash(), item.getLastSyncedHash(),
						"CHANGED " + item.getCode() + " " + item.getTitle()
						+ " (esperado " + entry.getItemVersion() + ", actual " + item.getLastSyncedHash() + ")");
			} else if (item.getStatus() == ConfigurationItemStatus.CHANGED) {
				addFinding(audit, item, ConfigurationAuditFinding.Severity.HIGH,
						entry.getItemVersion(), item.getLastSyncedHash(),
						"CHANGED " + item.getCode() + " " + item.getTitle() + " (estado CHANGED sin reaprobar)");
			} else if (item.getStatus() != ConfigurationItemStatus.APPROVED
					&& item.getStatus() != ConfigurationItemStatus.BASELINED) {
				addFinding(audit, item, ConfigurationAuditFinding.Severity.HIGH,
						entry.getItemVersion(), item.getStatus().name(),
						"UNAPPROVED " + item.getCode() + " " + item.getTitle()
						+ " (estado " + item.getStatus() + ")");
			}
		}
		for (BaselineEntry entry: entriesByItem.values()) {
			if (!seen.contains(entry.getItem().getId())) {
				addFinding(audit, entry.getItem(), ConfigurationAuditFinding.Severity.HIGH,
						entry.getItemVersion(), null,
						"MISSING " + entry.getItem().getCode() + " " + entry.getItem().getTitle()
						+ " (elemento de la línea base ausente del inventario)");
			}
		}
	}

	private void generateFcaFindings(Project project, Baseline baseline, ConfigurationAudit audit) {
		TraceabilityMatrix matrix = traceabilityMatrixService.buildMatrix(project, baseline.getBasedOnRevision());
		for (TraceabilityRow row: matrix.getRows()) {
			if (row.getPrimaryItem().getType() != io.onedev.server.traceability.ConfigItemType.REQUIREMENT)
				continue;
			ConfigurationItem item = configItemService.findByReference(project, row.getPrimaryItem().getPath());
			if (row.getSourceFiles().isEmpty()) {
				addFinding(audit, item, ConfigurationAuditFinding.Severity.HIGH,
						row.getPrimaryItem().getIdentifier(), "sin código vinculado",
						"UNCOVERED " + row.getPrimaryItem().getIdentifier() + " " + row.getPrimaryItem().getTitle()
						+ " (requisito sin código fuente vinculado)");
			} else if (row.getStatus() == io.onedev.server.traceability.matrix.TraceabilitySyncStatus.PARTIAL) {
				addFinding(audit, item, ConfigurationAuditFinding.Severity.MEDIUM,
						row.getPrimaryItem().getIdentifier(), "implementación parcial",
						"PARTIAL " + row.getPrimaryItem().getIdentifier() + " " + row.getPrimaryItem().getTitle()
						+ " (sin ADR o modelo de datos formal)");
			}
		}
	}

	private void generateCarryOverFindings(Project project, ConfigurationAudit audit) {
		for (ConfigurationAudit previous: query(project)) {
			if (previous.getId().equals(audit.getId()))
				continue;
			if (previous.getStatus() == AuditStatus.COMPLETED)
				continue;
			for (ConfigurationAuditFinding finding: getFindings(previous)) {
				if ("OPEN".equals(finding.getFindingStatus())
						&& (finding.getSeverity() == ConfigurationAuditFinding.Severity.HIGH
							|| finding.getSeverity() == ConfigurationAuditFinding.Severity.CRITICAL)) {
					addFinding(audit, finding.getItem(), ConfigurationAuditFinding.Severity.HIGH,
							"Auditoría #" + previous.getId(), "OPEN",
							"CARRY_OVER hallazgo abierto de auditoría #" + previous.getId()
							+ ": " + (finding.getNote() != null ? finding.getNote() : "-"));
				}
			}
		}
	}

	private ConfigurationAuditFinding addFinding(ConfigurationAudit audit, @Nullable ConfigurationItem item,
			ConfigurationAuditFinding.Severity severity, @Nullable String expectedValue,
			@Nullable String actualValue, String note) {
		ConfigurationAuditFinding finding = new ConfigurationAuditFinding();
		finding.setAudit(audit);
		finding.setItem(item);
		finding.setSeverity(severity);
		finding.setFindingStatus("OPEN");
		finding.setExpectedValue(expectedValue);
		finding.setActualValue(actualValue);
		finding.setNote(note);
		dao.persist(finding);
		return finding;
	}

	@Transactional
	@Override
	public void complete(ConfigurationAudit audit, @Nullable String conclusion) {
		audit.setConclusion(conclusion);
		audit.setCompletedAt(new Date());
		boolean hasBlocking = false;
		for (ConfigurationAuditFinding f: getFindings(audit)) {
			if ("OPEN".equals(f.getFindingStatus())
					&& (f.getSeverity() == ConfigurationAuditFinding.Severity.HIGH
						|| f.getSeverity() == ConfigurationAuditFinding.Severity.CRITICAL)) {
				hasBlocking = true;
				break;
			}
		}
		audit.setStatus(hasBlocking ? AuditStatus.FAILED : AuditStatus.COMPLETED);
		dao.persist(audit);
	}

	@Override
	public List<ConfigurationAuditFinding> getFindings(ConfigurationAudit audit) {
		EntityCriteria<ConfigurationAuditFinding> criteria = EntityCriteria.of(ConfigurationAuditFinding.class);
		criteria.add(Restrictions.eq("audit", audit));
		return dao.query(criteria);
	}

	@Transactional
	@Override
	public ConfigurationAuditFinding addFinding(ConfigurationAudit audit, ConfigurationAuditFinding finding) {
		finding.setAudit(audit);
		dao.persist(finding);
		return finding;
	}

	@Override
	public ConfigurationAuditFinding loadFinding(Long findingId) {
		return dao.load(ConfigurationAuditFinding.class, findingId);
	}

	@Transactional
	@Override
	public ConfigurationAuditFinding updateFinding(Long findingId, String status, @Nullable String note) {
		ConfigurationAuditFinding finding = dao.load(ConfigurationAuditFinding.class, findingId);
		finding.setFindingStatus(status);
		if (note != null)
			finding.setNote(note);
		dao.persist(finding);
		return finding;
	}

	@Override
	public ConfigurationAuditTemplate getTemplate(Project project) {
		EntityCriteria<ConfigurationAuditTemplate> criteria = EntityCriteria.of(ConfigurationAuditTemplate.class);
		criteria.add(Restrictions.eq("project", project));
		ConfigurationAuditTemplate template = dao.find(criteria);
		if (template == null) {
			template = new ConfigurationAuditTemplate();
			template.setProject(project);
			template.setChecklist(ConfigurationAuditTemplate.DEFAULT_CHECKLIST);
		}
		return template;
	}

	@Transactional
	@Override
	public void saveTemplate(Project project, String checklist) {
		EntityCriteria<ConfigurationAuditTemplate> criteria = EntityCriteria.of(ConfigurationAuditTemplate.class);
		criteria.add(Restrictions.eq("project", project));
		ConfigurationAuditTemplate template = dao.find(criteria);
		if (template == null) {
			template = new ConfigurationAuditTemplate();
			template.setProject(project);
		}
		template.setChecklist(checklist);
		dao.persist(template);
	}
}
