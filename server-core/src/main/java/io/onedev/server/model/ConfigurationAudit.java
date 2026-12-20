package io.onedev.server.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;

import javax.persistence.CascadeType;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.FetchType;
import javax.persistence.Index;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.OneToMany;
import javax.persistence.Table;

import org.jspecify.annotations.Nullable;

import com.fasterxml.jackson.annotation.JsonIgnore;

import io.onedev.server.model.support.configuration.AuditStatus;
import io.onedev.server.model.support.configuration.AuditType;

@Entity
@Table(indexes={@Index(columnList="o_baseline_id"), @Index(columnList="o_project_id")})
public class ConfigurationAudit extends AbstractEntity {

	private static final long serialVersionUID = 1L;

	@ManyToOne(fetch=FetchType.LAZY)
	@JoinColumn(nullable=false)
	@JsonIgnore
	private Project project;

	@ManyToOne(fetch=FetchType.LAZY)
	@JoinColumn(nullable=false)
	@JsonIgnore
	private Baseline baseline;

	@Enumerated(EnumType.STRING)
	@Column(nullable=false)
	private AuditType type;

	@Enumerated(EnumType.STRING)
	@Column(nullable=false)
	private AuditStatus status = AuditStatus.PLANNED;

	@ManyToOne(fetch=FetchType.LAZY)
	@JoinColumn
	private User auditor;

	private Date startedAt;

	private Date completedAt;

	@Column(length=4000)
	private String conclusion;

	@OneToMany(mappedBy="audit", cascade=CascadeType.REMOVE)
	private Collection<ConfigurationAuditFinding> findings = new ArrayList<>();

	public Project getProject() { return project; }
	public void setProject(Project project) { this.project = project; }
	public Baseline getBaseline() { return baseline; }
	public void setBaseline(Baseline baseline) { this.baseline = baseline; }
	public AuditType getType() { return type; }
	public void setType(AuditType type) { this.type = type; }
	public AuditStatus getStatus() { return status; }
	public void setStatus(AuditStatus status) { this.status = status; }
	@Nullable public User getAuditor() { return auditor; }
	public void setAuditor(@Nullable User auditor) { this.auditor = auditor; }
	@Nullable public Date getStartedAt() { return startedAt; }
	public void setStartedAt(@Nullable Date startedAt) { this.startedAt = startedAt; }
	@Nullable public Date getCompletedAt() { return completedAt; }
	public void setCompletedAt(@Nullable Date completedAt) { this.completedAt = completedAt; }
	@Nullable public String getConclusion() { return conclusion; }
	public void setConclusion(@Nullable String conclusion) { this.conclusion = conclusion; }
	public Collection<ConfigurationAuditFinding> getFindings() { return findings; }
	public void setFindings(Collection<ConfigurationAuditFinding> findings) { this.findings = findings; }
}
