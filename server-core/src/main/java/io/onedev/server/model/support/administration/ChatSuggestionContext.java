package io.onedev.server.model.support.administration;

public enum ChatSuggestionContext {

	GENERAL("General"),
	PROJECT("Proyecto"),
	CODE("Código"),
	COMMIT("Commit"),
	BUILD("Build"),
	ISSUE("Issue"),
	PULL_REQUEST("Pull Request"),
	BUILD_SPEC("Build Spec");

	private final String label;

	ChatSuggestionContext(String label) {
		this.label = label;
	}

	@Override
	public String toString() {
		return label;
	}

}
