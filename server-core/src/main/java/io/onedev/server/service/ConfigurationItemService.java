package io.onedev.server.service;

import java.util.List;

import org.jspecify.annotations.Nullable;

import io.onedev.server.model.ConfigurationItem;
import io.onedev.server.model.Project;
import io.onedev.server.model.User;
import io.onedev.server.model.support.configuration.ConfigurationItemStatus;
import io.onedev.server.model.support.configuration.ConfigurationItemType;

public interface ConfigurationItemService extends EntityService<ConfigurationItem> {

	List<ConfigurationItem> query(Project project, @Nullable ConfigurationItemType type, @Nullable ConfigurationItemStatus status, int first, int count);

	int count(Project project, @Nullable ConfigurationItemType type, @Nullable ConfigurationItemStatus status);

	@Nullable
	ConfigurationItem find(Project project, String code);

	@Nullable
	ConfigurationItem findByReference(Project project, String reference);

	void sync(Project project, @Nullable String revision);

	void markChanged(ConfigurationItem item, @Nullable User user, @Nullable String comment);

	boolean markChangedByReference(Project project, String reference, String commitHash, @Nullable String reason);

	void submitForReview(ConfigurationItem item, @Nullable User user, @Nullable String comment);

	void approve(ConfigurationItem item, User user, @Nullable String comment);

	void reject(ConfigurationItem item, User user, @Nullable String comment);

	void deprecate(ConfigurationItem item, User user, @Nullable String comment);

	String nextCode(Project project, ConfigurationItemType type);

	List<io.onedev.server.model.ConfigurationItemRevision> getRevisions(ConfigurationItem item);
}
