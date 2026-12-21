package io.onedev.server.model.support.administration;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

import javax.validation.constraints.Min;
import javax.validation.constraints.NotEmpty;

import org.jspecify.annotations.Nullable;

import dev.langchain4j.model.chat.ChatModel;
import io.onedev.server.annotation.Editable;
import io.onedev.server.annotation.Multiline;
import io.onedev.server.annotation.OmitName;
import io.onedev.server.model.support.AiModelSetting;

@Editable
public class AiSetting implements Serializable {

    private static final long serialVersionUID = 1L;

    public static final String DEFAULT_CODE_EXPLANATION_PROMPT = "Help me understand highlighted text.";

    public static final String DEFAULT_ISSUE_SUMMARY_PROMPT = "Summarize comments of current issue.";

    public static final String DEFAULT_PULL_REQUEST_SUMMARY_PROMPT = "Summarize comments of current pull request.";

    public static final String DEFAULT_BUILD_FAILURE_ISSUE_PROMPT = """
        Create an issue for the build failure using the createIssue tool. Call getBuild first for build details.

        - title: Job '<job name>' failed on '<ref name>'
        - description: <the build summary>
        - fields: {"Type": "Build Failed", "Priority": "Major", "Build": "<build number>", "Assignees": ["<your user name>"]}

        Create exactly one issue. If you find problems with the created issue, report them instead of creating additional issues.""";

    public static final String PROP_LITE_MODEL_SETTING = "liteModelSetting";

    public static final String PROP_CODE_EXPLANATION_PROMPT = "codeExplanationPrompt";

    public static final String PROP_ISSUE_SUMMARY_PROMPT = "issueSummaryPrompt";

    public static final String PROP_PULL_REQUEST_SUMMARY_PROMPT = "pullRequestSummaryPrompt";

    public static final String PROP_BUILD_FAILURE_ISSUE_PROMPT = "buildFailureIssuePrompt";
    
    public static final String PROP_CHAT_PRESERVE_DAYS = "chatPreserveDays";

    public static final String PROP_CHAT_SUGGESTIONS = "chatSuggestions";

    private static List<ChatSuggestion> newDefaultChatSuggestions() {
        var suggestions = new ArrayList<ChatSuggestion>();
        suggestions.add(new ChatSuggestion(ChatSuggestionContext.GENERAL,
                "Último build fallido",
                "¿Por qué falló el último build? Consulta el build y explícame la causa y cómo solucionarlo."));
        suggestions.add(new ChatSuggestion(ChatSuggestionContext.GENERAL,
                "Resumen del proyecto",
                "Dame un resumen del estado de configuración del proyecto: elementos por estado, baselines recientes y hallazgos abiertos."));
        suggestions.add(new ChatSuggestion(ChatSuggestionContext.PROJECT,
                "CIs pendientes de aprobar",
                "Lista los elementos de configuración que no están aprobados, indicando su estado, versión y último commit."));
        suggestions.add(new ChatSuggestion(ChatSuggestionContext.PROJECT,
                "Comparar baselines",
                "Lista las líneas base del proyecto y compara las dos más recientes indicando qué elementos cambiaron."));
        suggestions.add(new ChatSuggestion(ChatSuggestionContext.PROJECT,
                "Hallazgos de auditoría",
                "Lista los hallazgos de auditoría abiertos y resume los de mayor severidad."));
        suggestions.add(new ChatSuggestion(ChatSuggestionContext.PROJECT,
                "Impacto y trazabilidad",
                "Resume los registros de impacto recientes y muéstrame la vista general de trazabilidad del proyecto."));
        suggestions.add(new ChatSuggestion(ChatSuggestionContext.CODE,
                "Explicar archivo",
                "Explícame qué hace este archivo y cuáles son sus puntos principales."));
        suggestions.add(new ChatSuggestion(ChatSuggestionContext.CODE,
                "Buscar usos",
                "Busca dónde se usa el símbolo principal de este archivo en el proyecto y resume los resultados."));
        suggestions.add(new ChatSuggestion(ChatSuggestionContext.CODE,
                "Revisar cambios",
                "Revisa los cambios de este diff y señala posibles problemas o riesgos."));
        suggestions.add(new ChatSuggestion(ChatSuggestionContext.COMMIT,
                "Resumir commit",
                "Resume este commit: qué cambió, por qué y a qué elementos de configuración afecta."));
        suggestions.add(new ChatSuggestion(ChatSuggestionContext.COMMIT,
                "Analizar riesgos",
                "Analiza si este commit introduce riesgos y qué pruebas convendría ejecutar."));
        suggestions.add(new ChatSuggestion(ChatSuggestionContext.BUILD,
                "Analizar fallo",
                "Analiza este build, identifica el paso y el error si falló, y propón cómo corregirlo."));
        suggestions.add(new ChatSuggestion(ChatSuggestionContext.BUILD,
                "Pasos del build",
                "Dime qué pasos se ejecutaron en este build y cuáles fallaron."));
        suggestions.add(new ChatSuggestion(ChatSuggestionContext.ISSUE,
                "Resumir issue",
                "Resume este issue y el estado de sus comentarios."));
        suggestions.add(new ChatSuggestion(ChatSuggestionContext.ISSUE,
                "Siguientes pasos",
                "Propón los siguientes pasos para resolver este issue."));
        suggestions.add(new ChatSuggestion(ChatSuggestionContext.PULL_REQUEST,
                "Resumir pull request",
                "Resume este pull request y sus comentarios."));
        suggestions.add(new ChatSuggestion(ChatSuggestionContext.PULL_REQUEST,
                "Revisar cambios",
                "Revisa los cambios de este pull request y señala riesgos."));
        suggestions.add(new ChatSuggestion(ChatSuggestionContext.BUILD_SPEC,
                "Revisar buildspec",
                "Revisa este buildspec y dime si hay errores de configuración o mejoras posibles."));
        suggestions.add(new ChatSuggestion(ChatSuggestionContext.BUILD_SPEC,
                "Publicar imagen",
                "Ayúdame a ajustar este buildspec para construir y publicar la imagen en el proyecto actual."));
        return suggestions;
    }
    
    private AiModelSetting liteModelSetting;

    private String codeExplanationPrompt = DEFAULT_CODE_EXPLANATION_PROMPT;

    private String issueSummaryPrompt = DEFAULT_ISSUE_SUMMARY_PROMPT;

    private String pullRequestSummaryPrompt = DEFAULT_PULL_REQUEST_SUMMARY_PROMPT;

    private String buildFailureIssuePrompt = DEFAULT_BUILD_FAILURE_ISSUE_PROMPT;
    
    private int chatPreserveDays = 30;

    private List<ChatSuggestion> chatSuggestions;
    
    @Editable(order=100)
    @Nullable
    public AiModelSetting getLiteModelSetting() {
        return liteModelSetting;
    }

    public void setLiteModelSetting(AiModelSetting liteModelSetting) {
        this.liteModelSetting = liteModelSetting;
    }

    @Nullable
    public ChatModel getLiteModel() {
        return liteModelSetting != null ? liteModelSetting.getChatModel() : null;
    }

    @Editable(order=200, description="Prompt to use when explaining highlighted code. Display language will be appended automatically")
    @Multiline
    @NotEmpty
    public String getCodeExplanationPrompt() {
        return codeExplanationPrompt;
    }

    public void setCodeExplanationPrompt(String codeExplanationPrompt) {
        this.codeExplanationPrompt = codeExplanationPrompt;
    }

    @Editable(order=300, description="Prompt to use when summarizing issue comments. Display language will be appended automatically")
    @Multiline
    @NotEmpty
    public String getIssueSummaryPrompt() {
        return issueSummaryPrompt;
    }

    public void setIssueSummaryPrompt(String issueSummaryPrompt) {
        this.issueSummaryPrompt = issueSummaryPrompt;
    }

    @Editable(order=400, description="Prompt to use when summarizing pull request comments. Display language will be appended automatically")
    @Multiline
    @NotEmpty
    public String getPullRequestSummaryPrompt() {
        return pullRequestSummaryPrompt;
    }

    public void setPullRequestSummaryPrompt(String pullRequestSummaryPrompt) {
        this.pullRequestSummaryPrompt = pullRequestSummaryPrompt;
    }

    @Editable(order=500, description="Prompt to use when creating an issue for a failed build. Display language will be appended automatically")
    @Multiline
    @NotEmpty
    public String getBuildFailureIssuePrompt() {
        return buildFailureIssuePrompt;
    }

    public void setBuildFailureIssuePrompt(String buildFailureIssuePrompt) {
        this.buildFailureIssuePrompt = buildFailureIssuePrompt;
    }

    @Editable(order=600)
    @Min(value = 1, message = "At least 1 day should be specified")
    @OmitName
    public int getChatPreserveDays() {
        return chatPreserveDays;
    }

    public void setChatPreserveDays(int chatPreserveDays) {
        this.chatPreserveDays = chatPreserveDays;
    }

    @Editable(order=700, description="Prompts shown as suggestion buttons in the chat panel. Suggestions are displayed according to the page context")
    public List<ChatSuggestion> getChatSuggestions() {
        if (chatSuggestions == null)
            return newDefaultChatSuggestions();
        return chatSuggestions;
    }

    public void setChatSuggestions(List<ChatSuggestion> chatSuggestions) {
        this.chatSuggestions = chatSuggestions;
    }

}
