package io.onedev.server.service;

import java.util.List;

import org.jspecify.annotations.Nullable;

import io.onedev.server.model.ImpactAnalysisRecord;
import io.onedev.server.model.Project;
import io.onedev.server.traceability.ChangeImpactAnalysis;

public interface ImpactAnalysisRecordService extends EntityService<ImpactAnalysisRecord> {

	List<ImpactAnalysisRecord> query(Project project, int first, int count);

	ImpactAnalysisRecord save(Project project, ChangeImpactAnalysis analysis);

	ImpactAnalysisRecord save(Project project, ChangeImpactAnalysis analysis, String status, @Nullable String errorMessage);
}
