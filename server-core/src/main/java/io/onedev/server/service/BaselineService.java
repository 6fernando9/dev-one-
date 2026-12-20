package io.onedev.server.service;

import java.util.List;

import org.jspecify.annotations.Nullable;

import io.onedev.server.model.Baseline;
import io.onedev.server.model.BaselineEntry;
import io.onedev.server.model.Project;
import io.onedev.server.model.User;

public interface BaselineService extends EntityService<Baseline> {

	List<Baseline> query(Project project);

	Baseline create(Project project, String name, String version, @Nullable String description,
			@Nullable String revision, @Nullable User user);

	List<BaselineEntry> getEntries(Baseline baseline);

	void approve(Baseline baseline, User user);

	void supersede(Baseline baseline, User user);

	/**
	 * Returns human readable comparison lines between baseline entries and current configuration items.
	 */
	List<String> compare(Baseline baseline);
}
