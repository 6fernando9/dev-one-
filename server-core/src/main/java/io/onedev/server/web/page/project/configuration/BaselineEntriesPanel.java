package io.onedev.server.web.page.project.configuration;

import java.util.List;

import org.apache.wicket.AttributeModifier;
import org.apache.wicket.ajax.AjaxRequestTarget;
import org.apache.wicket.ajax.markup.html.AjaxLink;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.list.ListItem;
import org.apache.wicket.markup.html.list.ListView;
import org.apache.wicket.markup.html.panel.Panel;
import org.apache.wicket.model.LoadableDetachableModel;

import io.onedev.server.OneDev;
import io.onedev.server.model.Baseline;
import io.onedev.server.model.BaselineEntry;
import io.onedev.server.model.ConfigurationItem;
import io.onedev.server.model.support.configuration.ConfigurationItemStatus;
import io.onedev.server.model.support.configuration.ConfigurationItemType;
import io.onedev.server.service.BaselineService;
import io.onedev.server.web.component.modal.ModalPanel;

public class BaselineEntriesPanel extends Panel {

	private static final long serialVersionUID = 1L;

	private final Long baselineId;

	public BaselineEntriesPanel(String id, Long baselineId) {
		super(id);
		this.baselineId = baselineId;
	}

	@Override
	protected void onInitialize() {
		super.onInitialize();

		add(new Label("baselineTitle", new LoadableDetachableModel<String>() {
			@Override
			protected String load() {
				Baseline b = getBaselineService().load(baselineId);
				return b.getName() + " v" + b.getVersion();
			}
		}));

		add(new ListView<BaselineEntry>("entries", new LoadableDetachableModel<List<BaselineEntry>>() {
			@Override
			protected List<BaselineEntry> load() {
				return getBaselineService().getEntries(getBaselineService().load(baselineId));
			}
		}) {
			@Override
			protected void populateItem(ListItem<BaselineEntry> item) {
				BaselineEntry entry = item.getModelObject();
				ConfigurationItem ci = entry.getItem();
				item.add(new Label("code", ci.getCode()));
				Label type = new Label("type", ci.getType().name());
				type.add(AttributeModifier.replace("class", typeClass(ci.getType())));
				item.add(type);
				item.add(new Label("title", ci.getTitle()));
				String frozenVersion = entry.getItemVersion() != null ? entry.getItemVersion() : "-";
				if (frozenVersion.length() > 12)
					frozenVersion = frozenVersion.substring(0, 12);
				item.add(new Label("frozenVersion", frozenVersion));

				ConfigurationItemStatus status = ci.getStatus();
				Label currentStatus = new Label("currentStatus", status.name());
				currentStatus.add(AttributeModifier.replace("class", statusClass(status)));
				item.add(currentStatus);

				boolean changed = entry.getItemHash() != null && ci.getLastSyncedHash() != null
						&& !entry.getItemHash().equals(ci.getLastSyncedHash());
				String drift;
				String driftClass;
				if (status == ConfigurationItemStatus.DEPRECATED) {
					drift = "REMOVED";
					driftClass = "badge badge-danger";
				} else if (changed || status == ConfigurationItemStatus.CHANGED) {
					drift = "CHANGED";
					driftClass = "badge badge-warning";
				} else if (status != ConfigurationItemStatus.APPROVED && status != ConfigurationItemStatus.BASELINED) {
					drift = "UNAPPROVED";
					driftClass = "badge badge-secondary";
				} else {
					drift = "OK";
					driftClass = "badge badge-success";
				}
				Label driftLabel = new Label("drift", drift);
				driftLabel.add(AttributeModifier.replace("class", driftClass));
				item.add(driftLabel);
			}
		});

		add(new AjaxLink<Void>("close") {
			@Override
			public void onClick(AjaxRequestTarget target) {
				ModalPanel modal = findParent(ModalPanel.class);
				if (modal != null)
					modal.close();
			}
		});
		add(new AjaxLink<Void>("closeFooter") {
			@Override
			public void onClick(AjaxRequestTarget target) {
				ModalPanel modal = findParent(ModalPanel.class);
				if (modal != null)
					modal.close();
			}
		});
	}

	private BaselineService getBaselineService() {
		return OneDev.getInstance(BaselineService.class);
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
}
