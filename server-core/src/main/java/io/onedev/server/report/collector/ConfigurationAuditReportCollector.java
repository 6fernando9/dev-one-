package io.onedev.server.report.collector;

import java.util.ArrayList;
import java.util.List;

import io.onedev.server.OneDev;
import io.onedev.server.model.ConfigurationAudit;
import io.onedev.server.model.Project;
import io.onedev.server.report.ReportDomain;
import io.onedev.server.report.ReportRequest;
import io.onedev.server.report.ReportResult;
import io.onedev.server.service.ConfigurationAuditService;

public class ConfigurationAuditReportCollector implements ReportDataCollector {

	@Override
	public ReportResult collect(Project project, ReportRequest request) {
		List<String> headers = request.getEffectiveColumns();
		if (headers == null || headers.isEmpty())
			headers = ReportDomain.CONFIGURATION_AUDITS.getAvailableColumns();
		List<List<String>> rows = new ArrayList<>();
		ConfigurationAuditService service = OneDev.getInstance(ConfigurationAuditService.class);
		for (ConfigurationAudit a: service.query(project)) {
			List<String> row = new ArrayList<>();
			for (String col: headers) {
				switch (col.toLowerCase()) {
					case "id": row.add(String.valueOf(a.getId())); break;
					case "type": row.add(a.getType().name()); break;
					case "baseline": row.add(a.getBaseline() != null ? a.getBaseline().getName() : "-"); break;
					case "status": row.add(a.getStatus().name()); break;
					case "auditor": row.add(a.getAuditor() != null ? a.getAuditor().getDisplayName() : "-"); break;
					case "startedat": row.add(a.getStartedAt() != null ? a.getStartedAt().toString() : "-"); break;
					case "completedat": row.add(a.getCompletedAt() != null ? a.getCompletedAt().toString() : "-"); break;
					case "findings": row.add(String.valueOf(service.getFindings(a).size())); break;
					case "conclusion": row.add(a.getConclusion() != null ? a.getConclusion() : "-"); break;
					default: row.add("-");
				}
			}
			rows.add(row);
			if (rows.size() >= request.getMaxResults()) break;
		}
		return new ReportResult(request.getTitle(), request.getDescription(), ReportDomain.CONFIGURATION_AUDITS, headers, rows);
	}
}
