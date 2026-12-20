package io.onedev.server.traceability;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import javax.inject.Inject;
import javax.inject.Singleton;

import org.eclipse.jgit.diff.DiffEntry;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.onedev.server.event.Listen;
import io.onedev.server.event.project.RefUpdated;
import io.onedev.server.git.GitUtils;
import io.onedev.server.model.Project;
import io.onedev.server.service.ConfigurationItemService;
import io.onedev.server.service.ProjectService;

/**
 * Listener reactivo de eventos de repositorio SCM.
 * Intercepta cada git push (RefUpdated), sincroniza los elementos de configuración de la
 * revisión, extrae el diff de código y dispara el análisis de impacto asistido por IA (RF2),
 * registrando siempre el resultado (éxito o fallo explícito) y reabriendo los elementos
 * afectados que estaban aprobados o en una línea base.
 */
@Singleton
public class CommitImpactListener {

    private static final Logger logger = LoggerFactory.getLogger(CommitImpactListener.class);

    private final ImpactAnalysisService impactAnalysisService;
    private final ProjectService projectService;
    private final ChangeProposalService changeProposalService;
    private final io.onedev.server.service.ImpactAnalysisRecordService impactRecordService;
    private final ConfigurationItemService configItemService;
    private final ConfigItemClassifier classifier;

    @Inject
    public CommitImpactListener(ImpactAnalysisService impactAnalysisService,
                                ProjectService projectService,
                                ChangeProposalService changeProposalService,
                                io.onedev.server.service.ImpactAnalysisRecordService impactRecordService,
                                ConfigurationItemService configItemService,
                                ConfigItemClassifier classifier) {
        this.impactAnalysisService = impactAnalysisService;
        this.projectService = projectService;
        this.changeProposalService = changeProposalService;
        this.impactRecordService = impactRecordService;
        this.configItemService = configItemService;
        this.classifier = classifier;
    }

    @Listen
    public void on(RefUpdated event) {
        if (!event.getRefName().startsWith(Constants.R_HEADS)) {
            return;
        }

        if (event.getNewCommitId().equals(ObjectId.zeroId())) {
            return; // Rama eliminada
        }

        String branchName = GitUtils.ref2branch(event.getRefName());
        if (branchName != null && branchName.startsWith("proposal-sync-")) {
            return; // Evitar procesar ramas generadas por el propio sistema
        }

        Project project = event.getProject();
        ObjectId newCommitId = event.getNewCommitId();
        ObjectId oldCommitId = event.getOldCommitId();

        try (Repository repo = projectService.getRepository(project.getId())) {
            RevCommit revCommit = project.getRevCommit(newCommitId, false);
            if (revCommit == null) {
                return;
            }

            String commitHash = newCommitId.name();
            String commitMessage = revCommit.getFullMessage();
            String authorName = revCommit.getAuthorIdent() != null ? revCommit.getAuthorIdent().getName() : "Desconocido";

            List<String> changedFiles = new ArrayList<String>();
            String diffContent = null;

            if (!oldCommitId.equals(ObjectId.zeroId())) {
                List<DiffEntry> diffs = GitUtils.diff(repo, oldCommitId, newCommitId);
                for (DiffEntry diff : diffs) {
                    if (diff.getNewPath() != null && !diff.getNewPath().equals("/dev/null")) {
                        changedFiles.add(diff.getNewPath());
                    } else if (diff.getOldPath() != null) {
                        changedFiles.add(diff.getOldPath());
                    }
                }

                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                GitUtils.diff(repo, oldCommitId, newCommitId, null, baos);
                diffContent = baos.toString("UTF-8");
            }

            // 1) Sincronizar los elementos de configuración de la revisión empujada (R2)
            try {
                configItemService.sync(project, branchName);
            } catch (Exception e) {
                logger.warn("No se pudieron sincronizar los elementos de configuración para {}: {}",
                    branchName, e.getMessage());
            }

            // 2) Análisis de impacto: IA obligatoria; si falla se registra explícitamente (R3)
            ChangeImpactAnalysis analysis;
            try {
                analysis = impactAnalysisService.analyze(
                    commitHash, commitMessage, authorName, changedFiles, diffContent
                );
                impactRecordService.save(project, analysis, "SUCCESS", null);
            } catch (Exception e) {
                String error = e.getMessage() != null ? e.getMessage() : e.toString();
                logger.error("Análisis de impacto falló para commit {}: {}", commitHash, error);
                analysis = buildDeterministicAnalysis(commitHash, commitMessage, authorName, changedFiles);
                String status = analysis.getImpactedItems().isEmpty() ? "FAILED" : "PARTIAL";
                impactRecordService.save(project, analysis, status, error);
            }

            // 3) Reabrir elementos de configuración aprobados/baselined afectados por el commit
            for (String path : changedFiles) {
                configItemService.markChangedByReference(project, path, commitHash,
                    "Archivo modificado en el commit");
            }
            for (ImpactedItem impacted : analysis.getImpactedItems()) {
                if (impacted.getSuggestedPath() != null) {
                    configItemService.markChangedByReference(project, impacted.getSuggestedPath(), commitHash,
                        impacted.getReason());
                }
            }

            logger.info("Análisis de impacto registrado para commit {}: Categoría={}, Drift={}, Elementos Impactados={}",
                commitHash.substring(0, Math.min(8, commitHash.length())),
                analysis.getCategory(),
                analysis.hasDrift(),
                analysis.getImpactedItems().size());

            // RF3: Si se detecta desfase (Drift), generar automáticamente la propuesta de sincronización
            if (analysis.hasDrift() && branchName != null) {
                logger.info("Detectado Drift en rama '{}' tras commit {}. Disparando generación de propuesta de cambio (RF3)...",
                    branchName, commitHash.substring(0, Math.min(8, commitHash.length())));
                changeProposalService.proposeChanges(project, branchName, revCommit, analysis);
            }

        } catch (Exception e) {
            logger.error("Error al interceptar y procesar el commit {}: {}", newCommitId.name(), e.getMessage(), e);
        }
    }

    private ChangeImpactAnalysis buildDeterministicAnalysis(String commitHash, String commitMessage,
                                                            String authorName, List<String> changedFiles) {
        List<ConfigItem> directlyChanged = classifier.classifyPaths(changedFiles);
        List<ImpactedItem> deterministicItems = new ArrayList<ImpactedItem>();
        for (ConfigItem item : directlyChanged) {
            deterministicItems.add(new ImpactedItem(
                item.getType(),
                item.getPath(),
                "Archivo modificado en el commit (mapeo determinista por ruta)",
                "Revisar y actualizar el elemento de configuración"
            ));
        }
        ChangeTypeCategory category = impactAnalysisService.detectCategory(commitMessage, changedFiles);
        return new ChangeImpactAnalysis(commitHash, commitMessage, authorName,
            category, commitMessage, directlyChanged, deterministicItems, false);
    }
}
