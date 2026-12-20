package io.onedev.server.model.support.configuration;

public enum ConfigurationItemType {
	REQUIREMENT("REQ"),
	SOURCE_CODE("SRC"),
	TEST_SPEC("TST"),
	INFRASTRUCTURE_IAC("IAC"),
	ADR("ADR"),
	DATA_MODEL_ERD("DB"),
	ARCHITECTURE_WIKI("WIKI"),
	PROJECT_TASK("ISSUE"),
	PULL_REQUEST("PR"),
	BUILD("BLD"),
	PACKAGE("PKG");

	private final String codePrefix;

	ConfigurationItemType(String codePrefix) {
		this.codePrefix = codePrefix;
	}

	public String getCodePrefix() {
		return codePrefix;
	}
}
