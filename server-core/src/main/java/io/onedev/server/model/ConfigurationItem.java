package io.onedev.server.model;

import static io.onedev.server.model.ConfigurationItem.PROP_CODE;
import static io.onedev.server.model.ConfigurationItem.PROP_PROJECT;
import static io.onedev.server.model.ConfigurationItem.PROP_TYPE;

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
import javax.persistence.UniqueConstraint;

import org.hibernate.annotations.Cache;
import org.hibernate.annotations.CacheConcurrencyStrategy;
import org.jspecify.annotations.Nullable;

import com.fasterxml.jackson.annotation.JsonIgnore;

import io.onedev.server.model.support.configuration.ConfigurationItemStatus;
import io.onedev.server.model.support.configuration.ConfigurationItemType;

@Entity
@Table(
		indexes={@Index(columnList="o_project_id"), @Index(columnList=PROP_TYPE), @Index(columnList=PROP_CODE)},
		uniqueConstraints={@UniqueConstraint(columnNames={"o_project_id", PROP_CODE})})
@Cache(usage=CacheConcurrencyStrategy.READ_WRITE)
public class ConfigurationItem extends AbstractEntity {

	private static final long serialVersionUID = 1L;

	public static final String PROP_PROJECT = "project";
	public static final String PROP_CODE = "code";
	public static final String PROP_TYPE = "type";
	public static final String PROP_STATUS = "status";
	public static final String PROP_REFERENCE = "reference";

	@ManyToOne(fetch=FetchType.LAZY)
	@JoinColumn(nullable=false)
	@JsonIgnore
	private Project project;

	@Column(nullable=false)
	private String code;

	@Enumerated(EnumType.STRING)
	@Column(nullable=false)
	private ConfigurationItemType type;

	@Column(nullable=false)
	private String title;

	@Column(nullable=false, length=1000)
	private String reference;

	@Enumerated(EnumType.STRING)
	@Column(nullable=false)
	private ConfigurationItemStatus status = ConfigurationItemStatus.DRAFT;

	@ManyToOne(fetch=FetchType.LAZY)
	@JoinColumn
	private User owner;

	@ManyToOne(fetch=FetchType.LAZY)
	@JoinColumn
	private User approvedBy;

	private String approvedVersion;

	private Date approvedAt;

	private Date createDate;

	private Date lastModifiedDate;

	@Column(length=1000)
	private String lastSyncedHash;

	@OneToMany(mappedBy="item", cascade=CascadeType.REMOVE)
	@Cache(usage=CacheConcurrencyStrategy.READ_WRITE)
	private Collection<ConfigurationItemRevision> revisions = new ArrayList<>();

	public Project getProject() {
		return project;
	}

	public void setProject(Project project) {
		this.project = project;
	}

	public String getCode() {
		return code;
	}

	public void setCode(String code) {
		this.code = code;
	}

	public ConfigurationItemType getType() {
		return type;
	}

	public void setType(ConfigurationItemType type) {
		this.type = type;
	}

	public String getTitle() {
		return title;
	}

	public void setTitle(String title) {
		this.title = title;
	}

	public String getReference() {
		return reference;
	}

	public void setReference(String reference) {
		this.reference = reference;
	}

	public ConfigurationItemStatus getStatus() {
		return status;
	}

	public void setStatus(ConfigurationItemStatus status) {
		this.status = status;
	}

	@Nullable
	public User getOwner() {
		return owner;
	}

	public void setOwner(@Nullable User owner) {
		this.owner = owner;
	}

	@Nullable
	public User getApprovedBy() {
		return approvedBy;
	}

	public void setApprovedBy(@Nullable User approvedBy) {
		this.approvedBy = approvedBy;
	}

	@Nullable
	public String getApprovedVersion() {
		return approvedVersion;
	}

	public void setApprovedVersion(@Nullable String approvedVersion) {
		this.approvedVersion = approvedVersion;
	}

	@Nullable
	public Date getApprovedAt() {
		return approvedAt;
	}

	public void setApprovedAt(@Nullable Date approvedAt) {
		this.approvedAt = approvedAt;
	}

	public Date getCreateDate() {
		return createDate;
	}

	public void setCreateDate(Date createDate) {
		this.createDate = createDate;
	}

	public Date getLastModifiedDate() {
		return lastModifiedDate;
	}

	public void setLastModifiedDate(Date lastModifiedDate) {
		this.lastModifiedDate = lastModifiedDate;
	}

	@Nullable
	public String getLastSyncedHash() {
		return lastSyncedHash;
	}

	public void setLastSyncedHash(@Nullable String lastSyncedHash) {
		this.lastSyncedHash = lastSyncedHash;
	}

	public Collection<ConfigurationItemRevision> getRevisions() {
		return revisions;
	}

	public void setRevisions(Collection<ConfigurationItemRevision> revisions) {
		this.revisions = revisions;
	}
}
