package com.cntrident.autovoidtrading.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class SuggestingEditBox extends EditBox {
    private static final int MAX_VISIBLE = 6;
    private static final int ROW_HEIGHT = 12;
    private final Font font;
    private List<String> suggestions;
    private List<String> matches = List.of();
    private int selected;
    private int dropdownX;
    private int dropdownY;
    private int dropdownWidth;
    private int dropdownHeight;

    public SuggestingEditBox(Font font, int x, int y, int width, int height,
                             Component message, List<String> suggestions) {
        super(font, x, y, width, height, message);
        this.font = font;
        this.suggestions = new ArrayList<>(suggestions);
        setResponder(this::updateMatches);
    }

    public void setSuggestions(List<String> suggestions) {
        this.suggestions = new ArrayList<>(suggestions);
        updateMatches(getValue());
    }

    private void updateMatches(String value) {
        String query = value.trim().toLowerCase(Locale.ROOT);
        selected = 0;
        if (query.isEmpty()) {
            matches = List.of();
            setSuggestion(null);
            return;
        }
        boolean namespaced = query.contains(":");
        matches = suggestions.stream()
                .filter(candidate -> matches(candidate, query, namespaced))
                .filter(candidate -> !candidate.equalsIgnoreCase(query))
                .limit(MAX_VISIBLE)
                .toList();
        updateInlineSuggestion();
    }

    private static boolean matches(String candidate, String query, boolean namespaced) {
        String lower = candidate.toLowerCase(Locale.ROOT);
        int separator = lower.indexOf(':');
        String path = separator < 0 ? lower : lower.substring(separator + 1);
        return namespaced ? lower.startsWith(query) : path.startsWith(query) || lower.startsWith(query);
    }

    private void updateInlineSuggestion() {
        if (matches.isEmpty()) {
            setSuggestion(null);
            return;
        }
        String query = getValue().trim();
        String candidate = matches.get(selected);
        if (candidate.regionMatches(true, 0, query, 0, query.length())) {
            setSuggestion(candidate.substring(query.length()));
        } else {
            setSuggestion(null);
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (isFocused() && !matches.isEmpty()) {
            if (event.key() == GLFW.GLFW_KEY_DOWN) {
                selected = (selected + 1) % matches.size();
                updateInlineSuggestion();
                return true;
            }
            if (event.key() == GLFW.GLFW_KEY_UP) {
                selected = (selected - 1 + matches.size()) % matches.size();
                updateInlineSuggestion();
                return true;
            }
            if (event.key() == GLFW.GLFW_KEY_TAB || event.key() == GLFW.GLFW_KEY_ENTER
                    || event.key() == GLFW.GLFW_KEY_KP_ENTER) {
                accept(selected);
                return true;
            }
        }
        return super.keyPressed(event);
    }

    private void accept(int index) {
        if (index < 0 || index >= matches.size()) return;
        setValue(matches.get(index));
        moveCursorToEnd(false);
        setHighlightPos(getCursorPosition());
    }

    public void extractSuggestionList(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (!active || !isFocused() || matches.isEmpty() || !isVisible()) {
            dropdownHeight = 0;
            return;
        }
        dropdownWidth = getWidth();
        for (String match : matches) dropdownWidth = Math.max(dropdownWidth, font.width(match) + 10);
        dropdownWidth = Math.min(dropdownWidth, graphics.guiWidth() - getX() - 4);
        dropdownHeight = matches.size() * ROW_HEIGHT + 2;
        dropdownX = getX();
        dropdownY = getY() + getHeight() + 2;
        if (dropdownY + dropdownHeight > graphics.guiHeight() - 4) {
            dropdownY = getY() - dropdownHeight - 2;
        }
        graphics.fill(dropdownX - 1, dropdownY - 1, dropdownX + dropdownWidth + 1,
                dropdownY + dropdownHeight + 1, 0xFF050607);
        graphics.fill(dropdownX, dropdownY, dropdownX + dropdownWidth,
                dropdownY + dropdownHeight, 0xF01A1D24);
        for (int index = 0; index < matches.size(); index++) {
            int y = dropdownY + 1 + index * ROW_HEIGHT;
            boolean hovered = mouseX >= dropdownX && mouseX < dropdownX + dropdownWidth
                    && mouseY >= y && mouseY < y + ROW_HEIGHT;
            if (hovered || index == selected) {
                graphics.fill(dropdownX + 1, y, dropdownX + dropdownWidth - 1,
                        y + ROW_HEIGHT, 0xFF3B4250);
            }
            graphics.text(font, matches.get(index), dropdownX + 4, y + 2,
                    index == selected ? 0xFFFFFFFF : 0xFFD5DAE2, false);
        }
    }

    public boolean clickSuggestion(MouseButtonEvent event) {
        if (active && event.button() == 0 && isFocused() && dropdownHeight > 0
                && event.x() >= dropdownX && event.x() < dropdownX + dropdownWidth
                && event.y() >= dropdownY && event.y() < dropdownY + dropdownHeight) {
            int index = ((int) event.y() - dropdownY - 1) / ROW_HEIGHT;
            accept(Math.max(0, Math.min(matches.size() - 1, index)));
            return true;
        }
        return false;
    }
}
