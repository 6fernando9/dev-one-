package io.onedev.server.model;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.Index;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.Table;

import com.fasterxml.jackson.annotation.JsonIgnore;

@Entity
@Table(indexes={@Index(columnList="o_baseline_id"), @Index(columnList="o_item_id")})
public class BaselineEntry extends AbstractEntity {

	private static final long serialVersionUID = 1L;

	@ManyToOne(fetch=FetchType.LAZY)
	@JoinColumn(nullable=false)
	@JsonIgnore
	private Baseline baseline;

	@ManyToOne(fetch=FetchType.LAZY)
	@JoinColumn(nullable=false)
	@JsonIgnore
	private ConfigurationItem item;

	@Column(nullable=false)
	private String itemVersion;

	@Column(length=100)
	private String itemHash;

	public Baseline getBaseline() { return baseline; }
	public void setBaseline(Baseline baseline) { this.baseline = baseline; }
	public ConfigurationItem getItem() { return item; }
	public void setItem(ConfigurationItem item) { this.item = item; }
	public String getItemVersion() { return itemVersion; }
	public void setItemVersion(String itemVersion) { this.itemVersion = itemVersion; }
	public String getItemHash() { return itemHash; }
	public void setItemHash(String itemHash) { this.itemHash = itemHash; }
}
