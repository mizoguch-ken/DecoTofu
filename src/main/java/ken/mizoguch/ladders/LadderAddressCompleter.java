package ken.mizoguch.ladders;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import javafx.geometry.Bounds;
import javafx.geometry.Side;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

/**
 * Address autocomplete helper for the inline Ladders command input.
 */
final class LadderAddressCompleter {

    static final int MAX_SUGGESTIONS = 12;

    record Suggestion(String address, String comment, boolean local) {

        String displayLabel() {
            String base = ((comment != null) && !comment.isBlank())
                    ? (address + "  —  " + comment.trim())
                    : address;
            return local ? ("[local] " + base) : base;
        }
    }

    private LadderAddressCompleter() {
    }

    static List<Suggestion> suggest(String rawInput, int caretPos, Collection<Suggestion> candidates) {
        if ((rawInput == null) || (candidates == null) || candidates.isEmpty()) {
            return List.of();
        }
        int clampedCaret = Math.max(0, Math.min(caretPos, rawInput.length()));
        TokenSpan token = activeOperandSpan(rawInput, clampedCaret);
        if (token == null) {
            return List.of();
        }
        String query = rawInput.substring(token.start, token.end).toLowerCase(Locale.ROOT);
        List<Suggestion> prefixMatches = new ArrayList<>();
        List<Suggestion> substringMatches = new ArrayList<>();
        for (Suggestion candidate : candidates) {
            if ((candidate == null) || (candidate.address() == null) || candidate.address().isBlank()) {
                continue;
            }
            String addrLower = candidate.address().toLowerCase(Locale.ROOT);
            String commentLower = (candidate.comment() != null)
                    ? candidate.comment().toLowerCase(Locale.ROOT)
                    : "";
            if (query.isEmpty() || addrLower.startsWith(query)) {
                prefixMatches.add(candidate);
            } else if (addrLower.contains(query) || commentLower.contains(query)) {
                substringMatches.add(candidate);
            }
        }
        Comparator<Suggestion> byAddr = Comparator.comparing(Suggestion::address, String.CASE_INSENSITIVE_ORDER);
        prefixMatches.sort(byAddr);
        substringMatches.sort(byAddr);

        List<Suggestion> result = new ArrayList<>(Math.min(MAX_SUGGESTIONS,
                prefixMatches.size() + substringMatches.size()));
        for (Suggestion s : prefixMatches) {
            result.add(s);
            if (result.size() >= MAX_SUGGESTIONS) {
                return result;
            }
        }
        for (Suggestion s : substringMatches) {
            result.add(s);
            if (result.size() >= MAX_SUGGESTIONS) {
                return result;
            }
        }
        return result;
    }

    static String applySuggestion(String rawInput, int caretPos, String address) {
        if ((rawInput == null) || (address == null) || address.isEmpty()) {
            return rawInput;
        }
        int clampedCaret = Math.max(0, Math.min(caretPos, rawInput.length()));
        TokenSpan token = activeOperandSpan(rawInput, clampedCaret);
        if (token == null) {
            return rawInput;
        }
        return rawInput.substring(0, token.start) + address + rawInput.substring(token.end);
    }

    private record TokenSpan(int start, int end) {
    }

    private static TokenSpan activeOperandSpan(String rawInput, int caret) {
        int semiIdx = rawInput.indexOf(';');
        if ((semiIdx >= 0) && (caret > semiIdx)) {
            return null;
        }
        String head = (semiIdx >= 0) ? rawInput.substring(0, semiIdx) : rawInput;
        String trimmedLeft = head.stripLeading();
        int leadingSpaces = head.length() - trimmedLeft.length();
        if (trimmedLeft.isEmpty() || trimmedLeft.startsWith(";")) {
            return null;
        }
        int cmdEnd = leadingSpaces;
        while ((cmdEnd < head.length()) && !Character.isWhitespace(head.charAt(cmdEnd))) {
            cmdEnd++;
        }
        if (caret <= cmdEnd) {
            return null;
        }
        String mnemonic = head.substring(leadingSpaces, cmdEnd);
        LadderBlock block = LadderBlock.get(mnemonic);
        if ((block == LadderBlock.EMPTY) || (block == LadderBlock.BLOCK_COMMENT)
                || !block.hasAddress() || !block.usesIoAddress()) {
            return null;
        }
        int tokenStart = caret;
        while ((tokenStart > cmdEnd) && !Character.isWhitespace(head.charAt(tokenStart - 1))) {
            tokenStart--;
        }
        int tokenEnd = caret;
        while ((tokenEnd < head.length()) && !Character.isWhitespace(head.charAt(tokenEnd))) {
            tokenEnd++;
        }
        if ((tokenStart == cmdEnd) && (cmdEnd == head.length())) {
            return null;
        }
        return new TokenSpan(tokenStart, tokenEnd);
    }

    static ContextMenu attach(
            TextField textField,
            java.util.function.Supplier<Collection<Suggestion>> candidatesSupplier,
            java.util.function.BooleanSupplier activeCheck) {
        ContextMenu popup = new ContextMenu();
        popup.setAutoHide(true);

        Runnable refresh = () -> {
            if (!activeCheck.getAsBoolean() || !textField.isFocused()) {
                popup.hide();
                return;
            }
            String text = textField.getText();
            int caret = textField.getCaretPosition();
            List<Suggestion> suggestions = suggest(text, caret, candidatesSupplier.get());
            if (suggestions.isEmpty()) {
                popup.hide();
                return;
            }
            popup.getItems().clear();
            for (Suggestion suggestion : suggestions) {
                MenuItem item = new MenuItem(suggestion.displayLabel());
                item.setMnemonicParsing(false);
                item.setOnAction(ev -> {
                    String current = textField.getText();
                    int pos = textField.getCaretPosition();
                    String replaced = applySuggestion(current, pos, suggestion.address());
                    textField.setText(replaced);
                    textField.positionCaret(replaced.length());
                    popup.hide();
                    textField.requestFocus();
                });
                popup.getItems().add(item);
            }
            if (!popup.isShowing() && (textField.getScene() != null) && (textField.getScene().getWindow() != null)) {
                Bounds bounds = textField.localToScreen(textField.getBoundsInLocal());
                if (bounds != null) {
                    popup.show(textField, Side.BOTTOM, 0.0, 2.0);
                }
            }
        };

        textField.textProperty().addListener((obs, oldVal, newVal) -> refresh.run());
        textField.focusedProperty().addListener((obs, wasFocused, isFocused) -> {
            if (!isFocused) {
                popup.hide();
            }
        });
        textField.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (popup.isShowing()) {
                if (event.getCode() == KeyCode.ESCAPE) {
                    popup.hide();
                    event.consume();
                } else if (event.getCode() == KeyCode.TAB) {
                    if (!popup.getItems().isEmpty()) {
                        popup.getItems().get(0).fire();
                        event.consume();
                    }
                }
            }
        });
        return popup;
    }
}
