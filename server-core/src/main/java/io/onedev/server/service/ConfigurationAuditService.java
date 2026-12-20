package io.onedev.server.service;

import java.util.List;

import org.jspecify.annotations.Nullable;

import io.onedev.server.model.Baseline;
import io.onedev.server.model.ConfigurationAudit;
import io.onedev.server.model.ConfigurationAuditFinding;
import io.onedev.server.model.ConfigurationAuditTemplate;
import io.onedev.server.model.Project;
import io.onedev.server.model.User;
import io.onedev.server.model.support.configuration.AuditType;

public interface ConfigurationAuditService extends EntityService<ConfigurationAudit> {

	List<ConfigurationAudit> query(Project project);

	ConfigurationAudit start(Project project, Baseline baseline, AuditType type, User auditor);

	void complete(ConfigurationAudit audit, @Nullable String conclusion);

	List<ConfigurationAuditFinding> getFindings(ConfigurationAudit audit);

	ConfigurationAuditFinding addFinding(ConfigurationAudit audit, ConfigurationAuditFinding finding);

	ConfigurationAuditFinding loadFinding(Long findingId);

	ConfigurationAuditFinding updateFinding(Long findingId, String status, @Nullable String note);

	ConfigurationAuditTemplate getTemplate(Project project);

	void saveTemplate(Project project, String checklist);
}
