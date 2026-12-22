package com.dsh.awr.client;

import com.dsh.awr.entity.SiegeEngine;
import com.dsh.awr.menu.SiegeEngineMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;

import java.util.Locale;

public class SiegeEngineScreen extends Screen implements MenuAccess<SiegeEngineMenu> {
    private final SiegeEngineMenu menu;

    public SiegeEngineScreen(SiegeEngineMenu menu, Inventory inventory, Component title) {
        super(title);
        this.menu = menu;
    }

    @Override
    public SiegeEngineMenu getMenu() {
        return this.menu;
    }

    @Override
    protected void init() {
        int x=width/2-100,y=height/2+4;
        SiegeEngine v=menu.getEngine(minecraft.player);
        if(v==null) return;
        if(v.isLadder()){
            addRenderableWidget(Button.builder(Component.literal("检查场地并架设"),b->{click(7);onClose();}).bounds(x,y,200,20).build());
        }else if(v.getEngineType().cargo) {
            for(int i=0;i<4;i++) {
                int index=i;
                addRenderableWidget(Button.builder(Component.translatable("awr.hold",i+1),b->click(2+index))
                    .bounds(x+102*(i%2),y-24+24*(i/2),98,20).build());
            }
        } else {
            if(v.modes()>1) {
                addRenderableWidget(Button.builder(Component.translatable("awr.ammo."+v.ammoLabel()),b->click(6))
                        .bounds(x,y,98,20).build());
            }
            addRenderableWidget(Button.builder(Component.translatable("awr.fire"),b->{
                if (v.getOperator()!=minecraft.player) click(0);
                click(1);
            }).bounds(v.modes()>1?x+102:x,y,v.modes()>1?98:200,20).build());
        }
        addRenderableWidget(Button.builder(Component.translatable("awr.board"),b->{click(0); onClose();}).bounds(x,y+24,200,20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"),b->onClose()).bounds(x,y+48,200,20).build());
    }

    private void click(int id) {
        if (this.minecraft != null && this.minecraft.gameMode != null) {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, id);

        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        var v=menu.getEngine(minecraft.player);
        if (v!=null && v.modes()>1 && !children().isEmpty() && children().get(0) instanceof Button ammo)
            ammo.setMessage(Component.translatable("awr.ammo."+v.ammoLabel()));
        super.render(graphics,mouseX,mouseY,partialTick);
        SiegeEngine engine=menu.getEngine(minecraft.player);
        if(engine==null) return;
        int y=height/2-82;
        graphics.drawCenteredString(font,title,width/2,y,0xffdb87);
        var driver=engine.getOperator();
        graphics.drawCenteredString(font,Component.translatable("awr.info",Math.round(engine.getHealth()),Math.round(engine.getMaxHealth()),
                driver==null ? "—" : driver.getName().getString()),width/2,y+17,0xffffff);
        if(engine.isLadder()){
            graphics.drawCenteredString(font,"W/S 前后 · A/D 转向 · 停稳后空格架设或收梯",width/2,y+32,0xffdf9f);
            graphics.drawCenteredString(font,"正对 2–12 格墙面 · 车心距墙约 4.5 格",width/2,y+49,0xeeeeee);
        }else if(!engine.getEngineType().cargo) {
            graphics.drawCenteredString(font,Component.translatable("awr.reload",engine.getCooldown()),width/2,y+32,0xffdf9f);
            graphics.drawCenteredString(font,Component.translatable(engine.getEngineType().mobile?"awr.drive":"awr.aim"),width/2,y+49,0xeeeeee);
        }
    }

    @Override public void onClose() {
        if (minecraft!=null && minecraft.player!=null) minecraft.player.closeContainer();
        else super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
