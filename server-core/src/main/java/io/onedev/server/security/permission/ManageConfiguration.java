package io.onedev.server.security.permission;

import org.apache.shiro.authz.Permission;
import org.jetbrains.annotations.Nullable;

import io.onedev.server.util.facade.UserFacade;

public class ManageConfiguration implements BasePermission {

	@Override
	public boolean implies(Permission p) {
		return p instanceof ManageConfiguration;
	}

	@Override
	public boolean isApplicable(@Nullable UserFacade user) {
		return user != null;
	}
}
