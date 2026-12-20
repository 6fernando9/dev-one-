package io.onedev.server.model;

import java.util.Date;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.Index;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.Table;

import com.fasterxml.jackson.annotation.JsonIgnore;

@Entity
@Table(indexes={@Index(columnList="o_project_id"), @Index(columnList="commitHash")})
public class ImpactAnalysisRecord extends AbstractEntity {

	private static final long serialVersionUID = 1L;

	@ManyToOne(fetch=FetchType.LAZY)
	@JoinColumn(nullable=false)
	@JsonIgnore
	private Project project;

	@Column(nullable=false)
	private String commitHash;

	@Column(length=100)
	private String category;

	@Column(length=4000)
	private String summary;

	private boolean aiUsed;

	@Column(length=20)
	private String status = "SUCCESS";

	@Column(length=4000)
	private String errorMessage;

	@Column(length=60000)
	private String impactedItemsJson;

	private Date createDate;

	public Project getProject() { return project; }
	public void setProject(Project project) { this.project = project; }
	public String getCommitHash() { return commitHash; }
	public void setCommitHash(String commitHash) { this.commitHash = commitHash; }
	public String getCategory() { return category; }
	public void setCategory(String category) { this.category = category; }
	public String getSummary() { return summary; }
	public void setSummary(String summary) { this.summary = summary; }
	public boolean isAiUsed() { return aiUsed; }
	public void setAiUsed(boolean aiUsed) { this.aiUsed = aiUsed; }
	public String getStatus() { return status; }
	public void setStatus(String status) { this.status = status; }
	public String getErrorMessage() { return errorMessage; }
	public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
	public String getImpactedItemsJson() { return impactedItemsJson; }
	public void setImpactedItemsJson(String impactedItemsJson) { this.impactedItemsJson = impactedItemsJson; }
	public Date getCreateDate() { return createDate; }
	public void setCreateDate(Date createDate) { this.createDate = createDate; }
}
