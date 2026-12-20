package io.onedev.server.report.collector;

import java.util.ArrayList;
import java.util.List;

import io.onedev.server.OneDev;
import io.onedev.server.model.Baseline;
import io.onedev.server.model.Project;
import io.onedev.server.report.ReportDomain;
import io.onedev.server.report.ReportRequest;
import io.onedev.server.report.ReportResult;
import io.onedev.server.service.BaselineService;

public class BaselineReportCollector implements ReportDataCollector {

	@Override
	public ReportResult collect(Project project, ReportRequest request) {
		List<String> headers = request.getEffectiveColumns();
		if (headers == null || headers.isEmpty())
			headers = ReportDomain.CONFIGURATION_BASELINES.getAvailableColumns();
		List<List<String>> rows = new ArrayList<>();
		BaselineService service = OneDev.getInstance(BaselineService.class);
		for (Baseline b: service.query(project)) {
			List<String> row = new ArrayList<>();
			for (String col: headers) {
				switch (col.toLowerCase()) {
					case "name": row.add(b.getName()); break;
					case "version": row.add(b.getVersion()); break;
					case "status": row.add(b.getStatus().name()); break;
					case "basedonrevision": row.add(b.getBasedOnRevision() != null ? b.getBasedOnRevision() : "-"); break;
					case "entries": row.add(String.valueOf(service.getEntries(b).size())); break;
					case "approvedby": row.add(b.getApprovedBy() != null ? b.getApprovedBy().getDisplayName() : "-"); break;
					case "approvedat": row.add(b.getApprovedAt() != null ? b.getApprovedAt().toString() : "-"); break;
					default: row.add("-");
				}
			}
			rows.add(row);
			if (rows.size() >= request.getMaxResults()) break;
		}
		return new ReportResult(request.getTitle(), request.getDescription(), ReportDomain.CONFIGURATION_BASELINES, headers, rows);
	}
}
