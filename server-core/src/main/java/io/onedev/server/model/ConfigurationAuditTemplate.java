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
@Table(indexes={@Index(columnList="o_project_id")})
public class ConfigurationAuditTemplate extends AbstractEntity {

	private static final long serialVersionUID = 1L;

	public static final String DEFAULT_CHECKLIST = "1. Verificar que todos los elementos de configuración aprobados existen y coinciden con la línea base.\n"
			+ "2. Verificar que cada cambio tiene solicitud, revisión y aprobación registrada.\n"
			+ "3. Verificar que la documentación (ADR, requisitos, ERD) está sincronizada con el código.\n"
			+ "4. Verificar que las dependencias entre elementos están documentadas y vigentes.\n"
			+ "5. Verificar que los paquetes y builds entregados corresponden a la revisión aprobada.\n"
			+ "6. Verificar que no existen cambios sin trazabilidad ni elementos huérfanos.";

	@ManyToOne(fetch=FetchType.LAZY)
	@JoinColumn(nullable=false)
	@JsonIgnore
	private Project project;

	@Column(length=8000)
	private String checklist = DEFAULT_CHECKLIST;

	public Project getProject() { return project; }
	public void setProject(Project project) { this.project = project; }
	public String getChecklist() { return checklist; }
	public void setChecklist(String checklist) { this.checklist = checklist; }
}
