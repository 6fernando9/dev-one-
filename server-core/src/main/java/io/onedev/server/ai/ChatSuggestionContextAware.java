package io.onedev.server.ai;

import java.util.Collection;

import io.onedev.server.model.support.administration.ChatSuggestionContext;

public interface ChatSuggestionContextAware {

	Collection<ChatSuggestionContext> getChatSuggestionContexts();

}
