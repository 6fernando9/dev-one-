onedev.server.chat = {
	onDomReady: function() {
		var $chat = $(".chat");
		var $resizeHandle = $chat.children(".ui-resizable-handle");
		$chat.resizable({
			autoHide: false,
			handles: {"w": $resizeHandle},
			minWidth: 300,
			stop: function(e, ui) {
				Cookies.set("chat.width", ui.size.width, {expires: Infinity});
			}
		});

		var $textarea = $chat.find(">.body>.send textarea");
		var $submit = $chat.find(">.body>.send a.submit");
		
		function updateSubmit() {
			var $responding = $chat.find(">.body>.messages>.responding");		
			var isEmpty = $textarea.val().trim() === "";
			$submit.toggleClass("disabled", isEmpty);
			if (isEmpty && !$responding.is(":visible")) {
				$submit.attr("disabled", "disabled");
			} else {
				$submit.removeAttr("disabled");
			}
		}
		
		updateSubmit();
		
		$textarea.on("input", updateSubmit);
		
		$textarea.keydown(function(e) {
			if (e.keyCode == 13 && !e.shiftKey) {
				e.preventDefault();
				if ($textarea.val().trim() !== "" && !$submit.hasClass("disabled")) {
					$submit.click();
				}
			}
		});

		function updateSuggestionsVisibility() {
			var hidden = Cookies.get("chat.suggestions.hidden") === "1";
			$(".chat .suggestions").toggleClass("chat-suggestions-hidden", hidden);
		}

		updateSuggestionsVisibility();

		$(document).off("click.chatSuggestions").on("click.chatSuggestions", ".chat .suggestions .suggestion", function(e) {
			e.preventDefault();
			var $chat = $(this).closest(".chat");
			var prompt = $(this).attr("data-prompt");
			var $textarea = $chat.find(">.body>.send textarea");
			$textarea.val(prompt).trigger("input").focus();
		});

		$(document).off("click.chatSuggestionsToggle").on("click.chatSuggestionsToggle", ".chat .head .toggle-suggestions", function(e) {
			e.preventDefault();
			var hidden = Cookies.get("chat.suggestions.hidden") === "1";
			Cookies.set("chat.suggestions.hidden", hidden ? "0" : "1", {expires: Infinity});
			updateSuggestionsVisibility();
		});
	}
}
