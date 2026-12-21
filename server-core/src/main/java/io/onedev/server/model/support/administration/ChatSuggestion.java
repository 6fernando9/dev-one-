package io.onedev.server.model.support.administration;

import java.io.Serializable;

import javax.validation.constraints.NotEmpty;

import io.onedev.server.annotation.Editable;
import io.onedev.server.annotation.Multiline;

@Editable
public class ChatSuggestion implements Serializable {

	private static final long serialVersionUID = 1L;

	private ChatSuggestionContext context = ChatSuggestionContext.GENERAL;

	private String label;

	private String prompt;

	private boolean enabled = true;

	public ChatSuggestion() {
	}

	public ChatSuggestion(ChatSuggestionContext context, String label, String prompt) {
		this.context = context;
		this.label = label;
		this.prompt = prompt;
	}

	@Editable(order=100, name="Context", description="Page context where this suggestion is shown")
	public ChatSuggestionContext getContext() {
		return context;
	}

	public void setContext(ChatSuggestionContext context) {
		this.context = context;
	}

	@Editable(order=200, name="Label", description="Short text displayed on the suggestion button")
	@NotEmpty
	public String getLabel() {
		return label;
	}

	public void setLabel(String label) {
		this.label = label;
	}

	@Editable(order=300, name="Prompt", description="Text loaded into the chat input when the suggestion is clicked")
	@Multiline
	@NotEmpty
	public String getPrompt() {
		return prompt;
	}

	public void setPrompt(String prompt) {
		this.prompt = prompt;
	}

	@Editable(order=400, name="Enabled", description="Uncheck to hide this suggestion without deleting it")
	public boolean isEnabled() {
		return enabled;
	}

	public void setEnabled(boolean enabled) {
		this.enabled = enabled;
	}

}
