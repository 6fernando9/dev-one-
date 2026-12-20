package io.onedev.server.model;

import java.util.Date;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.FetchType;
import javax.persistence.Index;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.Table;

import org.jspecify.annotations.Nullable;

import com.fasterxml.jackson.annotation.JsonIgnore;

import io.onedev.server.model.support.configuration.ConfigurationItemStatus;

@Entity
@Table(indexes={@Index(columnList="o_item_id"), @Index(columnList="changeDate")})
public class ConfigurationItemRevision extends AbstractEntity {

	private static final long serialVersionUID = 1L;

	@ManyToOne(fetch=FetchType.LAZY)
	@JoinColumn(nullable=false)
	@JsonIgnore
	private ConfigurationItem item;

	@Column(nullable=false)
	private String version;

	@Enumerated(EnumType.STRING)
	@Column(nullable=false)
	private ConfigurationItemStatus status;

	@ManyToOne(fetch=FetchType.LAZY)
	@JoinColumn
	private User changedBy;

	@Column(nullable=false)
	private Date changeDate;

	@Column(length=2000)
	private String comment;

	@Column(length=10000)
	private String snapshot;

	public ConfigurationItem getItem() { return item; }
	public void setItem(ConfigurationItem item) { this.item = item; }
	public String getVersion() { return version; }
	public void setVersion(String version) { this.version = version; }
	public ConfigurationItemStatus getStatus() { return status; }
	public void setStatus(ConfigurationItemStatus status) { this.status = status; }
	@Nullable public User getChangedBy() { return changedBy; }
	public void setChangedBy(@Nullable User changedBy) { this.changedBy = changedBy; }
	public Date getChangeDate() { return changeDate; }
	public void setChangeDate(Date changeDate) { this.changeDate = changeDate; }
	@Nullable public String getComment() { return comment; }
	public void setComment(@Nullable String comment) { this.comment = comment; }
	@Nullable public String getSnapshot() { return snapshot; }
	public void setSnapshot(@Nullable String snapshot) { this.snapshot = snapshot; }
}
