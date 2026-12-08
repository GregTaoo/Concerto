package top.gregtao.concerto.screen.widget;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.util.Util;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import top.gregtao.concerto.screen.ConcertoScreen;

import java.util.List;
import java.util.ListIterator;

public class ConcertoListWidget<T> extends ObjectSelectionList<ConcertoListWidget<T>.@NotNull Entry> {
    protected int color = 0xffffffff;

    public ConcertoListWidget(int width, int height, int top, int itemHeight) {
        super(Minecraft.getInstance(), width, height, top, itemHeight);
    }

    public ConcertoListWidget(int width, int height, int top, int itemHeight, int color) {
        this(width, height, top, itemHeight);
        this.color = color;
    }

    public Component getNarration(int index, T t) {
        return Component.literal(String.valueOf(index));
    }

    public void onDoubleClicked(Entry entry) {
    }

    public void reset(List<T> list, T selected, String key) {
        this.clearEntries();
        key = key.toLowerCase();
        for (int i = 0, j = 0; i < list.size(); ++i) {
            T music = list.get(i);
            if (key.isEmpty() || this.getNarration(i, music).getString().toLowerCase().matches(".*" + key + ".*")) {
                Entry entry = new Entry(music, i, j++);
                this.addEntry(entry);
                if (music == selected) {
                    this.setSelected(entry);
                    this.centerScrollOn(entry);
                }
            }
        }
    }

    public void reset(List<T> list, T selected) {
        this.reset(list, selected, "");
    }

    public void setSelectedIndex(int index) {
        Entry entry = this.children().get(index);
        this.setSelected(entry);
        this.centerScrollOn(entry);
    }

    public void clear() {
        super.clearEntries();
    }

    @Override
    public void removeEntryFromTop(Entry entry) {
        ListIterator<Entry> iterator = this.children().listIterator(entry.entryIndex + 1);
        while (iterator.hasNext()) {
            iterator.next().index--;
        }
        super.removeEntryFromTop(entry);
    }

    @Override
    public int getRowWidth() {
        return this.width - ConcertoScreen.STANDARD_CONTENT_MARGIN * 2;
    }

    protected boolean handleEntryClick(Entry entry, double mouseX, double mouseY, int button) {
        return false;
    }

    protected void renderEntry(Entry entry, GuiGraphicsExtractor context, int y, int x, int entryWidth,
                               int mouseX, int mouseY, boolean hovered, float tickDelta) {
        context.text(Minecraft.getInstance().font, entry.getNarration(), x, y + 3, this.color, false);
    }

    public class Entry extends ObjectSelectionList.Entry<Entry> {
        public T item;
        public int index, entryIndex;
        private long lastClickTime = 0;

        public Entry(T item, int index, int entryIndex) {
            this.item = item;
            this.index = index;
            this.entryIndex = entryIndex;
        }

        @Override
        public boolean mouseClicked(@NotNull MouseButtonEvent event, boolean doubled) {
            if (ConcertoListWidget.this.handleEntryClick(this, event.x(), event.y(), event.button())) return true;
            if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
                if (Util.getMillis() - this.lastClickTime < 250) {
                    ConcertoListWidget.this.onDoubleClicked(this);
                } else {
                    ConcertoListWidget.this.setSelected(this);
                }
                this.lastClickTime = Util.getMillis();
                return true;
            }
            return false;
        }

        @Override
        public @NotNull Component getNarration() {
            return ConcertoListWidget.this.getNarration(this.index, this.item);
        }

        @Override
        public void extractContent(GuiGraphicsExtractor context, int mouseX, int mouseY, boolean hovered, float deltaTicks) {
            ConcertoListWidget.this.renderEntry(this, context, this.getContentY(), this.getContentX(),
                    ConcertoListWidget.this.getRowWidth(), mouseX, mouseY, hovered, deltaTicks);
        }
    }
}
