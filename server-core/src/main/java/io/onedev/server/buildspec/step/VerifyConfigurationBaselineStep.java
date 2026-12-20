package io.onedev.server.buildspec.step;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import io.onedev.commons.utils.TaskLogger;
import io.onedev.k8shelper.ServerStepResult;
import io.onedev.server.OneDev;
import io.onedev.server.annotation.Editable;
import io.onedev.server.model.Baseline;
import io.onedev.server.model.BaselineEntry;
import io.onedev.server.model.Build;
import io.onedev.server.model.ConfigurationAudit;
import io.onedev.server.model.ConfigurationAuditFinding;
import io.onedev.server.model.ConfigurationItem;
import io.onedev.server.model.Project;
import io.onedev.server.model.support.configuration.BaselineStatus;
import io.onedev.server.model.support.configuration.ConfigurationItemStatus;
import io.onedev.server.persistence.TransactionService;
import io.onedev.server.service.BaselineService;
import io.onedev.server.service.BuildService;
import io.onedev.server.service.ConfigurationAuditService;

/**
 * Step de CI/CD que verifica que la revisión del build coincide con una línea base aprobada
 * y que no existen diferencias (deriva), elementos cambiados sin reaprobar ni hallazgos
 * altos abiertos en las auditorías de esa línea base.
 */
@Editable(order=280, name="Verify Configuration Baseline",
		description="Verifica que existe una línea base aprobada, que la configuración actual no presenta diferencias respecto a ella y que no hay elementos cambiados ni hallazgos altos abiertos.")
public class VerifyConfigurationBaselineStep extends ServerSideStep {

	private static final long serialVersionUID = 1L;

	private boolean failBuild = true;

	@Editable(order=100, name="Fail Build If Drift", description="Si está habilitado, el build fallará si no hay línea base aprobada, si existen diferencias, elementos cambiados sin reaprobar o hallazgos altos abiertos.")
	public boolean isFailBuild() { return failBuild; }
	public void setFailBuild(boolean failBuild) { this.failBuild = failBuild; }

	@Override
	public ServerStepResult run(Long buildId, File inputDir, TaskLogger logger) {
		return OneDev.getInstance(TransactionService.class).call(() -> {
			Build build = OneDev.getInstance(BuildService.class).load(buildId);
			Project project = build.getProject();
			BaselineService baselineService = OneDev.getInstance(BaselineService.class);
			ConfigurationAuditService auditService = OneDev.getInstance(ConfigurationAuditService.class);

			Baseline approved = null;
			for (Baseline b: baselineService.query(project)) {
				if (b.getStatus() == BaselineStatus.APPROVED) {
					approved = b;
					break;
				}
			}

			if (approved == null) {
				logger.error("No existe una línea base aprobada para el proyecto " + project.getPath());
				return new ServerStepResult(!failBuild);
			}

			List<String> problems = new ArrayList<>();
			List<String> diffs = baselineService.compare(approved);
			problems.addAll(diffs);

			for (BaselineEntry entry: baselineService.getEntries(approved)) {
				ConfigurationItem item = entry.getItem();
				if (item.getStatus() == ConfigurationItemStatus.CHANGED) {
					String line = "CHANGED " + item.getCode() + " " + item.getTitle()
							+ " (elemento reabierto sin reaprobar)";
					if (!problems.contains(line))
						problems.add(line);
				}
			}

			for (ConfigurationAudit audit: auditService.query(project)) {
				if (!audit.getBaseline().getId().equals(approved.getId()))
					continue;
				for (ConfigurationAuditFinding finding: auditService.getFindings(audit)) {
					if ("OPEN".equals(finding.getFindingStatus())
							&& (finding.getSeverity() == ConfigurationAuditFinding.Severity.HIGH
								|| finding.getSeverity() == ConfigurationAuditFinding.Severity.CRITICAL)) {
						problems.add("HALLAZGO ABIERTO (auditoría #" + audit.getId() + "): "
								+ (finding.getNote() != null ? finding.getNote() : finding.getSeverity().name()));
					}
				}
			}

			if (problems.isEmpty()) {
				logger.success("La configuración coincide con la línea base aprobada '" + approved.getName() + "' v" + approved.getVersion());
				return new ServerStepResult(true);
			} else {
				StringBuilder sb = new StringBuilder("Se detectaron " + problems.size()
						+ " problemas respecto a la línea base '" + approved.getName() + "':\n");
				for (String problem: problems)
					sb.append(" - ").append(problem).append("\n");
				logger.error(sb.toString());
				return new ServerStepResult(!failBuild);
			}
		});
	}
}
