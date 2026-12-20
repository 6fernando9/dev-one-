package io.onedev.server.web.page.project.configuration;

import org.apache.wicket.Component;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.link.BookmarkablePageLink;
import org.apache.wicket.request.mapper.parameter.PageParameters;

import io.onedev.server.model.Project;
import io.onedev.server.web.component.link.ViewStateAwarePageLink;
import io.onedev.server.web.page.project.ProjectPage;

public class ProjectConfigurationAuditsPage extends ProjectPage {

	private static final long serialVersionUID = 1L;

	public ProjectConfigurationAuditsPage(PageParameters params) {
		super(params);
	}

	public static PageParameters paramsOf(Project project) {
		return ProjectPage.paramsOf(project);
	}

	@Override
	protected Component newProjectTitle(String componentId) {
		return new Label(componentId, "Configuration Audits");
	}

	@Override
	protected BookmarkablePageLink<Void> navToProject(String componentId, Project project) {
		return new ViewStateAwarePageLink<Void>(componentId, ProjectConfigurationAuditsPage.class, paramsOf(project));
	}

	@Override
	protected void onInitialize() {
		super.onInitialize();
		setResponsePage(ProjectConfigurationPage.class, ProjectConfigurationPage.paramsOf(getProject(), "audits"));
	}
}
