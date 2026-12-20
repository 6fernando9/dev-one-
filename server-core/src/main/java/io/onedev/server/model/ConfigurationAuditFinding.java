package io.onedev.server.model;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.FetchType;
import javax.persistence.Index;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.Table;

import com.fasterxml.jackson.annotation.JsonIgnore;

@Entity
@Table(indexes={@Index(columnList="o_audit_id"), @Index(columnList="o_item_id")})
public class ConfigurationAuditFinding extends AbstractEntity {

	private static final long serialVersionUID = 1L;

	@ManyToOne(fetch=FetchType.LAZY)
	@JoinColumn(nullable=false)
	@JsonIgnore
	private ConfigurationAudit audit;

	@ManyToOne(fetch=FetchType.LAZY)
	@JoinColumn
	@JsonIgnore
	private ConfigurationItem item;

	@Enumerated(EnumType.STRING)
	@Column(nullable=false)
	private Severity severity = Severity.LOW;

	@Column(length=100)
	private String findingStatus = "OPEN";

	@Column(length=2000)
	private String expectedValue;

	@Column(length=2000)
	private String actualValue;

	@Column(length=4000)
	private String note;

	public enum Severity { LOW, MEDIUM, HIGH, CRITICAL }

	public ConfigurationAudit getAudit() { return audit; }
	public void setAudit(ConfigurationAudit audit) { this.audit = audit; }
	public ConfigurationItem getItem() { return item; }
	public void setItem(ConfigurationItem item) { this.item = item; }
	public Severity getSeverity() { return severity; }
	public void setSeverity(Severity severity) { this.severity = severity; }
	public String getFindingStatus() { return findingStatus; }
	public void setFindingStatus(String findingStatus) { this.findingStatus = findingStatus; }
	public String getExpectedValue() { return expectedValue; }
	public void setExpectedValue(String expectedValue) { this.expectedValue = expectedValue; }
	public String getActualValue() { return actualValue; }
	public void setActualValue(String actualValue) { this.actualValue = actualValue; }
	public String getNote() { return note; }
	public void setNote(String note) { this.note = note; }
}
