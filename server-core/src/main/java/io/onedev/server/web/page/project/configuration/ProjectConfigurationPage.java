package io.onedev.server.web.page.project.configuration;

import static io.onedev.server.web.translation.Translation._T;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.apache.wicket.AttributeModifier;
import org.apache.wicket.Component;
import org.apache.wicket.ajax.AjaxRequestTarget;
import org.apache.wicket.ajax.markup.html.AjaxLink;
import org.apache.wicket.Session;
import org.apache.wicket.behavior.Behavior;
import org.apache.wicket.markup.head.IHeaderResponse;
import org.apache.wicket.markup.head.OnDomReadyHeaderItem;
import org.apache.wicket.markup.html.WebMarkupContainer;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.form.DropDownChoice;
import org.apache.wicket.markup.html.form.Form;
import org.apache.wicket.markup.html.form.TextArea;
import org.apache.wicket.markup.html.form.TextField;
import org.apache.wicket.markup.html.link.BookmarkablePageLink;
import org.apache.wicket.markup.html.link.Link;
import org.apache.wicket.markup.html.list.ListItem;
import org.apache.wicket.markup.html.list.ListView;
import org.apache.wicket.model.LoadableDetachableModel;
import org.apache.wicket.model.Model;
import org.apache.wicket.request.cycle.RequestCycle;
import org.apache.wicket.request.mapper.parameter.PageParameters;
import org.eclipse.jgit.lib.FileMode;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import io.onedev.commons.utils.ExplicitException;
import io.onedev.server.OneDev;
import io.onedev.server.git.BlobIdent;
import io.onedev.server.git.GitUtils;
import io.onedev.server.model.Baseline;
import io.onedev.server.model.ConfigurationAudit;
import io.onedev.server.model.ConfigurationAuditFinding;
import io.onedev.server.model.ConfigurationItem;
import io.onedev.server.model.ConfigurationItemRevision;
import io.onedev.server.model.ImpactAnalysisRecord;
import io.onedev.server.model.Project;
import io.onedev.server.model.User;
import io.onedev.server.model.support.configuration.AuditStatus;
import io.onedev.server.model.support.configuration.AuditType;
import io.onedev.server.model.support.configuration.BaselineStatus;
import io.onedev.server.model.support.configuration.ConfigurationItemStatus;
import io.onedev.server.model.support.configuration.ConfigurationItemType;
import io.onedev.server.security.SecurityUtils;
import io.onedev.server.service.BaselineService;
import io.onedev.server.service.ConfigurationAuditService;
import io.onedev.server.service.ConfigurationItemService;
import io.onedev.server.service.ImpactAnalysisRecordService;
import io.onedev.server.service.SettingService;
import io.onedev.server.util.DateUtils;
import io.onedev.server.web.component.configuration.mobilehandoff.MobileHandoffPanel;
import io.onedev.server.web.component.modal.ModalPanel;
import io.onedev.server.web.component.user.UserAvatar;
import io.onedev.server.web.page.project.blob.ProjectBlobPage;
import io.onedev.server.web.page.project.commits.CommitDetailPage;
import io.onedev.server.web.page.user.profile.UserProfilePage;
import io.onedev.server.web.component.link.ViewStateAwarePageLink;
import io.onedev.server.web.page.admin.aisetting.LiteModelPage;
import io.onedev.server.web.page.project.ProjectPage;
import io.onedev.server.web.page.project.traceability.ProjectTraceabilityPage;

public class ProjectConfigurationPage extends ProjectPage {

	private static final long serialVersionUID = 1L;

	private final String tab;

	private final ConfigurationItemType typeFilter;

	private final ConfigurationItemStatus statusFilter;

	public ProjectConfigurationPage(PageParameters params) {
		super(params);
		tab = params.get("tab").toString("items");
		String typeStr = params.get("type").toString(null);
		String statusStr = params.get("status").toString(null);
		ConfigurationItemType parsedType = null;
		ConfigurationItemStatus parsedStatus = null;
		try { if (typeStr != null) parsedType = ConfigurationItemType.valueOf(typeStr); } catch (Exception ignored) {}
		try { if (statusStr != null) parsedStatus = ConfigurationItemStatus.valueOf(statusStr); } catch (Exception ignored) {}
		typeFilter = parsedType;
		statusFilter = parsedStatus;
	}

	public static PageParameters paramsOf(Project project) {
		return paramsOf(project, "items");
	}

	public static PageParameters paramsOf(Project project, String tab) {
		PageParameters params = ProjectPage.paramsOf(project);
		params.set("tab", tab);
		return params;
	}

	@Override
	protected Component newProjectTitle(String componentId) {
		return new Label(componentId, "<span class='text-truncate'>" + _T("Configuration Management") + "</span>").setEscapeModelStrings(false);
	}

	@Override
	protected BookmarkablePageLink<Void> navToProject(String componentId, Project project) {
		return new ViewStateAwarePageLink<Void>(componentId, ProjectConfigurationPage.class, paramsOf(project));
	}

	private void addTabLink(String id, String tabKey, String label) {
		add(new Link<Void>(id) {
			@Override
			public void onClick() {
				setResponsePage(ProjectConfigurationPage.class, paramsOf(getProject(), tabKey));
			}
			@Override
			protected void onConfigure() {
				super.onConfigure();
				add(AttributeModifier.replace("class", "nav-link font-weight-bold" + (tab.equals(tabKey) ? " active" : "")));
			}
		}.add(new Label("label", label)));
	}

	@Override
	protected void onInitialize() {
		super.onInitialize();

		addTabLink("tabItems", "items", _T("Configuration Items"));
		addTabLink("tabBaselines", "baselines", _T("Baselines"));
		addTabLink("tabAudits", "audits", _T("Configuration Audits"));
		addTabLink("tabImpact", "impact", _T("Impact Analysis"));
		add(new Link<Void>("tabTraceability") {
			@Override
			public void onClick() {
				setResponsePage(ProjectTraceabilityPage.class, ProjectTraceabilityPage.paramsOf(getProject()));
			}
		}.add(new Label("label", _T("Traceability"))));

		addItemsTab();
		addBaselinesTab();
		addAuditsTab();
		addImpactTab();
	}

	// ---------------- ITEMS ----------------
	private String mobileLink(String kind, String id) {
		return "onedev://p/" + getProject().getPath() + "/" + kind + "/"
				+ java.net.URLEncoder.encode(id, java.nio.charset.StandardCharsets.UTF_8);
	}

	private void addItemsTab() {
		WebMarkupContainer container = new WebMarkupContainer("itemsTab") {
			@Override
			protected void onConfigure() {
				super.onConfigure();
				setVisible(tab.equals("items"));
			}
		};
		add(container);

		List<ConfigurationItem> all = getConfigItemService().query(getProject(), null, null, 0, Integer.MAX_VALUE);
		int approved = 0, draft = 0, baselined = 0;
		for (ConfigurationItem ci: all) {
			if (ci.getStatus() == ConfigurationItemStatus.APPROVED) approved++;
			else if (ci.getStatus() == ConfigurationItemStatus.DRAFT) draft++;
			else if (ci.getStatus() == ConfigurationItemStatus.BASELINED) baselined++;
		}
		container.add(new Label("totalItems", String.valueOf(all.size())));
		container.add(new Label("approvedItems", String.valueOf(approved)));
		container.add(new Label("draftItems", String.valueOf(draft)));
		container.add(new Label("baselinedItems", String.valueOf(baselined)));

		container.add(new Link<Void>("sync") {
			@Override
			public void onClick() {
				getConfigItemService().sync(getProject(), null);
				setResponsePage(ProjectConfigurationPage.class, paramsOf(getProject(), "items"));
			}
			@Override
			protected void onConfigure() {
				super.onConfigure();
				setVisible(SecurityUtils.canWriteCode(getProject()));
			}
		});

		List<String> typeChoices = new ArrayList<>();
		typeChoices.add("All");
		for (ConfigurationItemType t: ConfigurationItemType.values()) typeChoices.add(t.name());
		List<String> statusChoices = new ArrayList<>();
		statusChoices.add("All");
		for (ConfigurationItemStatus s: ConfigurationItemStatus.values()) statusChoices.add(s.name());

		Form<Void> filterForm = new Form<Void>("filterForm") {
			private final DropDownChoice<String> typeChoice = new DropDownChoice<>("typeChoice",
					Model.of(typeFilter != null ? typeFilter.name() : "All"), typeChoices);
			private final DropDownChoice<String> statusChoice = new DropDownChoice<>("statusChoice",
					Model.of(statusFilter != null ? statusFilter.name() : "All"), statusChoices);
			{
				add(typeChoice);
				add(statusChoice);
			}
			@Override
			protected void onSubmit() {
				PageParameters params = paramsOf(getProject(), "items");
				if (!"All".equals(typeChoice.getModelObject()))
					params.set("type", typeChoice.getModelObject());
				if (!"All".equals(statusChoice.getModelObject()))
					params.set("status", statusChoice.getModelObject());
				setResponsePage(ProjectConfigurationPage.class, params);
			}
		};
		container.add(filterForm);

		List<ConfigurationItem> items = getConfigItemService().query(getProject(), typeFilter, statusFilter, 0, 500);
		WebMarkupContainer empty = new WebMarkupContainer("itemsEmpty") {
			@Override
			protected void onConfigure() {
				super.onConfigure();
				setVisible(items.isEmpty());
			}
		};
		container.add(empty);

		container.add(new ListView<ConfigurationItem>("items", items) {
			@Override
			protected void populateItem(ListItem<ConfigurationItem> item) {
				ConfigurationItem ci = item.getModelObject();
				item.add(new Label("code", ci.getCode()));
				Label type = new Label("type", ci.getType().name());
				type.add(AttributeModifier.replace("class", typeClass(ci.getType())));
				item.add(type);
				item.add(new Label("title", ci.getTitle()));
				String ref = ci.getReference();
				WebMarkupContainer referenceLink = new WebMarkupContainer("referenceLink");
				String refUrl;
				if (ref.startsWith("#")) {
					refUrl = "/" + getProject().getPath() + "/~issues/" + ref.substring(1);
				} else {
					String branch = getProject().getDefaultBranch() != null ? getProject().getDefaultBranch() : "master";
					BlobIdent blobIdent = new BlobIdent(branch, ref, FileMode.REGULAR_FILE.getBits());
					refUrl = RequestCycle.get().urlFor(ProjectBlobPage.class,
							ProjectBlobPage.paramsOf(getProject(), blobIdent)).toString();
				}
				referenceLink.add(AttributeModifier.replace("href", refUrl));
				referenceLink.add(new Label("reference", ref));
				item.add(referenceLink);
				Label status = new Label("status", ci.getStatus().name());
				status.add(AttributeModifier.replace("class", statusClass(ci.getStatus())));
				item.add(status);
				item.add(new Label("approvedVersion", ci.getApprovedVersion() != null ? ci.getApprovedVersion() : "-"));
				item.add(new Link<Void>("submit") {
					@Override
					public void onClick() {
						getConfigItemService().submitForReview(ci, SecurityUtils.getAuthUser(), null);
						setResponsePage(ProjectConfigurationPage.class, paramsOf(getProject(), "items"));
					}
					@Override
					protected void onConfigure() {
						super.onConfigure();
						setVisible(SecurityUtils.canWriteCode(getProject())
								&& (ci.getStatus() == ConfigurationItemStatus.DRAFT || ci.getStatus() == ConfigurationItemStatus.REJECTED
									|| ci.getStatus() == ConfigurationItemStatus.CHANGED));
					}
				});
				item.add(new Link<Void>("approve") {
					@Override
					public void onClick() {
						getConfigItemService().approve(ci, SecurityUtils.getAuthUser(), null);
						setResponsePage(ProjectConfigurationPage.class, paramsOf(getProject(), "items"));
					}
					@Override
					protected void onConfigure() {
						super.onConfigure();
						setVisible(SecurityUtils.canManageConfiguration(getProject())
								&& (ci.getStatus() == ConfigurationItemStatus.UNDER_REVIEW || ci.getStatus() == ConfigurationItemStatus.DRAFT
									|| ci.getStatus() == ConfigurationItemStatus.CHANGED));
					}
				});
				item.add(new Link<Void>("reject") {
					@Override
					public void onClick() {
						getConfigItemService().reject(ci, SecurityUtils.getAuthUser(), null);
						setResponsePage(ProjectConfigurationPage.class, paramsOf(getProject(), "items"));
					}
					@Override
					protected void onConfigure() {
						super.onConfigure();
						setVisible(SecurityUtils.canManageConfiguration(getProject())
								&& ci.getStatus() == ConfigurationItemStatus.UNDER_REVIEW);
					}
				});
				item.add(new Link<Void>("history") {
					@Override
					public void onClick() {
						PageParameters params = paramsOf(getProject(), "items");
						params.set("historyId", ci.getId());
						setResponsePage(ProjectConfigurationPage.class, params);
					}
				});
				item.add(new AjaxLink<Void>("mobile") {
					private static final long serialVersionUID = 1L;
					@Override
					public void onClick(AjaxRequestTarget target) {
						String link = mobileLink("ci", ci.getCode());
						new ModalPanel(target) {
							private static final long serialVersionUID = 1L;
							@Override
							protected Component newContent(String id) {
								return new MobileHandoffPanel(id, link, this);
							}
						};
					}
				});
			}
		});

		// history panel if requested
		Long historyId = null;
		var historyParam = getPageParameters().get("historyId");
		if (!historyParam.isNull())
			historyId = historyParam.toLongObject();
		final Long historyIdFinal = historyId;
		WebMarkupContainer historyPanel = new WebMarkupContainer("historyPanel") {
			@Override
			protected void onConfigure() {
				super.onConfigure();
				setVisible(historyIdFinal != null);
			}
		};
		if (historyId != null) {
			ConfigurationItem ci = getConfigItemService().load(historyId);
			historyPanel.add(new Label("historyTitle", ci.getCode() + " - " + ci.getTitle()));
			List<ConfigurationItemRevision> revs = getConfigItemService().getRevisions(ci);
			historyPanel.add(new ListView<ConfigurationItemRevision>("revisions", revs) {
				@Override
				protected void populateItem(ListItem<ConfigurationItemRevision> item) {
					ConfigurationItemRevision r = item.getModelObject();
					Label revStatus = new Label("revStatus", r.getStatus().name());
					revStatus.add(AttributeModifier.replace("class", statusClass(r.getStatus())));
					item.add(revStatus);
					item.add(new Label("revDate", r.getChangeDate() != null ? DateUtils.formatDateTime(r.getChangeDate()) : "-"));
					item.add(new Label("revVersion", r.getVersion() != null
							? (r.getVersion().length() > 10 ? r.getVersion().substring(0, 10) : r.getVersion()) : "-"));
					User changedBy = r.getChangedBy();
					WebMarkupContainer revUser = new WebMarkupContainer("revUser");
					BookmarkablePageLink<Void> userLink;
					if (changedBy != null) {
						userLink = new BookmarkablePageLink<>("userLink",
								UserProfilePage.class, UserProfilePage.paramsOf(changedBy));
						userLink.add(new UserAvatar("avatar", changedBy));
						userLink.add(new Label("userName", changedBy.getDisplayName()));
					} else {
						userLink = new BookmarkablePageLink<>("userLink",
								UserProfilePage.class, new PageParameters());
					}
					userLink.setVisible(changedBy != null);
					revUser.add(userLink);
					revUser.add(new Label("systemUser", "Sistema").setVisible(changedBy == null));
					item.add(revUser);
					item.add(new Label("revComment", r.getComment() != null ? r.getComment() : "-"));
				}
			});
		} else {
			historyPanel.add(new Label("historyTitle", ""));
			historyPanel.add(new ListView<ConfigurationItemRevision>("revisions", new ArrayList<>()) {
				@Override
				protected void populateItem(ListItem<ConfigurationItemRevision> item) {}
			});
		}
		if (historyId != null) {
			historyPanel.setOutputMarkupId(true);
			historyPanel.add(new Behavior() {
				private static final long serialVersionUID = 1L;

				@Override
				public void renderHead(Component component, IHeaderResponse response) {
					super.renderHead(component, response);
					response.render(OnDomReadyHeaderItem.forScript(
						"var el=document.getElementById('" + component.getMarkupId() + "');"
						+ "if(el){el.scrollIntoView({behavior:'smooth',block:'start'});}"));
				}
			});
		}
		container.add(historyPanel);
	}

	// ---------------- BASELINES ----------------
	private void addBaselinesTab() {
		WebMarkupContainer container = new WebMarkupContainer("baselinesTab") {
			@Override
			protected void onConfigure() {
				super.onConfigure();
				setVisible(tab.equals("baselines"));
			}
		};
		add(container);

		List<String> branches = new ArrayList<>();
		try {
			for (var ref: getProject().getBranchRefs()) {
				String b = GitUtils.ref2branch(ref.getName());
				if (b != null) branches.add(b);
			}
		} catch (Exception ignored) {}
		if (branches.isEmpty()) branches.add(getProject().getDefaultBranch() != null ? getProject().getDefaultBranch() : "main");

		Form<Void> createForm = new Form<Void>("createForm") {
			private final TextField<String> name = new TextField<>("name", Model.of(""));
			private final TextField<String> version = new TextField<>("version", Model.of("1.0"));
			private final TextField<String> description = new TextField<>("description", Model.of(""));
			private final DropDownChoice<String> branch = new DropDownChoice<>("branch", Model.of(branches.get(0)), branches);
			{
				add(name);
				add(version);
				add(description);
				add(branch);
			}
			@Override
			protected void onSubmit() {
				try {
					getBaselineService().create(getProject(), name.getModelObject(), version.getModelObject(), description.getModelObject(), branch.getModelObject(), SecurityUtils.getAuthUser());
					setResponsePage(ProjectConfigurationPage.class, paramsOf(getProject(), "baselines"));
				} catch (ExplicitException e) {
					Session.get().error(e.getMessage());
				}
			}
			@Override
			protected void onConfigure() {
				super.onConfigure();
				setVisible(SecurityUtils.canWriteCode(getProject()));
			}
		};
		container.add(createForm);

		List<Baseline> baselines = getBaselineService().query(getProject());
		container.add(new WebMarkupContainer("baselinesEmpty") {
			@Override
			protected void onConfigure() {
				super.onConfigure();
				setVisible(baselines.isEmpty());
			}
		});

		container.add(new ListView<Baseline>("baselines", baselines) {
			@Override
			protected void populateItem(ListItem<Baseline> item) {
				Baseline b = item.getModelObject();
				item.add(new Label("name", b.getName()));
				item.add(new Label("version", b.getVersion()));
				Label status = new Label("status", b.getStatus().name());
				status.add(AttributeModifier.replace("class", baselineStatusClass(b.getStatus())));
				item.add(status);
				item.add(new AjaxLink<Void>("entries") {
					@Override
					public void onClick(AjaxRequestTarget target) {
						new ModalPanel(target) {
							@Override
							protected Component newContent(String id) {
								return new BaselineEntriesPanel(id, b.getId());
							}
						};
					}
				}.add(new Label("entriesCount", String.valueOf(getBaselineService().getEntries(b).size()))));
				item.add(new Label("revision", b.getBasedOnRevision() != null ? b.getBasedOnRevision() : "-"));
				item.add(new Link<Void>("approve") {
					@Override
					public void onClick() {
						try {
							getBaselineService().approve(b, SecurityUtils.getAuthUser());
							setResponsePage(ProjectConfigurationPage.class, paramsOf(getProject(), "baselines"));
						} catch (ExplicitException e) {
							Session.get().error(e.getMessage());
						}
					}
					@Override
					protected void onConfigure() {
						super.onConfigure();
						setVisible(SecurityUtils.canManageConfiguration(getProject())
								&& (b.getStatus() == BaselineStatus.DRAFT || b.getStatus() == BaselineStatus.PENDING_APPROVAL));
					}
				});
				item.add(new Link<Void>("compare") {
					@Override
					public void onClick() {
						PageParameters params = paramsOf(getProject(), "baselines");
						params.set("compareId", b.getId());
						setResponsePage(ProjectConfigurationPage.class, params);
					}
				});
				item.add(new AjaxLink<Void>("mobile") {
					private static final long serialVersionUID = 1L;
					@Override
					public void onClick(AjaxRequestTarget target) {
						String link = mobileLink("baseline", b.getName());
						new ModalPanel(target) {
							private static final long serialVersionUID = 1L;
							@Override
							protected Component newContent(String id) {
								return new MobileHandoffPanel(id, link, this);
							}
						};
					}
				});
			}
		});

		Long compareId = null;
		var compareParam = getPageParameters().get("compareId");
		if (!compareParam.isNull())
			compareId = compareParam.toLongObject();
		final Long compareIdFinal = compareId;
		WebMarkupContainer comparePanel = new WebMarkupContainer("comparePanel") {
			@Override
			protected void onConfigure() {
				super.onConfigure();
				setVisible(compareIdFinal != null);
			}
		};
		if (compareId != null) {
			Baseline b = getBaselineService().load(compareId);
			List<String> diffs = getBaselineService().compare(b);
			comparePanel.add(new Label("compareTitle", _T("Differences vs baseline") + ": " + b.getName() + " v" + b.getVersion()));
			comparePanel.add(new WebMarkupContainer("compareNoDiff") {
				@Override
				protected void onConfigure() {
					super.onConfigure();
					setVisible(diffs.isEmpty());
				}
			});
			List<String[]> diffRows = parseDiffRows(diffs);
			comparePanel.add(new ListView<String[]>("compareDiffs", diffRows) {
				@Override
				protected void populateItem(ListItem<String[]> item) {
					String[] row = item.getModelObject();
					Label action = new Label("diffAction", row[0]);
					action.add(AttributeModifier.replace("class", diffActionClass(row[0])));
					item.add(action);
					item.add(new Label("diffCode", row[1]));
					item.add(new Label("diffDetail", row[2]));
				}
			});
		} else {
			comparePanel.add(new Label("compareTitle", ""));
			comparePanel.add(new WebMarkupContainer("compareNoDiff") { @Override protected void onConfigure() { setVisible(false); } });
			comparePanel.add(new ListView<String[]>("compareDiffs", new ArrayList<>()) {
				@Override
				protected void populateItem(ListItem<String[]> item) {}
			});
		}
		container.add(comparePanel);
	}

	// ---------------- AUDITS ----------------
	private void addAuditsTab() {
		WebMarkupContainer container = new WebMarkupContainer("auditsTab") {
			@Override
			protected void onConfigure() {
				super.onConfigure();
				setVisible(tab.equals("audits"));
			}
		};
		add(container);


		Form<Void> templateForm = new Form<Void>("templateForm") {
			private final TextArea<String> checklist = new TextArea<>("checklist", Model.of(getAuditService().getTemplate(getProject()).getChecklist()));
			{
				add(checklist);
			}
			@Override
			protected void onSubmit() {
				getAuditService().saveTemplate(getProject(), checklist.getModelObject());
				setResponsePage(ProjectConfigurationPage.class, paramsOf(getProject(), "audits"));
			}
			@Override
			protected void onConfigure() {
				super.onConfigure();
				setVisible(SecurityUtils.canManageConfiguration(getProject()));
			}
		};
		container.add(templateForm);

		List<Baseline> baselines = getBaselineService().query(getProject());
		List<Long> baselineIds = new ArrayList<>();
		for (Baseline b: baselines) baselineIds.add(b.getId());

		Form<Void> startForm = new Form<Void>("startForm") {
			private final DropDownChoice<Long> baselineChoice = new DropDownChoice<>("baselineChoice",
					Model.of(baselineIds.isEmpty() ? null : baselineIds.get(0)), baselineIds,
					new org.apache.wicket.markup.html.form.IChoiceRenderer<Long>() {
						@Override
						public Object getDisplayValue(Long id) {
							for (Baseline b: baselines) {
								if (b.getId().equals(id))
									return b.getName() + " v" + b.getVersion() + " [" + b.getStatus().name() + "]";
							}
							return String.valueOf(id);
						}
						@Override
						public String getIdValue(Long id, int index) {
							return String.valueOf(id);
						}
						@Override
						public Long getObject(String id, org.apache.wicket.model.IModel<? extends List<? extends Long>> choices) {
							return Long.valueOf(id);
						}
					});
			private final DropDownChoice<AuditType> typeChoice = new DropDownChoice<>("typeChoice",
					Model.of(AuditType.PCA), Arrays.asList(AuditType.values()));
			{
				add(baselineChoice);
				add(typeChoice);
			}
			@Override
			protected void onSubmit() {
				if (baselineChoice.getModelObject() != null) {
					Baseline baseline = getBaselineService().load(baselineChoice.getModelObject());
					getAuditService().start(getProject(), baseline, typeChoice.getModelObject(), SecurityUtils.getAuthUser());
					setResponsePage(ProjectConfigurationPage.class, paramsOf(getProject(), "audits"));
				}
			}
			@Override
			protected void onConfigure() {
				super.onConfigure();
				setVisible(SecurityUtils.canManageConfiguration(getProject()) && !baselineIds.isEmpty());
			}
		};
		container.add(startForm);
		container.add(new WebMarkupContainer("auditsNoBaseline") {
			@Override
			protected void onConfigure() {
				super.onConfigure();
				setVisible(SecurityUtils.canManageConfiguration(getProject()) && baselineIds.isEmpty());
			}
		});

		List<ConfigurationAudit> audits = getAuditService().query(getProject());
		container.add(new WebMarkupContainer("auditsEmpty") {
			@Override
			protected void onConfigure() {
				super.onConfigure();
				setVisible(audits.isEmpty());
			}
		});

		container.add(new ListView<ConfigurationAudit>("audits", audits) {
			@Override
			protected void populateItem(ListItem<ConfigurationAudit> item) {
				ConfigurationAudit a = item.getModelObject();
				item.add(new Label("id", String.valueOf(a.getId())));
				item.add(new Label("type", a.getType().name()));
				item.add(new Label("baseline", a.getBaseline().getName()));
				Label status = new Label("status", a.getStatus().name());
				status.add(AttributeModifier.replace("class", auditStatusClass(a.getStatus())));
				item.add(status);
				List<ConfigurationAuditFinding> findings = getAuditService().getFindings(a);
				item.add(new Label("findings", String.valueOf(findings.size())));
				item.add(new ListView<ConfigurationAuditFinding>("findingsList", findings) {
					@Override
					protected void populateItem(ListItem<ConfigurationAuditFinding> fItem) {
						ConfigurationAuditFinding f = fItem.getModelObject();
						fItem.add(new Label("findingSeverity", f.getSeverity().name()));
						fItem.add(new Label("findingStatus", f.getFindingStatus()));
						fItem.add(new Label("findingNote", f.getNote() != null ? f.getNote() : "-"));
						fItem.add(new Link<Void>("resolve") {
							@Override
							public void onClick() {
								getAuditService().updateFinding(f.getId(), "RESOLVED", f.getNote());
								setResponsePage(ProjectConfigurationPage.class, paramsOf(getProject(), "audits"));
							}
							@Override
							protected void onConfigure() {
								super.onConfigure();
								setVisible(SecurityUtils.canManageConfiguration(getProject())
										&& "OPEN".equals(f.getFindingStatus()));
							}
						});
						fItem.add(new Link<Void>("accept") {
							@Override
							public void onClick() {
								getAuditService().updateFinding(f.getId(), "ACCEPTED", f.getNote());
								setResponsePage(ProjectConfigurationPage.class, paramsOf(getProject(), "audits"));
							}
							@Override
							protected void onConfigure() {
								super.onConfigure();
								setVisible(SecurityUtils.canManageConfiguration(getProject())
										&& "OPEN".equals(f.getFindingStatus()));
							}
						});
					}
				});
				item.add(new Link<Void>("complete") {
					@Override
					public void onClick() {
						getAuditService().complete(a, _T("Auditoría completada"));
						setResponsePage(ProjectConfigurationPage.class, paramsOf(getProject(), "audits"));
					}
					@Override
					protected void onConfigure() {
						super.onConfigure();
						setVisible(SecurityUtils.canManageConfiguration(getProject())
								&& (a.getStatus() == AuditStatus.IN_PROGRESS || a.getStatus() == AuditStatus.FAILED));
					}
				});
				item.add(new AjaxLink<Void>("mobile") {
					private static final long serialVersionUID = 1L;
					@Override
					public void onClick(AjaxRequestTarget target) {
						String link = mobileLink("audit", "AUD-" + a.getId());
						new ModalPanel(target) {
							private static final long serialVersionUID = 1L;
							@Override
							protected Component newContent(String id) {
								return new MobileHandoffPanel(id, link, this);
							}
						};
					}
				});
			}
		});
	}

	// ---------------- IMPACT ----------------
	private void addImpactTab() {
		WebMarkupContainer container = new WebMarkupContainer("impactTab") {
			@Override
			protected void onConfigure() {
				super.onConfigure();
				setVisible(tab.equals("impact"));
			}
		};
		add(container);

		boolean aiConfigured = false;
		try {
			var settingService = OneDev.getInstance(SettingService.class);
			aiConfigured = settingService.getAiSetting() != null && settingService.getAiSetting().getLiteModel() != null;
		} catch (Exception ignored) {}
		final boolean aiConfiguredFinal = aiConfigured;
		WebMarkupContainer aiNotConfigured = new WebMarkupContainer("aiNotConfigured") {
			@Override
			protected void onConfigure() {
				super.onConfigure();
				setVisible(!aiConfiguredFinal);
			}
		};
		aiNotConfigured.add(new Link<Void>("configureAi") {
			@Override
			public void onClick() {
				setResponsePage(LiteModelPage.class);
			}
		});
		container.add(aiNotConfigured);

		List<ImpactAnalysisRecord> records = getImpactRecordService().query(getProject(), 0, 100);
		container.add(new WebMarkupContainer("impactEmpty") {
			@Override
			protected void onConfigure() {
				super.onConfigure();
				setVisible(records.isEmpty());
			}
		});

		container.add(new ListView<ImpactAnalysisRecord>("records", records) {
			@Override
			protected void populateItem(ListItem<ImpactAnalysisRecord> item) {
				ImpactAnalysisRecord r = item.getModelObject();
				String shortCommit = r.getCommitHash() != null && r.getCommitHash().length() > 10
						? r.getCommitHash().substring(0, 10) : r.getCommitHash();
				WebMarkupContainer commitLink = new WebMarkupContainer("commitLink");
				if (r.getCommitHash() != null) {
					String commitUrl = RequestCycle.get().urlFor(CommitDetailPage.class,
							CommitDetailPage.paramsOf(getProject(), r.getCommitHash())).toString();
					commitLink.add(AttributeModifier.replace("href", commitUrl));
				}
				commitLink.add(new Label("commit", shortCommit));
				item.add(commitLink);
				item.add(new Label("category", r.getCategory() != null ? r.getCategory() : "-"));
				item.add(new Label("summary", r.getSummary() != null ? r.getSummary() : "-"));
				Label ai = new Label("aiUsed", r.isAiUsed() ? "Sí" : "No");
				ai.add(AttributeModifier.replace("class", r.isAiUsed() ? "badge badge-success" : "badge badge-secondary"));
				item.add(ai);
				Label impactStatus = new Label("status", r.getStatus() != null ? r.getStatus() : "SUCCESS");
				impactStatus.add(AttributeModifier.replace("class", impactStatusClass(r.getStatus())));
				item.add(impactStatus);
				item.add(new Label("error", r.getErrorMessage() != null ? r.getErrorMessage() : ""));
				item.add(new Label("date", r.getCreateDate() != null ? r.getCreateDate().toString() : "-"));

				List<String[]> impacted = new ArrayList<>();
				try {
					if (r.getImpactedItemsJson() != null) {
						JsonArray arr = JsonParser.parseString(r.getImpactedItemsJson()).getAsJsonArray();
						for (JsonElement el: arr) {
							if (el.isJsonObject()) {
								JsonObject o = el.getAsJsonObject();
								impacted.add(new String[] {
									o.has("targetType") ? o.get("targetType").getAsString() : "-",
									o.has("suggestedPath") ? o.get("suggestedPath").getAsString() : "-",
									o.has("reason") ? o.get("reason").getAsString() : "-"
								});
							}
						}
					}
				} catch (Exception ignored) {}
				item.add(new WebMarkupContainer("impactedEmpty") {
					@Override
					protected void onConfigure() {
						super.onConfigure();
						setVisible(impacted.isEmpty());
					}
				});
				item.add(new ListView<String[]>("impactedItems", impacted) {
					@Override
					protected void populateItem(ListItem<String[]> iItem) {
						String[] row = iItem.getModelObject();
						iItem.add(new Label("impType", row[0]));
						boolean hasPath = row[1] != null && !row[1].trim().isEmpty() && !"-".equals(row[1]);
						WebMarkupContainer impPathLink = new WebMarkupContainer("impPathLink");
						if (hasPath) {
							BlobIdent blobIdent = new BlobIdent(r.getCommitHash(), row[1], FileMode.REGULAR_FILE.getBits());
							String pathUrl = RequestCycle.get().urlFor(ProjectBlobPage.class,
									ProjectBlobPage.paramsOf(getProject(), blobIdent)).toString();
							impPathLink.add(AttributeModifier.replace("href", pathUrl));
							impPathLink.add(new Label("impPath", row[1]));
						}
						impPathLink.setVisible(hasPath);
						iItem.add(impPathLink);
						iItem.add(new Label("impPathPlain", hasPath ? "" : row[1]).setVisible(!hasPath));
						iItem.add(new Label("impReason", row[2]));
					}
				});
			}
		});
	}

	private List<String[]> parseDiffRows(List<String> diffs) {
		List<String[]> rows = new ArrayList<>();
		for (String diff: diffs) {
			String action = diff;
			String rest = "";
			int sp = diff.indexOf(' ');
			if (sp > 0) {
				action = diff.substring(0, sp);
				rest = diff.substring(sp + 1);
			}
			String code = "";
			String detail = rest;
			if (rest.startsWith("CI-")) {
				int nextSp = rest.indexOf(' ');
				if (nextSp > 0) {
					code = rest.substring(0, nextSp);
					detail = rest.substring(nextSp + 1);
				} else {
					code = rest;
					detail = "";
				}
			}
			rows.add(new String[] {action, code, detail});
		}
		return rows;
	}

	private String diffActionClass(String action) {
		switch (action) {
			case "ADDED": return "badge badge-success";
			case "CHANGED": return "badge badge-warning";
			case "REMOVED": return "badge badge-danger";
			case "MISSING": return "badge badge-dark";
			case "UNAPPROVED": return "badge badge-secondary";
			default: return "badge badge-light";
		}
	}

	private String typeClass(ConfigurationItemType type) {
		switch (type) {
			case REQUIREMENT: return "badge badge-primary";
			case SOURCE_CODE: return "badge badge-info";
			case TEST_SPEC: return "badge badge-success";
			case ADR: return "badge badge-warning";
			case DATA_MODEL_ERD: return "badge badge-secondary";
			case INFRASTRUCTURE_IAC: return "badge badge-dark";
			case ARCHITECTURE_WIKI: return "badge badge-light";
			case PROJECT_TASK: return "badge badge-secondary";
			default: return "badge badge-light";
		}
	}

	private String statusClass(ConfigurationItemStatus status) {
		switch (status) {
			case APPROVED: return "badge badge-success";
			case BASELINED: return "badge badge-info";
			case CHANGED: return "badge badge-warning";
			case UNDER_REVIEW: return "badge badge-warning";
			case REJECTED: return "badge badge-danger";
			case DEPRECATED: return "badge badge-secondary";
			default: return "badge badge-light";
		}
	}

	private String impactStatusClass(String status) {
		if ("SUCCESS".equals(status)) return "badge badge-success";
		if ("PARTIAL".equals(status)) return "badge badge-warning";
		if ("FAILED".equals(status)) return "badge badge-danger";
		return "badge badge-secondary";
	}

	private String baselineStatusClass(BaselineStatus status) {
		switch (status) {
			case APPROVED: return "badge badge-success";
			case SUPERSEDED: return "badge badge-secondary";
			case PENDING_APPROVAL: return "badge badge-warning";
			default: return "badge badge-light";
		}
	}

	private String auditStatusClass(AuditStatus status) {
		switch (status) {
			case COMPLETED: return "badge badge-success";
			case FAILED: return "badge badge-danger";
			case IN_PROGRESS: return "badge badge-warning";
			default: return "badge badge-secondary";
		}
	}

	private ConfigurationItemService getConfigItemService() {
		return OneDev.getInstance(ConfigurationItemService.class);
	}

	private BaselineService getBaselineService() {
		return OneDev.getInstance(BaselineService.class);
	}

	private ConfigurationAuditService getAuditService() {
		return OneDev.getInstance(ConfigurationAuditService.class);
	}

	private ImpactAnalysisRecordService getImpactRecordService() {
		return OneDev.getInstance(ImpactAnalysisRecordService.class);
	}
}
