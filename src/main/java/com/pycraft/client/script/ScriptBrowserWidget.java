package com.pycraft.client.script;

import com.pycraft.client.input.KeyNames;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.lwjgl.glfw.GLFW;

public final class ScriptBrowserWidget extends ObjectSelectionList<ScriptCardRow> {
    private final Set<String> expandedScripts = new HashSet<>();
    private final int collapsedHeight;
    private List<ScriptEntry> scripts = List.of();
    private String capturingScript;
    private String capturingParam;
    private String dropdownScript;
    private String dropdownParam;

    public ScriptBrowserWidget(int width, int top, int bottom, int collapsedHeight) {
        super(
                Minecraft.getInstance(),
                width,
                Math.max(collapsedHeight, bottom - top),
                top,
                collapsedHeight);
        this.collapsedHeight = collapsedHeight;
        centerListVertically = false;
    }

    public void setScripts(List<ScriptEntry> scripts) {
        cancelCapture();
        clearDropdown();
        this.scripts = scripts.stream()
                .sorted(Comparator.comparing(
                        entry -> entry.displayName,
                        String.CASE_INSENSITIVE_ORDER))
                .toList();
        Set<String> available = new HashSet<>();
        for (ScriptEntry script : this.scripts) {
            available.add(script.scriptName);
        }
        expandedScripts.removeIf(script -> !available.contains(script));
        rebuild();
        setScrollAmount(0.0);
    }

    public void persistAll() {
        cancelCapture();
        clearDropdown();
        persistExpanded(true);
    }

    public boolean captureFromKey(KeyEvent event) {
        if (capturingScript == null) {
            return false;
        }
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
            cancelCapture();
            return true;
        }
        String label = KeyNames.fromGlfwCode(event.key());
        if (label == null) {
            return true;
        }
        finishCapture(label);
        return true;
    }

    public boolean captureFromMouse(int button) {
        if (capturingScript == null) {
            return false;
        }
        String label = KeyNames.fromMouseButton(button);
        if (label != null) {
            finishCapture(label);
        }
        return true;
    }

    boolean isCapturing(String scriptName, String paramName) {
        return scriptName.equals(capturingScript) && paramName.equals(capturingParam);
    }

    void startCapture(ScriptEntry entry, String paramName) {
        cancelCapture();
        capturingScript = entry.scriptName;
        capturingParam = paramName;
    }

    void toggleExpansion(ScriptEntry entry) {
        if (!canExpand(entry)) {
            return;
        }
        persistExpanded(true);
        cancelCapture();
        if (entry.scriptName.equals(dropdownScript)) {
            clearDropdown();
        }
        if (!expandedScripts.remove(entry.scriptName)) {
            expandedScripts.add(entry.scriptName);
        }
        rebuild();
    }

    void saveEntry(ScriptEntry entry) {
        ScriptManager.INSTANCE.saveParams(entry);
    }

    void cancelCapture() {
        capturingScript = null;
        capturingParam = null;
    }

    boolean isDropdownOpen(String scriptName, String paramName) {
        return scriptName.equals(dropdownScript) && paramName.equals(dropdownParam);
    }

    void toggleDropdown(ScriptEntry entry, String paramName) {
        cancelCapture();
        boolean same = isDropdownOpen(entry.scriptName, paramName);
        clearDropdown();
        if (!same) {
            dropdownScript = entry.scriptName;
            dropdownParam = paramName;
        }
        rebuild();
    }

    void closeDropdown(ScriptEntry entry, String paramName) {
        if (isDropdownOpen(entry.scriptName, paramName)) {
            clearDropdown();
            rebuild();
        }
    }

    void dismissDropdown() {
        if (dropdownScript == null) {
            return;
        }
        clearDropdown();
        rebuild();
    }

    private void clearDropdown() {
        dropdownScript = null;
        dropdownParam = null;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (dropdownScript != null) {
            ScriptCardRow openRow = children().stream()
                    .filter(row -> row.scriptEntry().scriptName.equals(dropdownScript))
                    .findFirst()
                    .orElse(null);
            boolean keepOpen = openRow != null
                    && openRow.isDropdownInteraction(
                            dropdownParam,
                            event.x(),
                            event.y());
            if (!keepOpen) {
                dismissDropdown();
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void persistExpanded(boolean acknowledge) {
        for (ScriptEntry entry : scripts) {
            if (expandedScripts.contains(entry.scriptName)) {
                ScriptManager.INSTANCE.saveParams(entry);
                if (acknowledge) {
                    ScriptManager.INSTANCE.acknowledgeParams(entry);
                }
            }
        }
    }

    private void finishCapture(String label) {
        String scriptName = capturingScript;
        String paramName = capturingParam;
        cancelCapture();
        if (scriptName == null || paramName == null) {
            return;
        }
        for (ScriptCardRow row : children()) {
            if (row.scriptEntry().scriptName.equals(scriptName)) {
                row.finishBinding(paramName, label);
                break;
            }
        }
    }

    private void rebuild() {
        double previousScroll = scrollAmount();
        setFocused((ScriptCardRow) null);
        clearEntries();
        for (ScriptEntry script : scripts) {
            boolean expanded = expandedScripts.contains(script.scriptName);
            ScriptCardRow row = new ScriptCardRow(this, script, expanded, collapsedHeight);
            super.addEntry(row, rowHeight(script, expanded));
        }
        setScrollAmount(previousScroll);
        refreshScrollAmount();
    }

    private int rowHeight(ScriptEntry entry, boolean expanded) {
        if (!expanded || !canExpand(entry)) {
            return collapsedHeight;
        }
        return collapsedHeight
                + ParamLayout.HEADING_HEIGHT
                + entry.schema.stream()
                        .mapToInt(schema -> ParamLayout.ROW_HEIGHT
                                + ParamLayout.ROW_GAP
                                + ParamLayout.extraHeight(
                                        schema,
                                        isDropdownOpen(entry.scriptName, schema.name())))
                        .sum()
                + ParamLayout.BOTTOM_GAP;
    }

    static boolean canExpand(ScriptEntry entry) {
        return entry.schemaError == null && (!entry.schema.isEmpty() || entry.paramsDirty);
    }

    @Override
    public int getRowWidth() {
        return Math.max(250, Math.min(810, getWidth() - 20));
    }

    @Override
    protected boolean entriesCanBeSelected() {
        return false;
    }

    @Override
    protected void renderListBackground(GuiGraphics graphics) {
    }

    @Override
    protected void renderListSeparators(GuiGraphics graphics) {
    }

    @Override
    protected int scrollBarX() {
        return getRight() - 4;
    }

    @Override
    protected double scrollRate() {
        return 18.0;
    }

    @Override
    protected void renderScrollbar(GuiGraphics graphics, int mouseX, int mouseY) {
        if (!scrollbarVisible()) {
            return;
        }
        int x = scrollBarX();
        boolean hovered = isOverScrollbar(mouseX, mouseY);
        ModernUi.drawRoundedRect(graphics, x, getY() + 2, 3, getHeight() - 4, 2, 0x12FFFFFF);
        ModernUi.drawRoundedRect(
                graphics,
                x - 1,
                scrollBarY(),
                5,
                scrollerHeight(),
                3,
                hovered ? 0xDDFFFFFF : 0x66FFFFFF);
    }

}
