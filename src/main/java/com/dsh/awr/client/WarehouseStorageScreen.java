package com.dsh.awr.client;

import com.dsh.awr.warehouse.WarehousePanelMenu;
import com.dsh.awr.warehouse.WarehouseStorageMenu;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * 物资点界面：只负责画标题 + 一行容量提示，槽位由 {@link WarehouseStorageMenu} 摆好。
 */
public class WarehouseStorageScreen extends AbstractContainerScreen<WarehouseStorageMenu> {

    private static final ResourceLocation BG =
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/gui/container/generic_54.png");

    public WarehouseStorageScreen(WarehouseStorageMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        int rows = (menu.storageSlots() + 8) / 9;
        this.imageHeight = 114 + rows * 18;
        this.imageWidth = 176;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int rows = (menu.storageSlots() + 8) / 9;
        graphics.blit(BG, leftPos, topPos, 0, 0, imageWidth, rows * 18 + 17);
        graphics.blit(BG, leftPos, topPos + rows * 18 + 17, 0, 126, imageWidth, 96);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(this.font, this.title, 8, 6, 0x404040, false);
        graphics.drawString(this.font,
                Component.translatable("gui.awr.warehouse.slots", menu.storageSlots()),
                8, 18 + ((menu.storageSlots() + 8) / 9) * 18 + 2, 0x707070, false);
        graphics.drawString(this.font, this.playerInventoryTitle, 8, this.inventoryLabelY, 0x404040, false);
    }
}
