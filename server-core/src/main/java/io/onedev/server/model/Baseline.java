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

import io.onedev.server.model.support.configuration.BaselineStatus;

@Entity
@Table(indexes={@Index(columnList="o_project_id"), @Index(columnList="name")})
public class Baseline extends AbstractEntity {

	private static final long serialVersionUID = 1L;

	@ManyToOne(fetch=FetchType.LAZY)
	@JoinColumn(nullable=false)
	@JsonIgnore
	private Project project;

	@Column(nullable=false)
	private String name;

	@Column(nullable=false)
	private String version;

	@Column(length=2000)
	private String description;

	@Enumerated(EnumType.STRING)
	@Column(nullable=false)
	private BaselineStatus status = BaselineStatus.DRAFT;

	@Column(length=100)
	private String basedOnRevision;

	@ManyToOne(fetch=FetchType.LAZY)
	@JoinColumn
	private User createdBy;

	@ManyToOne(fetch=FetchType.LAZY)
	@JoinColumn
	private User approvedBy;

	private Date approvedAt;

	private Date createDate;

	@OneToMany(mappedBy="baseline", cascade=CascadeType.REMOVE)
	private Collection<BaselineEntry> entries = new ArrayList<>();

	public Project getProject() { return project; }
	public void setProject(Project project) { this.project = project; }
	public String getName() { return name; }
	public void setName(String name) { this.name = name; }
	public String getVersion() { return version; }
	public void setVersion(String version) { this.version = version; }
	@Nullable public String getDescription() { return description; }
	public void setDescription(@Nullable String description) { this.description = description; }
	public BaselineStatus getStatus() { return status; }
	public void setStatus(BaselineStatus status) { this.status = status; }
	@Nullable public String getBasedOnRevision() { return basedOnRevision; }
	public void setBasedOnRevision(@Nullable String basedOnRevision) { this.basedOnRevision = basedOnRevision; }
	@Nullable public User getCreatedBy() { return createdBy; }
	public void setCreatedBy(@Nullable User createdBy) { this.createdBy = createdBy; }
	@Nullable public User getApprovedBy() { return approvedBy; }
	public void setApprovedBy(@Nullable User approvedBy) { this.approvedBy = approvedBy; }
	@Nullable public Date getApprovedAt() { return approvedAt; }
	public void setApprovedAt(@Nullable Date approvedAt) { this.approvedAt = approvedAt; }
	public Date getCreateDate() { return createDate; }
	public void setCreateDate(Date createDate) { this.createDate = createDate; }
	public Collection<BaselineEntry> getEntries() { return entries; }
	public void setEntries(Collection<BaselineEntry> entries) { this.entries = entries; }
}
