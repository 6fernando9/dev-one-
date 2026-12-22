package io.onedev.server.rest.resource.support;

import java.io.Serializable;
import java.util.Date;

import org.jspecify.annotations.Nullable;

/**
 * Vista REST de una decisión de configuración registrada en el historial de
 * auditoría (aprobación/rechazo de CI, baseline, cierre de auditoría, waiver).
 */
public class ConfigurationDecisionView implements Serializable {

	private static final long serialVersionUID = 1L;

	private Long id;
	private Long projectId;
	private String refType;
	private Long refId;
	private String objectRef;
	private String action;
	private String result;
	private String comment;
	private String actor;
	private String actorName;
	private String method;
	private String source;
	private String device;
	private Date date;

	public Long getId() { return id; }
	public void setId(Long id) { this.id = id; }
	@Nullable public Long getProjectId() { return projectId; }
	public void setProjectId(@Nullable Long projectId) { this.projectId = projectId; }
	@Nullable public String getRefType() { return refType; }
	public void setRefType(@Nullable String refType) { this.refType = refType; }
	@Nullable public Long getRefId() { return refId; }
	public void setRefId(@Nullable Long refId) { this.refId = refId; }
	public String getObjectRef() { return objectRef; }
	public void setObjectRef(String objectRef) { this.objectRef = objectRef; }
	public String getAction() { return action; }
	public void setAction(String action) { this.action = action; }
	public String getResult() { return result; }
	public void setResult(String result) { this.result = result; }
	@Nullable public String getComment() { return comment; }
	public void setComment(@Nullable String comment) { this.comment = comment; }
	@Nullable public String getActor() { return actor; }
	public void setActor(@Nullable String actor) { this.actor = actor; }
	@Nullable public String getActorName() { return actorName; }
	public void setActorName(@Nullable String actorName) { this.actorName = actorName; }
	@Nullable public String getMethod() { return method; }
	public void setMethod(@Nullable String method) { this.method = method; }
	@Nullable public String getSource() { return source; }
	public void setSource(@Nullable String source) { this.source = source; }
	@Nullable public String getDevice() { return device; }
	public void setDevice(@Nullable String device) { this.device = device; }
	public Date getDate() { return date; }
	public void setDate(Date date) { this.date = date; }
}
