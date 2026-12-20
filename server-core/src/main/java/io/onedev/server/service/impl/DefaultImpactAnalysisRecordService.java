package io.onedev.server.service.impl;

import java.util.Date;
import java.util.List;

import javax.inject.Singleton;

import org.hibernate.criterion.Order;
import org.hibernate.criterion.Restrictions;
import org.jspecify.annotations.Nullable;

import com.google.gson.Gson;

import io.onedev.server.model.ImpactAnalysisRecord;
import io.onedev.server.model.Project;
import io.onedev.server.persistence.annotation.Transactional;
import io.onedev.server.persistence.dao.EntityCriteria;
import io.onedev.server.service.ImpactAnalysisRecordService;
import io.onedev.server.traceability.ChangeImpactAnalysis;

@Singleton
public class DefaultImpactAnalysisRecordService extends BaseEntityService<ImpactAnalysisRecord> implements ImpactAnalysisRecordService {

	@Override
	public List<ImpactAnalysisRecord> query(Project project, int first, int count) {
		EntityCriteria<ImpactAnalysisRecord> criteria = newCriteria();
		criteria.add(Restrictions.eq("project", project));
		criteria.addOrder(Order.desc("createDate"));
		return dao.query(criteria, first, count);
	}

	@Transactional
	@Override
	public ImpactAnalysisRecord save(Project project, ChangeImpactAnalysis analysis) {
		return save(project, analysis, "SUCCESS", null);
	}

	@Transactional
	@Override
	public ImpactAnalysisRecord save(Project project, ChangeImpactAnalysis analysis, String status, @Nullable String errorMessage) {
		ImpactAnalysisRecord record = new ImpactAnalysisRecord();
		record.setProject(project);
		record.setCommitHash(analysis.getCommitHash());
		record.setCategory(analysis.getCategory() != null ? analysis.getCategory().name() : null);
		record.setSummary(analysis.getSummary());
		record.setAiUsed(analysis.isAiGenerated());
		record.setStatus(status);
		record.setErrorMessage(errorMessage);
		record.setImpactedItemsJson(new Gson().toJson(analysis.getImpactedItems()));
		record.setCreateDate(new Date());
		dao.persist(record);
		return record;
	}
}
